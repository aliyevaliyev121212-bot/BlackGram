package app.blackgram.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.security.SecureRandom
import java.time.Instant
import java.util.Random

object Regions : Table("regions") {
    val code = varchar("code", 8)
    val title = varchar("title", 64)
    val priceStars = long("price_stars").default(0L)
    val digits = integer("digits")
    val enabled = bool("enabled").default(true)
    val minDigits = integer("min_digits").default(8)
    val maxDigits = integer("max_digits").default(10)
    val allowCustom = bool("allow_custom").default(false)
    override val primaryKey = PrimaryKey(code)
}

object VirtualNumbers : Table("virtual_numbers") {
    val number = varchar("number", 20)
    val regionCode = varchar("region_code", 8)
    val userId = long("user_id")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(number)
}

/** Чистые функции для внутренних виртуальных номеров BLACKGRAM. */
object PhoneNumbers {
    private val FORMAT = Regex("^\\+[1-9][0-9]{6,14}$")
    private val NOISE = Regex("[\\s\\-()]")
    private val DIGITS_ONLY = Regex("^[0-9]+$")

    /** Приводит ввод пользователя к виду +XXXXXXXX или возвращает null, если это не номер. */
    fun normalize(input: String): String? {
        val s = input.trim().replace(NOISE, "")
        return if (FORMAT.matches(s)) s else null
    }

    /** Код региона + [digits] цифр; первая цифра абонентской части не 0. */
    fun generate(regionCode: String, digits: Int, random: Random): String {
        val sb = StringBuilder(regionCode)
        sb.append(1 + random.nextInt(9))
        repeat(digits - 1) { sb.append(random.nextInt(10)) }
        return sb.toString()
    }

    /**
     * Проверяет пользовательский номер для платного региона (например +888).
     * Пользователь может передать полный номер («+888 1488» / «+888123456») или только суффикс («1488»).
     */
    fun normalizeCustom(regionCode: String, raw: String, minDigits: Int, maxDigits: Int): Pair<String?, String?> {
        val cleaned = raw.trim().replace(NOISE, "")
        val suffix = if (cleaned.startsWith(regionCode)) cleaned.removePrefix(regionCode) else cleaned
        if (!DIGITS_ONLY.matches(suffix)) {
            return null to "Номер может содержать только цифры"
        }
        if (suffix.length !in minDigits..maxDigits) {
            return null to "Длина номера после $regionCode: от $minDigits до $maxDigits цифр"
        }
        if (suffix.startsWith("0")) {
            return null to "Абонентская часть не может начинаться с 0"
        }
        val full = regionCode + suffix
        return if (FORMAT.matches(full)) full to null else null to "Некорректный формат номера"
    }
}

private val secureRandom = SecureRandom()

fun regionDto(r: ResultRow) = RegionDto(
    code = r[Regions.code],
    title = r[Regions.title],
    priceStars = r[Regions.priceStars],
    enabled = r[Regions.enabled],
    minDigits = r[Regions.minDigits],
    maxDigits = r[Regions.maxDigits],
    allowCustom = r[Regions.allowCustom],
)

fun Transaction.numbersOf(userId: Long): List<String> =
    VirtualNumbers.selectAll().where { VirtualNumbers.userId eq userId }
        .orderBy(VirtualNumbers.createdAt, SortOrder.ASC).map { it[VirtualNumbers.number] }

fun Transaction.numbersByUser(ids: Collection<Long>): Map<Long, List<String>> {
    if (ids.isEmpty()) return emptyMap()
    val wanted = ids.toSet()
    return VirtualNumbers.selectAll().where { VirtualNumbers.userId inList wanted }
        .groupBy({ it[VirtualNumbers.userId] }, { it[VirtualNumbers.number] })
}

fun Transaction.fullUserDto(r: ResultRow, urls: Urls? = null): UserDto =
    userDto(r, urls).copy(numbers = numbersOf(r[Users.id]))

/**
 * Выдаёт пользователю внутренний виртуальный номер BLACKGRAM.
 * Бесплатные регионы (+1, +52, +222) подбираются из пула автоматически;
 * платный +888 поддерживает самостоятельный выбор номера разной длины и атомарное списание Stars.
 */
fun Transaction.claimNumber(
    userId: Long,
    regionCode: String,
    allowPaid: Boolean,
    customNumberRaw: String? = null,
): String {
    val region = Regions.selectAll().where { Regions.code eq regionCode }.singleOrNull()
        ?: notFound("Регион не найден")
    if (!region[Regions.enabled]) conflict("Регион временно недоступен")
    val price = region[Regions.priceStars]
    if (price > 0 && !allowPaid) badRequest("Платный регион можно получить после входа в аккаунт")

    Users.selectAll().where { Users.id eq userId }.forUpdate().singleOrNull() ?: notFound("Пользователь не найден")
    val already = VirtualNumbers.selectAll()
        .where { (VirtualNumbers.userId eq userId) and (VirtualNumbers.regionCode eq regionCode) }.any()
    if (already) conflict("У вас уже есть номер в регионе $regionCode")

    val number: String = if (!customNumberRaw.isNullOrBlank()) {
        if (!region[Regions.allowCustom]) {
            badRequest("В регионе $regionCode номер выдаётся автоматически")
        }
        val (normalized, err) = PhoneNumbers.normalizeCustom(
            regionCode = regionCode,
            raw = customNumberRaw,
            minDigits = region[Regions.minDigits],
            maxDigits = region[Regions.maxDigits],
        )
        if (err != null || normalized == null) badRequest(err ?: "Некорректный номер")
        if (VirtualNumbers.selectAll().where { VirtualNumbers.number eq normalized }.any()) {
            conflict("Номер $normalized уже занят, выберите другой")
        }
        normalized
    } else {
        var picked: String? = null
        var attempt = 0
        while (picked == null && attempt < 25) {
            attempt++
            val candidate = PhoneNumbers.generate(regionCode, region[Regions.digits], secureRandom)
            if (VirtualNumbers.selectAll().where { VirtualNumbers.number eq candidate }.empty()) picked = candidate
        }
        picked ?: throw ApiException(HttpStatusCode.ServiceUnavailable, "Не удалось подобрать номер, повторите попытку")
    }

    if (price > 0) changeStars(userId, -price, "number_buy:$regionCode")

    VirtualNumbers.insert {
        it[VirtualNumbers.number] = number
        it[VirtualNumbers.regionCode] = regionCode
        it[VirtualNumbers.userId] = userId
    }
    audit(userId, "number_claim", "region=$regionCode number=$number price=$price")
    return number
}

fun Route.numberRoutes() {
    get("/api/regions") {
        val list = dbQuery {
            Regions.selectAll().where { Regions.enabled eq true }
                .orderBy(Regions.priceStars to SortOrder.ASC, Regions.code to SortOrder.ASC).map(::regionDto)
        }
        call.respond(list)
    }

    authenticate("auth") {
        get("/api/numbers") {
            val uid = call.requireActiveUser()
            call.respond(dbQuery { numbersOf(uid) })
        }

        get("/api/numbers/check") {
            call.requireActiveUser()
            val regionCode = call.request.queryParameters["region"]?.trim().orEmpty().ifBlank { "+888" }
            val raw = call.request.queryParameters["number"].orEmpty()
            val resp = dbQuery {
                val region = Regions.selectAll().where { Regions.code eq regionCode }.singleOrNull()
                    ?: notFound("Регион не найден")
                if (!region[Regions.enabled]) {
                    return@dbQuery CheckNumberResponse(raw, false, region[Regions.priceStars], "Регион временно недоступен")
                }
                if (!region[Regions.allowCustom]) {
                    return@dbQuery CheckNumberResponse(raw, false, region[Regions.priceStars], "Для региона $regionCode выбор номера недоступен")
                }
                val (normalized, err) = PhoneNumbers.normalizeCustom(
                    regionCode, raw, region[Regions.minDigits], region[Regions.maxDigits],
                )
                if (err != null || normalized == null) {
                    return@dbQuery CheckNumberResponse(raw, false, region[Regions.priceStars], err)
                }
                val taken = VirtualNumbers.selectAll().where { VirtualNumbers.number eq normalized }.any()
                CheckNumberResponse(
                    number = normalized,
                    available = !taken,
                    priceStars = region[Regions.priceStars],
                    reason = if (taken) "Номер уже занят" else null,
                )
            }
            call.respond(resp)
        }

        post("/api/numbers/claim") {
            val uid = call.requireActiveUser()
            val req = call.receive<ClaimNumberRequest>()
            val number = dbQuery { claimNumber(uid, req.region.trim(), allowPaid = true, customNumberRaw = req.customNumber) }
            call.respond(HttpStatusCode.Created, OkBody(message = number))
        }

        get("/api/owner/regions") {
            call.requireOwner()
            call.respond(dbQuery { Regions.selectAll().orderBy(Regions.code, SortOrder.ASC).map(::regionDto) })
        }

        post("/api/owner/regions/update") {
            val owner = call.requireOwner()
            val req = call.receive<UpdateRegionRequest>()
            if (req.priceStars == null && req.enabled == null && req.minDigits == null && req.maxDigits == null && req.allowCustom == null) {
                badRequest("Нужно указать хотя бы один параметр")
            }
            if (req.priceStars != null && req.priceStars !in 0..1_000_000L) badRequest("Цена: от 0 до 1000000 звёзд")
            if (req.minDigits != null && req.minDigits !in 4..12) badRequest("minDigits: от 4 до 12")
            if (req.maxDigits != null && req.maxDigits !in 4..12) badRequest("maxDigits: от 4 до 12")
            val dto = dbQuery {
                val existing = Regions.selectAll().where { Regions.code eq req.code }.singleOrNull()
                    ?: notFound("Регион не найден")
                val minD = req.minDigits ?: existing[Regions.minDigits]
                val maxD = req.maxDigits ?: existing[Regions.maxDigits]
                if (minD > maxD) badRequest("minDigits не может быть больше maxDigits")
                Regions.update({ Regions.code eq req.code }) {
                    req.priceStars?.let { p -> it[Regions.priceStars] = p }
                    req.enabled?.let { e -> it[Regions.enabled] = e }
                    req.minDigits?.let { m -> it[Regions.minDigits] = m }
                    req.maxDigits?.let { m -> it[Regions.maxDigits] = m }
                    req.allowCustom?.let { a -> it[Regions.allowCustom] = a }
                }
                audit(owner, "region_update", "code=${req.code} price=${req.priceStars} enabled=${req.enabled} custom=${req.allowCustom}")
                regionDto(Regions.selectAll().where { Regions.code eq req.code }.single())
            }
            call.respond(dto)
        }
    }
}
