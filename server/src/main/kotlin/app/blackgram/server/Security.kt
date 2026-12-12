package app.blackgram.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val otpRandom = SecureRandom()

fun generateOtpCode(): String = "%06d".format(otpRandom.nextInt(1_000_000))

fun sha256Hex(input: String): String =
    MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

fun constantTimeEquals(a: String, b: String): Boolean =
    MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

fun Transaction.createSessionToken(cfg: AppConfig, userId: Long, deviceInfo: String = "Android"): String {
    val jti = UUID.randomUUID().toString().replace("-", "")
    val now = Instant.now()
    val expires = now.plusSeconds(30L * 24 * 3600)
    UserSessions.insert {
        it[UserSessions.jti] = jti
        it[UserSessions.userId] = userId
        it[UserSessions.deviceInfo] = deviceInfo.take(128).ifBlank { "Android" }
        it[UserSessions.expiresAt] = expires
    }
    return JWT.create()
        .withIssuer(cfg.jwtIssuer)
        .withClaim("uid", userId)
        .withClaim("jti", jti)
        .withExpiresAt(Date.from(expires))
        .sign(Algorithm.HMAC256(cfg.jwtSecret))
}

/** Сохранена сигнатура для обратной совместимости в тестах; в маршрутах используется createSessionToken. */
fun issueToken(cfg: AppConfig, userId: Long): String =
    JWT.create()
        .withIssuer(cfg.jwtIssuer)
        .withClaim("uid", userId)
        .withExpiresAt(Date(System.currentTimeMillis() + 30L * 24 * 3600 * 1000))
        .sign(Algorithm.HMAC256(cfg.jwtSecret))

fun ApplicationCall.userId(): Long =
    principal<JWTPrincipal>()?.payload?.getClaim("uid")?.asLong()
        ?: throw ApiException(HttpStatusCode.Unauthorized, "Нужна авторизация")

fun ApplicationCall.sessionJti(): String? =
    principal<JWTPrincipal>()?.payload?.getClaim("jti")?.asString()

suspend fun ApplicationCall.requireActiveUser(): Long {
    val uid = userId()
    val jti = sessionJti()?.takeIf { it.isNotBlank() }
        ?: throw ApiException(HttpStatusCode.Unauthorized, "Сессия недействительна")
    val row = dbQuery {
        val user = Users.selectAll().where { Users.id eq uid }.singleOrNull()
            ?: throw ApiException(HttpStatusCode.Unauthorized, "Аккаунт не найден")
        val sess = UserSessions.selectAll().where {
            (UserSessions.jti eq jti) and (UserSessions.userId eq uid)
        }.singleOrNull()
        if (sess == null || sess[UserSessions.revokedAt] != null || !sess[UserSessions.expiresAt].isAfter(Instant.now())) {
            throw ApiException(HttpStatusCode.Unauthorized, "Сессия завершена")
        }
        user
    }
    if (row[Users.isBanned]) {
        val reason = row[Users.banReason]?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
        throw ApiException(HttpStatusCode.Forbidden, "Аккаунт заблокирован$reason")
    }
    return uid
}

/** Роль проверяется по БД при каждом запросе, поэтому отзыв прав OWNER действует сразу. */
suspend fun ApplicationCall.requireOwner(): Long {
    val id = requireActiveUser()
    val role = dbQuery { Users.selectAll().where { Users.id eq id }.singleOrNull()?.get(Users.role) }
    if (role == null) throw ApiException(HttpStatusCode.Unauthorized, "Аккаунт не найден")
    if (role != "OWNER") forbidden("Только для OWNER")
    return id
}

class RateLimiter(private val maxHits: Int, private val windowMs: Long) {
    private val hits = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(key: String, now: Long = System.currentTimeMillis()): Boolean {
        val q = hits.computeIfAbsent(key) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - q.first() >= windowMs) q.removeFirst()
            if (q.size >= maxHits) return false
            q.addLast(now)
            return true
        }
    }
}
