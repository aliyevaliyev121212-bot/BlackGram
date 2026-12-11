package app.blackgram.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val MAX_TRANSFER_STARS = 100_000_000L

private val PREMIUM_BENEFITS = listOf(
    "Уникальный золотой значок BLACKGRAM Premium в профиле и чатах",
    "Увеличенный лимит загрузки медиа и документов до 25 МБ",
    "Приоритетное отображение объявлений и подарков",
    "Доступ к расширенным настройкам ботов и уведомлений",
)

fun Route.economyRoutes() {
    authenticate("auth") {
        get("/api/stars/ledger") {
            val uid = call.requireActiveUser()
            val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 200)
            val list = dbQuery {
                StarLedger.selectAll()
                    .where { StarLedger.userId eq uid }
                    .orderBy(StarLedger.id, SortOrder.DESC)
                    .limit(limit)
                    .map {
                        StarLedgerDto(
                            id = it[StarLedger.id],
                            delta = it[StarLedger.delta],
                            reason = it[StarLedger.reason],
                            createdAt = it[StarLedger.createdAt].toString(),
                        )
                    }
            }
            call.respond(list)
        }

        post("/api/stars/transfer") {
            val uid = call.requireActiveUser()
            val req = call.receive<TransferStarsRequest>()
            if (req.amount !in 1..MAX_TRANSFER_STARS) badRequest("Сумма перевода: от 1 до $MAX_TRANSFER_STARS STARS")
            val idemKey = req.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }?.take(64)

            val (status, respBody) = dbQuery {
                if (idemKey != null) {
                    val cached = IdempotencyKeys.selectAll().where {
                        (IdempotencyKeys.userId eq uid) and
                            (IdempotencyKeys.idempotencyKey eq idemKey) and
                            (IdempotencyKeys.endpoint eq "stars_transfer")
                    }.singleOrNull()
                    if (cached != null) {
                        return@dbQuery HttpStatusCode.fromValue(cached[IdempotencyKeys.statusCode]) to
                            Json.decodeFromString<OkBody>(cached[IdempotencyKeys.responseJson])
                    }
                }

                val target = findUserByLoginOrNumber(req.to) ?: notFound("Получатель «${req.to}» не найден")
                val targetId = target[Users.id]
                if (targetId == uid) conflict("Нельзя перевести STARS самому себе")
                if (target[Users.isBanned]) conflict("Получатель заблокирован")

                val sender = Users.selectAll().where { Users.id eq uid }.single()
                changeStars(uid, -req.amount, "transfer_out:${target[Users.username]}")
                changeStars(targetId, req.amount, "transfer_in:${sender[Users.username]}")
                val noteText = req.note?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                createNotification(
                    userId = targetId,
                    type = "STARS_RECEIVED",
                    title = "Получен перевод STARS",
                    body = "${sender[Users.username]} перевёл вам ${req.amount} STARS$noteText",
                )
                audit(uid, "stars_transfer", "to=$targetId amount=${req.amount}")

                val body = OkBody(message = "Переведено ${req.amount} STARS пользователю ${target[Users.username]}")
                if (idemKey != null) {
                    IdempotencyKeys.insert {
                        it[IdempotencyKeys.userId] = uid
                        it[IdempotencyKeys.idempotencyKey] = idemKey
                        it[IdempotencyKeys.endpoint] = "stars_transfer"
                        it[IdempotencyKeys.statusCode] = HttpStatusCode.OK.value
                        it[IdempotencyKeys.responseJson] = Json.encodeToString(body)
                    }
                }
                HttpStatusCode.OK to body
            }
            call.respond(status, respBody)
        }

        get("/api/premium/plans") {
            call.requireActiveUser()
            val plan = dbQuery {
                val price = getSettingLong("premium_price_stars", 300L).coerceAtLeast(1L)
                val days = getSettingLong("premium_duration_days", 30L).toInt().coerceIn(1, 3650)
                PremiumPlanDto(priceStars = price, durationDays = days, benefits = PREMIUM_BENEFITS)
            }
            call.respond(plan)
        }

        post("/api/premium/buy") {
            val uid = call.requireActiveUser()
            val until = dbQuery {
                val price = getSettingLong("premium_price_stars", 300L).coerceAtLeast(1L)
                val days = getSettingLong("premium_duration_days", 30L).toInt().coerceIn(1, 3650)
                val u = Users.selectAll().where { Users.id eq uid }.forUpdate().single()
                changeStars(uid, -price, "premium_buy:${days}d")
                val now = Instant.now()
                val base = u[Users.premiumUntil]?.takeIf { it.isAfter(now) } ?: now
                val next = base.plus(days.toLong(), ChronoUnit.DAYS)
                Users.update({ Users.id eq uid }) {
                    it[Users.premiumUntil] = next
                    it[Users.updatedAt] = now
                }
                PremiumSubscriptions.insert {
                    it[PremiumSubscriptions.userId] = uid
                    it[PremiumSubscriptions.days] = days
                    it[PremiumSubscriptions.priceStars] = price
                    it[PremiumSubscriptions.grantedBy] = null
                    it[PremiumSubscriptions.subscriptionSource] = "PURCHASE"
                    it[PremiumSubscriptions.startsAt] = base
                    it[PremiumSubscriptions.expiresAt] = next
                }
                createNotification(
                    userId = uid,
                    type = "PREMIUM",
                    title = "BLACKGRAM Premium активирован",
                    body = "Подписка активна до ${next.toString().take(10)} ($days дн.)",
                )
                audit(uid, "premium_buy", "days=$days price=$price until=$next")
                next
            }
            call.respond(OkBody(message = "BLACKGRAM Premium активен до $until"))
        }

        get("/api/premium/history") {
            val uid = call.requireActiveUser()
            val list = dbQuery {
                PremiumSubscriptions.selectAll()
                    .where { PremiumSubscriptions.userId eq uid }
                    .orderBy(PremiumSubscriptions.id, SortOrder.DESC)
                    .map {
                        PremiumHistoryDto(
                            id = it[PremiumSubscriptions.id],
                            days = it[PremiumSubscriptions.days],
                            priceStars = it[PremiumSubscriptions.priceStars],
                            source = it[PremiumSubscriptions.subscriptionSource],
                            startsAt = it[PremiumSubscriptions.startsAt].toString(),
                            expiresAt = it[PremiumSubscriptions.expiresAt].toString(),
                            createdAt = it[PremiumSubscriptions.createdAt].toString(),
                        )
                    }
            }
            call.respond(list)
        }

        get("/api/notifications") {
            val uid = call.requireActiveUser()
            val list = dbQuery {
                Notifications.selectAll()
                    .where { Notifications.userId eq uid }
                    .orderBy(Notifications.id, SortOrder.DESC)
                    .limit(100)
                    .map {
                        NotificationDto(
                            id = it[Notifications.id],
                            type = it[Notifications.type],
                            title = it[Notifications.title],
                            body = it[Notifications.body],
                            isRead = it[Notifications.isRead],
                            createdAt = it[Notifications.createdAt].toString(),
                        )
                    }
            }
            call.respond(list)
        }

        post("/api/notifications/read") {
            val uid = call.requireActiveUser()
            dbQuery {
                Notifications.update({ (Notifications.userId eq uid) and (Notifications.isRead eq false) }) {
                    it[Notifications.isRead] = true
                }
            }
            call.respond(OkBody(message = "Уведомления отмечены прочитанными"))
        }
    }
}
