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
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update

fun Route.catalogRoutes(urls: Urls) {
    authenticate("auth") {
        get("/api/catalog/collections") {
            call.requireActiveUser()
            val list = dbQuery {
                val counts = GiftModels.selectAll()
                    .groupBy { it[GiftModels.collectionId] }
                    .mapValues { it.value.size }
                Collections.selectAll()
                    .where { Collections.isActive eq true }
                    .orderBy(Collections.id, SortOrder.ASC)
                    .map {
                        CollectionDto(
                            id = it[Collections.id],
                            slug = it[Collections.slug],
                            title = it[Collections.title],
                            description = it[Collections.description],
                            coverUrl = urls.file(it[Collections.coverFile]),
                            isActive = it[Collections.isActive],
                            itemsCount = counts[it[Collections.id]] ?: 0,
                        )
                    }
            }
            call.respond(list)
        }

        get("/api/catalog/gifts") {
            call.requireActiveUser()
            val collectionId = call.request.queryParameters["collectionId"]?.toLongOrNull()
            val category = call.request.queryParameters["category"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val rarity = call.request.queryParameters["rarity"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val q = call.request.queryParameters["q"]?.trim()?.lowercase().orEmpty()
            val list = dbQuery {
                GiftModels.selectAll()
                    .where { GiftModels.isActive eq true }
                    .orderBy(GiftModels.id, SortOrder.ASC)
                    .map { modelDto(it, urls) }
                    .filter { m ->
                        (collectionId == null || m.collectionId == collectionId) &&
                            (category == null || m.category == category) &&
                            (rarity == null || m.rarity == rarity) &&
                            (q.isEmpty() || m.name.lowercase().contains(q) || m.description.lowercase().contains(q))
                    }
            }
            call.respond(list)
        }

        get("/api/inventory") {
            val uid = call.requireActiveUser()
            val list = dbQuery {
                GiftItems.join(GiftModels, JoinType.INNER, GiftItems.modelId, GiftModels.id)
                    .selectAll()
                    .where { GiftItems.ownerId eq uid }
                    .orderBy(GiftItems.id, SortOrder.DESC)
                    .map { itemDto(it, urls) }
            }
            call.respond(list)
        }

        post("/api/gifts/buy") {
            val uid = call.requireActiveUser()
            val req = call.receive<BuyGiftRequest>()
            val idemKey = req.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }?.take(64)

            val result = dbQuery {
                if (idemKey != null) {
                    val cached = IdempotencyKeys.selectAll().where {
                        (IdempotencyKeys.userId eq uid) and
                            (IdempotencyKeys.idempotencyKey eq idemKey) and
                            (IdempotencyKeys.endpoint eq "gifts_buy")
                    }.singleOrNull()
                    if (cached != null) {
                        return@dbQuery Json.decodeFromString<GiftItemDto>(cached[IdempotencyKeys.responseJson])
                    }
                }

                val model = GiftModels.selectAll().where { GiftModels.id eq req.modelId }.forUpdate().singleOrNull()
                    ?: notFound("Подарок не найден")
                if (!model[GiftModels.isActive]) conflict("Подарок снят с продажи")
                val price = model[GiftModels.priceStars] ?: conflict("Этот подарок нельзя купить напрямую")

                val recipientRow = if (req.recipient.isNullOrBlank()) {
                    Users.selectAll().where { Users.id eq uid }.single()
                } else {
                    findUserByLoginOrNumber(req.recipient) ?: notFound("Получатель «${req.recipient}» не найден")
                }
                val recipientId = recipientRow[Users.id]
                if (recipientRow[Users.isBanned]) conflict("Получатель заблокирован")

                changeStars(uid, -price, "gift_buy:${req.modelId}")
                val isGiftToOther = recipientId != uid
                val itemId = mintItem(
                    modelId = req.modelId,
                    ownerId = recipientId,
                    transferType = if (isGiftToOther) "GIFT" else "MINT",
                    priceStars = price,
                    message = req.message,
                )
                if (isGiftToOther) {
                    val sender = Users.selectAll().where { Users.id eq uid }.single()
                    val msgNote = req.message?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let { ": «$it»" }.orEmpty()
                    createNotification(
                        userId = recipientId,
                        type = "GIFT_RECEIVED",
                        title = "Новый подарок: ${model[GiftModels.name]}",
                        body = "${sender[Users.username]} отправил вам подарок «${model[GiftModels.name]}»$msgNote",
                    )
                }
                audit(uid, "gift_buy", "model=${req.modelId} item=$itemId to=$recipientId price=$price")
                val dto = GiftItems.join(GiftModels, JoinType.INNER, GiftItems.modelId, GiftModels.id)
                    .selectAll()
                    .where { GiftItems.id eq itemId }
                    .single()
                    .let { itemDto(it, urls) }

                if (idemKey != null) {
                    IdempotencyKeys.insert {
                        it[IdempotencyKeys.userId] = uid
                        it[IdempotencyKeys.idempotencyKey] = idemKey
                        it[IdempotencyKeys.endpoint] = "gifts_buy"
                        it[IdempotencyKeys.statusCode] = HttpStatusCode.Created.value
                        it[IdempotencyKeys.responseJson] = Json.encodeToString(dto)
                    }
                }
                dto
            }
            call.respond(HttpStatusCode.Created, result)
        }

        post("/api/inventory/{id}/transfer") {
            val uid = call.requireActiveUser()
            val itemId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val req = call.receive<TransferGiftRequest>()
            val msg = dbQuery {
                val item = GiftItems.selectAll().where { GiftItems.id eq itemId }.forUpdate().singleOrNull()
                    ?: notFound("Предмет не найден")
                if (item[GiftItems.ownerId] != uid) forbidden("Это не ваш предмет")
                val activeListing = Listings.selectAll()
                    .where { (Listings.itemId eq itemId) and (Listings.status eq "ACTIVE") }.any()
                if (activeListing) conflict("Сначала снимите предмет с маркетплейса")

                val target = findUserByLoginOrNumber(req.recipient) ?: notFound("Получатель «${req.recipient}» не найден")
                val targetId = target[Users.id]
                if (targetId == uid) conflict("Предмет уже принадлежит вам")
                if (target[Users.isBanned]) conflict("Получатель заблокирован")

                GiftItems.update({ GiftItems.id eq itemId }) { it[GiftItems.ownerId] = targetId }
                recordGiftTransfer(itemId, uid, targetId, "TRANSFER", null, req.message)
                val sender = Users.selectAll().where { Users.id eq uid }.single()
                val model = GiftModels.selectAll().where { GiftModels.id eq item[GiftItems.modelId] }.single()
                createNotification(
                    userId = targetId,
                    type = "GIFT_TRANSFER",
                    title = "Получен предмет ${model[GiftModels.name]} #${item[GiftItems.serial]}",
                    body = "${sender[Users.username]} передал вам предмет из инвентаря",
                )
                audit(uid, "gift_transfer", "item=$itemId to=$targetId")
                "Предмет #$itemId передан пользователю ${target[Users.username]}"
            }
            call.respond(OkBody(message = msg))
        }

        get("/api/inventory/{id}/history") {
            call.requireActiveUser()
            val itemId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val list = dbQuery {
                if (GiftItems.selectAll().where { GiftItems.id eq itemId }.empty()) notFound("Предмет не найден")
                val rows = GiftTransfers.selectAll()
                    .where { GiftTransfers.itemId eq itemId }
                    .orderBy(GiftTransfers.id, SortOrder.DESC)
                    .toList()
                val userIds = rows.flatMap { listOfNotNull(it[GiftTransfers.fromUserId], it[GiftTransfers.toUserId]) }.toSet()
                val names = if (userIds.isEmpty()) emptyMap() else {
                    Users.selectAll().where { Users.id inList userIds }.associate { it[Users.id] to it[Users.username] }
                }
                rows.map {
                    GiftTransferDto(
                        id = it[GiftTransfers.id],
                        itemId = it[GiftTransfers.itemId],
                        fromUsername = it[GiftTransfers.fromUserId]?.let { id -> names[id] },
                        toUsername = names[it[GiftTransfers.toUserId]] ?: "user#${it[GiftTransfers.toUserId]}",
                        transferType = it[GiftTransfers.transferType],
                        priceStars = it[GiftTransfers.priceStars],
                        message = it[GiftTransfers.message],
                        createdAt = it[GiftTransfers.createdAt].toString(),
                    )
                }
            }
            call.respond(list)
        }
    }
}
