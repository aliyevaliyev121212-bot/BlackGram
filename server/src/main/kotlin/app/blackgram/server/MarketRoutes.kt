package app.blackgram.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Instant

private const val MAX_PRICE = 1_000_000_000L

fun Route.marketRoutes(urls: Urls) {
    authenticate("auth") {
        get("/api/market/listings") {
            call.requireActiveUser()
            val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 100)
            val offset = (call.request.queryParameters["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
            val q = call.request.queryParameters["q"]?.trim()?.lowercase().orEmpty()
            val category = call.request.queryParameters["category"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val rarity = call.request.queryParameters["rarity"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val minPrice = call.request.queryParameters["minPrice"]?.toLongOrNull()
            val maxPrice = call.request.queryParameters["maxPrice"]?.toLongOrNull()
            val sort = call.request.queryParameters["sort"]?.lowercase() ?: "newest"

            val list = dbQuery {
                val all = Listings
                    .join(GiftItems, JoinType.INNER, Listings.itemId, GiftItems.id)
                    .join(GiftModels, JoinType.INNER, GiftItems.modelId, GiftModels.id)
                    .join(Users, JoinType.INNER, Listings.sellerId, Users.id)
                    .selectAll()
                    .where { Listings.status eq "ACTIVE" }
                    .orderBy(Listings.id, SortOrder.DESC)
                    .map {
                        ListingDto(
                            id = it[Listings.id],
                            price = it[Listings.price],
                            sellerName = it[Users.username],
                            sellerId = it[Listings.sellerId],
                            status = it[Listings.status],
                            createdAt = it[Listings.createdAt].toString(),
                            item = itemDto(it, urls),
                        )
                    }
                    .filter { l ->
                        (q.isEmpty() || l.item.model.name.lowercase().contains(q) || l.sellerName.lowercase().contains(q)) &&
                            (category == null || l.item.model.category == category) &&
                            (rarity == null || l.item.model.rarity == rarity) &&
                            (minPrice == null || l.price >= minPrice) &&
                            (maxPrice == null || l.price <= maxPrice)
                    }
                val sorted = when (sort) {
                    "price_asc" -> all.sortedBy { it.price }
                    "price_desc" -> all.sortedByDescending { it.price }
                    else -> all
                }
                sorted.drop(offset).take(limit)
            }
            call.respond(list)
        }

        get("/api/market/history") {
            val uid = call.requireActiveUser()
            val list = dbQuery {
                val feePercent = getSettingLong("market_fee_percent", 5L).coerceIn(0L, 50L)
                val soldListings = Listings
                    .join(GiftItems, JoinType.INNER, Listings.itemId, GiftItems.id)
                    .join(GiftModels, JoinType.INNER, GiftItems.modelId, GiftModels.id)
                    .selectAll()
                    .where { Listings.status eq "SOLD" }
                    .orderBy(Listings.closedAt, SortOrder.DESC)
                    .limit(100)
                    .toList()
                val transfers = GiftTransfers.selectAll()
                    .where { GiftTransfers.transferType eq "MARKET_BUY" }
                    .orderBy(GiftTransfers.id, SortOrder.DESC)
                    .limit(200)
                    .toList()
                val userIds = (soldListings.map { it[Listings.sellerId] } +
                    transfers.flatMap { listOfNotNull(it[GiftTransfers.fromUserId], it[GiftTransfers.toUserId]) }).toSet()
                val names = if (userIds.isEmpty()) emptyMap() else {
                    Users.selectAll().where { Users.id inList userIds }.associate { it[Users.id] to it[Users.username] }
                }

                soldListings.mapNotNull { l ->
                    val itemId = l[Listings.itemId]
                    val sellerId = l[Listings.sellerId]
                    val transfer = transfers.firstOrNull {
                        it[GiftTransfers.itemId] == itemId && it[GiftTransfers.fromUserId] == sellerId
                    }
                    val buyerId = transfer?.get(GiftTransfers.toUserId)
                    if (sellerId != uid && buyerId != uid) return@mapNotNull null
                    val price = l[Listings.price]
                    val fee = price * feePercent / 100
                    MarketDealDto(
                        listingId = l[Listings.id],
                        itemName = l[GiftModels.name],
                        serial = l[GiftItems.serial],
                        price = price,
                        fee = fee,
                        role = if (sellerId == uid) "SELLER" else "BUYER",
                        counterparty = if (sellerId == uid) (names[buyerId] ?: "покупатель") else (names[sellerId] ?: "продавец"),
                        closedAt = (l[Listings.closedAt] ?: l[Listings.createdAt]).toString(),
                    )
                }
            }
            call.respond(list)
        }

        post("/api/market/listings") {
            val uid = call.requireActiveUser()
            val req = call.receive<CreateListingRequest>()
            if (req.price !in 1..MAX_PRICE) badRequest("Цена: от 1 до $MAX_PRICE звёзд")
            val id = dbQuery {
                val item = GiftItems.selectAll().where { GiftItems.id eq req.itemId }.forUpdate().singleOrNull()
                    ?: notFound("Предмет не найден")
                if (item[GiftItems.ownerId] != uid) forbidden("Это не ваш предмет")
                val already = Listings.selectAll()
                    .where { (Listings.itemId eq req.itemId) and (Listings.status eq "ACTIVE") }.any()
                if (already) conflict("Предмет уже выставлен")
                Listings.insert {
                    it[Listings.itemId] = req.itemId
                    it[Listings.sellerId] = uid
                    it[Listings.price] = req.price
                }[Listings.id]
            }
            call.respond(HttpStatusCode.Created, OkBody(message = "Лот #$id создан"))
        }

        delete("/api/market/listings/{id}") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            dbQuery {
                val l = Listings.selectAll().where { Listings.id eq id }.forUpdate().singleOrNull()
                    ?: notFound("Лот не найден")
                if (l[Listings.sellerId] != uid) forbidden("Это не ваш лот")
                if (l[Listings.status] != "ACTIVE") conflict("Лот уже закрыт")
                Listings.update({ Listings.id eq id }) {
                    it[Listings.status] = "CANCELLED"
                    it[Listings.closedAt] = Instant.now()
                }
            }
            call.respond(OkBody(message = "Лот снят"))
        }

        post("/api/market/listings/{id}/buy") {
            val buyerId = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            dbQuery {
                val l = Listings.selectAll().where { Listings.id eq id }.forUpdate().singleOrNull()
                    ?: notFound("Лот не найден")
                if (l[Listings.status] != "ACTIVE") conflict("Лот уже продан или снят")
                val sellerId = l[Listings.sellerId]
                if (sellerId == buyerId) conflict("Нельзя купить свой лот")
                val price = l[Listings.price]
                val feePercent = getSettingLong("market_fee_percent", 5L).coerceIn(0L, 50L)
                val fee = price * feePercent / 100
                changeStars(buyerId, -price, "market_buy:$id")
                changeStars(sellerId, price - fee, "market_sell:$id")
                val itemId = l[Listings.itemId]
                GiftItems.update({ GiftItems.id eq itemId }) { it[GiftItems.ownerId] = buyerId }
                Listings.update({ Listings.id eq id }) {
                    it[Listings.status] = "SOLD"
                    it[Listings.closedAt] = Instant.now()
                }
                recordGiftTransfer(itemId, sellerId, buyerId, "MARKET_BUY", price, "Лот #$id")
                val item = GiftItems.join(GiftModels, JoinType.INNER, GiftItems.modelId, GiftModels.id)
                    .selectAll().where { GiftItems.id eq itemId }.single()
                createNotification(
                    userId = sellerId,
                    type = "MARKET_SALE",
                    title = "Лот продан: ${item[GiftModels.name]} #${item[GiftItems.serial]}",
                    body = "Зачислено ${price - fee} STARS (комиссия $feePercent%: $fee STARS)",
                )
                audit(buyerId, "market_buy", "listing=$id price=$price fee=$fee seller=$sellerId")
            }
            call.respond(OkBody(message = "Покупка завершена"))
        }

        post("/api/market/listings/{id}/report") {
            val uid = call.requireActiveUser()
            val id = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val req = call.receive<ReportListingRequest>()
            if (req.reason.isBlank() || req.reason.length > 300) badRequest("Причина жалобы: 1–300 символов")
            dbQuery {
                if (Listings.selectAll().where { Listings.id eq id }.empty()) notFound("Лот не найден")
                MarketReports.insert {
                    it[MarketReports.listingId] = id
                    it[MarketReports.reporterId] = uid
                    it[MarketReports.reason] = req.reason.trim()
                }
                audit(uid, "market_report", "listing=$id")
            }
            call.respond(HttpStatusCode.Created, OkBody(message = "Жалоба отправлена на модерацию"))
        }
    }
}
