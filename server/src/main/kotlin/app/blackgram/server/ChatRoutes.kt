package app.blackgram.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.patch
import io.ktor.server.routing.delete
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

@Serializable
data class WsEvent(
    val type: String,
    val chatId: Long? = null,
    val message: MessageDto? = null,
    val messageIds: List<Long>? = null,
    val status: String? = null,
    val userId: Long? = null,
    val isOnline: Boolean? = null,
)

@Serializable
data class WsClientEvent(
    val type: String,
    val chatId: Long? = null,
    val messageId: Long? = null,
)

class ChatHub {
    private val sessions = ConcurrentHashMap<Long, CopyOnWriteArraySet<WebSocketSession>>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun register(userId: Long, session: WebSocketSession): Boolean {
        val active = sessions.computeIfAbsent(userId) { CopyOnWriteArraySet() }
        val wasOffline = active.isEmpty()
        active.add(session)
        return wasOffline
    }

    fun unregister(userId: Long, session: WebSocketSession): Boolean {
        var becameOffline = false
        sessions.computeIfPresent(userId) { _, active ->
            active.remove(session)
            becameOffline = active.isEmpty()
            active.takeIf { it.isNotEmpty() }
        }
        return becameOffline
    }

    fun isOnline(userId: Long): Boolean = sessions[userId]?.isNotEmpty() == true

    suspend fun sendTo(userId: Long, event: WsEvent) {
        val set = sessions[userId] ?: return
        val payload = json.encodeToString(event)
        set.forEach { s ->
            runCatching { s.send(Frame.Text(payload)) }.onFailure { set.remove(s) }
        }
    }
}

private fun Transaction.messageDto(r: org.jetbrains.exposed.sql.ResultRow, senderName: String, urls: Urls) = MessageDto(
    id = r[Messages.id],
    chatId = r[Messages.chatId],
    senderId = r[Messages.senderId],
    senderUsername = senderName,
    clientMsgId = r[Messages.clientMsgId],
    body = r[Messages.body],
    attachmentUrl = urls.media(r[Messages.attachmentFile]),
    attachmentType = r[Messages.attachmentType],
    attachmentName = r[Messages.attachmentName],
    attachmentSize = r[Messages.attachmentSize],
    giftItemId = r[Messages.giftItemId],
    status = r[Messages.status],
    deliveredAt = r[Messages.deliveredAt]?.toString(),
    readAt = r[Messages.readAt]?.toString(),
    createdAt = r[Messages.createdAt].toString(),
    replyToMessageId = r[Messages.replyToMessageId],
    editedAt = r[Messages.editedAt]?.toString(),
    isDeleted = r[Messages.isDeleted],
)

private fun Transaction.requireChatMember(chatId: Long, userId: Long): org.jetbrains.exposed.sql.ResultRow {
    val chat = Chats.selectAll().where { Chats.id eq chatId }.singleOrNull() ?: notFound("Чат не найден")
    if (chat[Chats.userA] != userId && chat[Chats.userB] != userId) forbidden("Нет доступа к этому чату")
    return chat
}

fun Route.chatRoutes(cfg: AppConfig, hub: ChatHub, urls: Urls) {
    val wsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val wsEventLimiter = RateLimiter(maxHits = 120, windowMs = 60_000)
    val chatCreateLimiter = RateLimiter(maxHits = 20, windowMs = 60_000)
    val messageSendLimiter = RateLimiter(maxHits = 60, windowMs = 60_000)

    authenticate("auth") {
        get("/api/chats") {
            val uid = call.requireActiveUser()
            val list = dbQuery {
                val chats = Chats.selectAll()
                    .where { (Chats.userA eq uid) or (Chats.userB eq uid) }
                    .orderBy(Chats.lastMessageAt, SortOrder.DESC)
                    .toList()
                val partnerIds = chats.map { if (it[Chats.userA] == uid) it[Chats.userB] else it[Chats.userA] }.toSet()
                val partners = if (partnerIds.isEmpty()) emptyMap() else {
                    Users.selectAll().where { Users.id inList partnerIds }.associateBy { it[Users.id] }
                }
                val partnerNums = numbersByUser(partnerIds)
                val now = Instant.now()

                chats.mapNotNull { c ->
                    val chatId = c[Chats.id]
                    val partnerId = if (c[Chats.userA] == uid) c[Chats.userB] else c[Chats.userA]
                    val partnerRow = partners[partnerId] ?: return@mapNotNull null
                    val lastMsgRow = Messages.selectAll()
                        .where { Messages.chatId eq chatId }
                        .orderBy(Messages.id, SortOrder.DESC)
                        .limit(1)
                        .singleOrNull()
                    val lastMsg = lastMsgRow?.let { m ->
                        val senderName = if (m[Messages.senderId] == uid) "me" else partnerRow[Users.username]
                        messageDto(m, senderName, urls)
                    }
                    val unread = Messages.selectAll().where {
                        (Messages.chatId eq chatId) and (Messages.senderId neq uid) and (Messages.status neq "READ")
                    }.count().toInt()

                    ChatDto(
                        id = chatId,
                        partner = ChatPartnerDto(
                            id = partnerId,
                            username = partnerRow[Users.username],
                            displayName = partnerRow[Users.displayName],
                            avatarUrl = urls.file(partnerRow[Users.avatarFile]),
                            premiumUntil = partnerRow[Users.premiumUntil]?.takeIf { it.isAfter(now) }?.toString(),
                            numbers = partnerNums[partnerId].orEmpty(),
                            isOnline = hub.isOnline(partnerId),
                        ),
                        lastMessage = lastMsg,
                        unreadCount = unread,
                        lastMessageAt = c[Chats.lastMessageAt].toString(),
                    )
                }
            }
            call.respond(list)
        }

        post("/api/chats") {
            val uid = call.requireActiveUser()
            if (!chatCreateLimiter.allow("chat-create:$uid")) {
                call.respond(HttpStatusCode.TooManyRequests, ErrorBody("Слишком много запросов на создание чатов. Попробуй позже."))
                return@post
            }
            val req = call.receive<CreateChatRequest>()
            val (chatId, partnerRow, partnerNums) = dbQuery {
                val target = findUserByLoginOrNumber(req.target) ?: notFound("Пользователь «${req.target}» не найден")
                val targetId = target[Users.id]
                if (targetId == uid) conflict("Нельзя создать чат с самим собой")
                if (target[Users.isBanned]) conflict("Пользователь заблокирован")
                val a = minOf(uid, targetId)
                val b = maxOf(uid, targetId)
                val existing = Chats.selectAll().where { (Chats.userA eq a) and (Chats.userB eq b) }.singleOrNull()
                val cid = existing?.get(Chats.id) ?: Chats.insert {
                    it[Chats.userA] = a
                    it[Chats.userB] = b
                }[Chats.id]
                Triple(cid, target, numbersOf(targetId))
            }
            val now = Instant.now()
            val dto = dbQuery {
                val c = Chats.selectAll().where { Chats.id eq chatId }.single()
                ChatDto(
                    id = chatId,
                    partner = ChatPartnerDto(
                        id = partnerRow[Users.id],
                        username = partnerRow[Users.username],
                        displayName = partnerRow[Users.displayName],
                        avatarUrl = urls.file(partnerRow[Users.avatarFile]),
                        premiumUntil = partnerRow[Users.premiumUntil]?.takeIf { it.isAfter(now) }?.toString(),
                        numbers = partnerNums,
                        isOnline = hub.isOnline(partnerRow[Users.id]),
                    ),
                    lastMessage = null,
                    unreadCount = 0,
                    lastMessageAt = c[Chats.lastMessageAt].toString(),
                )
            }
            call.respond(HttpStatusCode.Created, dto)
        }

        get("/api/chats/{id}/messages") {
            val uid = call.requireActiveUser()
            val chatId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 200)
            val beforeId = call.request.queryParameters["beforeId"]?.toLongOrNull()

            val (partnerId, deliveredIds, list) = dbQuery {
                val chat = requireChatMember(chatId, uid)
                val otherId = if (chat[Chats.userA] == uid) chat[Chats.userB] else chat[Chats.userA]
                val now = Instant.now()

                // Помечаем входящие SENT как DELIVERED при получении истории
                val undelivered = Messages.selectAll().where {
                    (Messages.chatId eq chatId) and (Messages.senderId eq otherId) and (Messages.status eq "SENT")
                }.map { it[Messages.id] }
                if (undelivered.isNotEmpty()) {
                    Messages.update({ Messages.id inList undelivered }) {
                        it[Messages.status] = "DELIVERED"
                        it[Messages.deliveredAt] = now
                    }
                }

                val rows = Messages.selectAll()
                    .where {
                        if (beforeId != null) (Messages.chatId eq chatId) and (Messages.id less beforeId)
                        else (Messages.chatId eq chatId)
                    }
                    .orderBy(Messages.id, SortOrder.DESC)
                    .limit(limit)
                    .toList()
                    .reversed()

                val senderIds = rows.map { it[Messages.senderId] }.toSet()
                val names = if (senderIds.isEmpty()) emptyMap() else {
                    Users.selectAll().where { Users.id inList senderIds }.associate { it[Users.id] to it[Users.username] }
                }
                val dtos = rows.map { m -> messageDto(m, names[m[Messages.senderId]] ?: "user", urls) }
                Triple(otherId, undelivered, dtos)
            }

            if (deliveredIds.isNotEmpty()) {
                hub.sendTo(partnerId, WsEvent(type = "status", chatId = chatId, messageIds = deliveredIds, status = "DELIVERED"))
            }
            call.respond(list)
        }

        post("/api/chats/{id}/messages") {
            val uid = call.requireActiveUser()
            if (!messageSendLimiter.allow("message-send:$uid")) {
                call.respond(HttpStatusCode.TooManyRequests, ErrorBody("Слишком много сообщений. Попробуй позже."))
                return@post
            }
            val chatId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val req = call.receive<SendMessageRequest>()
            val bodyTrimmed = req.body.trim()
            if (bodyTrimmed.isEmpty() && req.attachmentFile == null && req.giftItemId == null) {
                badRequest("Сообщение не может быть пустым")
            }
            if (bodyTrimmed.length > 4000) badRequest("Сообщение слишком длинное (макс. 4000 символов)")
            val attType = req.attachmentType.uppercase()
            if (attType !in setOf("NONE", "PHOTO", "VIDEO", "DOCUMENT", "GIFT")) badRequest("Некорректный тип вложения")

            val clientMsgId = req.clientMsgId?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
            val (partnerId, dto) = dbQuery {
                val chat = requireChatMember(chatId, uid)
                val otherId = if (chat[Chats.userA] == uid) chat[Chats.userB] else chat[Chats.userA]
                val sender = Users.selectAll().where { Users.id eq uid }.single()

                if (clientMsgId != null) {
                    val dup = Messages.selectAll().where {
                        (Messages.senderId eq uid) and (Messages.clientMsgId eq clientMsgId)
                    }.singleOrNull()
                    if (dup != null) {
                        return@dbQuery otherId to messageDto(dup, sender[Users.username], urls)
                    }
                }

                if (req.attachmentFile != null) {
                    if (!Validation.fileName(req.attachmentFile)) badRequest("Некорректное имя файла")
                    val media = MediaAccess.selectAll().where { MediaAccess.fileName eq req.attachmentFile }.singleOrNull()
                        ?: badRequest("Вложение не загружено")
                    if (media[MediaAccess.ownerId] != uid) forbidden("Нельзя использовать чужое вложение")
                    if (media[MediaAccess.chatId] == null) {
                        MediaAccess.update({ MediaAccess.fileName eq req.attachmentFile }) {
                            it[MediaAccess.chatId] = chatId
                        }
                    } else if (media[MediaAccess.chatId] != chatId) {
                        forbidden("Вложение принадлежит другому чату")
                    }
                }

                if (req.giftItemId != null) {
                    val item = GiftItems.selectAll().where { GiftItems.id eq req.giftItemId }.singleOrNull()
                        ?: notFound("Подарок не найден")
                    if (item[GiftItems.ownerId] != uid && item[GiftItems.ownerId] != otherId) {
                        forbidden("Нет прав прикреплять этот подарок")
                    }
                }

                if (req.replyToMessageId != null) {
                    val parent = Messages.selectAll().where { Messages.id eq req.replyToMessageId }.singleOrNull()
                        ?: notFound("Сообщение для ответа не найдено")
                    if (parent[Messages.chatId] != chatId || parent[Messages.isDeleted]) badRequest("Нельзя ответить на это сообщение")
                }

                val now = Instant.now()
                val initialStatus = if (hub.isOnline(otherId)) "DELIVERED" else "SENT"
                val msgId = Messages.insert {
                    it[Messages.chatId] = chatId
                    it[Messages.senderId] = uid
                    it[Messages.clientMsgId] = clientMsgId
                    it[Messages.body] = bodyTrimmed
                    it[Messages.attachmentFile] = req.attachmentFile
                    it[Messages.attachmentType] = attType
                    it[Messages.attachmentName] = req.attachmentName?.take(255)
                    it[Messages.attachmentSize] = req.attachmentSize
                    it[Messages.giftItemId] = req.giftItemId
                    it[Messages.replyToMessageId] = req.replyToMessageId
                    it[Messages.status] = initialStatus
                    if (initialStatus == "DELIVERED") it[Messages.deliveredAt] = now
                }[Messages.id]

                Chats.update({ Chats.id eq chatId }) { it[Chats.lastMessageAt] = now }
                val row = Messages.selectAll().where { Messages.id eq msgId }.single()
                otherId to messageDto(row, sender[Users.username], urls)
            }

            hub.sendTo(partnerId, WsEvent(type = "message", chatId = chatId, message = dto))
            hub.sendTo(uid, WsEvent(type = "message", chatId = chatId, message = dto))
            call.respond(HttpStatusCode.Created, dto)
        }

        patch("/api/chats/{id}/messages/{messageId}") {
            val uid = call.requireActiveUser()
            val chatId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id чата")
            val messageId = call.parameters["messageId"]?.toLongOrNull() ?: badRequest("Некорректный id сообщения")
            val body = call.receive<EditMessageRequest>().body.trim()
            if (body.isBlank()) badRequest("Текст сообщения не может быть пустым")
            if (body.length > 4000) badRequest("Сообщение слишком длинное (макс. 4000 символов)")
            val (partnerId, dto) = dbQuery {
                requireChatMember(chatId, uid)
                val row = Messages.selectAll().where { Messages.id eq messageId }.singleOrNull() ?: notFound("Сообщение не найдено")
                if (row[Messages.chatId] != chatId) notFound("Сообщение не найдено")
                if (row[Messages.senderId] != uid) forbidden("Можно редактировать только свои сообщения")
                if (row[Messages.isDeleted]) conflict("Удалённое сообщение нельзя редактировать")
                if (row[Messages.attachmentFile] != null || row[Messages.giftItemId] != null) badRequest("Редактирование вложений пока не поддерживается")
                Messages.update({ Messages.id eq messageId }) {
                    it[Messages.body] = body
                    it[Messages.editedAt] = Instant.now()
                }
                val updated = Messages.selectAll().where { Messages.id eq messageId }.single()
                val chat = Chats.selectAll().where { Chats.id eq chatId }.single()
                val partner = if (chat[Chats.userA] == uid) chat[Chats.userB] else chat[Chats.userA]
                val username = Users.selectAll().where { Users.id eq uid }.single()[Users.username]
                partner to messageDto(updated, username, urls)
            }
            hub.sendTo(partnerId, WsEvent(type = "message", chatId = chatId, message = dto))
            hub.sendTo(uid, WsEvent(type = "message", chatId = chatId, message = dto))
            call.respond(dto)
        }

        delete("/api/chats/{id}/messages/{messageId}") {
            val uid = call.requireActiveUser()
            val chatId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id чата")
            val messageId = call.parameters["messageId"]?.toLongOrNull() ?: badRequest("Некорректный id сообщения")
            val (partnerId, dto) = dbQuery {
                requireChatMember(chatId, uid)
                val row = Messages.selectAll().where { Messages.id eq messageId }.singleOrNull() ?: notFound("Сообщение не найдено")
                if (row[Messages.chatId] != chatId) notFound("Сообщение не найдено")
                if (row[Messages.senderId] != uid) forbidden("Можно удалить только свои сообщения")
                if (!row[Messages.isDeleted]) {
                    Messages.update({ Messages.id eq messageId }) {
                        it[Messages.body] = ""
                        it[Messages.attachmentFile] = null
                        it[Messages.attachmentType] = "NONE"
                        it[Messages.attachmentName] = null
                        it[Messages.attachmentSize] = null
                        it[Messages.giftItemId] = null
                        it[Messages.isDeleted] = true
                    }
                }
                val updated = Messages.selectAll().where { Messages.id eq messageId }.single()
                val chat = Chats.selectAll().where { Chats.id eq chatId }.single()
                val partner = if (chat[Chats.userA] == uid) chat[Chats.userB] else chat[Chats.userA]
                val username = Users.selectAll().where { Users.id eq uid }.single()[Users.username]
                partner to messageDto(updated, username, urls)
            }
            hub.sendTo(partnerId, WsEvent(type = "message", chatId = chatId, message = dto))
            hub.sendTo(uid, WsEvent(type = "message", chatId = chatId, message = dto))
            call.respond(dto)
        }

        post("/api/chats/{id}/read") {
            val uid = call.requireActiveUser()
            val chatId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val (partnerId, readIds) = dbQuery {
                val chat = requireChatMember(chatId, uid)
                val otherId = if (chat[Chats.userA] == uid) chat[Chats.userB] else chat[Chats.userA]
                val now = Instant.now()
                val unreadIds = Messages.selectAll().where {
                    (Messages.chatId eq chatId) and (Messages.senderId eq otherId) and (Messages.status neq "READ")
                }.map { it[Messages.id] }
                if (unreadIds.isNotEmpty()) {
                    Messages.update({ Messages.id inList unreadIds }) {
                        it[Messages.status] = "READ"
                        it[Messages.readAt] = now
                    }
                }
                otherId to unreadIds
            }
            if (readIds.isNotEmpty()) {
                hub.sendTo(partnerId, WsEvent(type = "status", chatId = chatId, messageIds = readIds, status = "READ"))
            }
            call.respond(OkBody(message = "Прочитано: ${readIds.size}"))
        }
    }

    webSocket("/ws/chat") {
        val rawToken = call.request.queryParameters["token"]
            ?: call.request.headers["Authorization"]?.removePrefix("Bearer ")?.trim()
        if (rawToken.isNullOrBlank()) {
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Missing token"))
            return@webSocket
        }
        val uid = runCatching {
            val verifier = JWT.require(Algorithm.HMAC256(cfg.jwtSecret)).withIssuer(cfg.jwtIssuer).build()
            val jwt = verifier.verify(rawToken)
            val userId = jwt.getClaim("uid").asLong() ?: error("no uid")
            val jti = jwt.getClaim("jti").asString()?.takeIf { it.isNotBlank() } ?: error("no jti")
            dbQuery {
                val u = Users.selectAll().where { Users.id eq userId }.singleOrNull() ?: error("no user")
                if (u[Users.isBanned]) error("banned")
                val s = UserSessions.selectAll().where {
                    (UserSessions.jti eq jti) and (UserSessions.userId eq userId)
                }.singleOrNull() ?: error("no session")
                if (s[UserSessions.revokedAt] != null || !s[UserSessions.expiresAt].isAfter(Instant.now())) {
                    error("revoked")
                }
            }
            userId
        }.getOrNull()

        if (uid == null) {
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
            return@webSocket
        }

        val becameOnline = hub.register(uid, this)
        if (becameOnline) {
            val contacts = dbQuery {
                Chats.selectAll().where { (Chats.userA eq uid) or (Chats.userB eq uid) }
                    .map { if (it[Chats.userA] == uid) it[Chats.userB] else it[Chats.userA] }.distinct()
            }
            contacts.forEach { hub.sendTo(it, WsEvent(type = "presence", userId = uid, isOnline = true)) }
        }
        try {
            send(Frame.Text(wsJson.encodeToString(WsEvent(type = "connected", userId = uid))))
            for (frame in incoming) {
                if (frame is Frame.Text) {
                    if (!wsEventLimiter.allow("ws:$uid")) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Too many events"))
                        break
                    }
                    val ev = runCatching { wsJson.decodeFromString<WsClientEvent>(frame.readText()) }.getOrNull() ?: continue
                    val cid = ev.chatId ?: continue
                    when (ev.type) {
                        "typing" -> {
                            val partnerId = dbQuery {
                                val c = Chats.selectAll().where { Chats.id eq cid }.singleOrNull() ?: return@dbQuery null
                                if (c[Chats.userA] != uid && c[Chats.userB] != uid) return@dbQuery null
                                if (c[Chats.userA] == uid) c[Chats.userB] else c[Chats.userA]
                            }
                            if (partnerId != null) {
                                hub.sendTo(partnerId, WsEvent(type = "typing", chatId = cid, userId = uid))
                            }
                        }
                        "read" -> {
                            val (partnerId, readIds) = dbQuery {
                                val c = Chats.selectAll().where { Chats.id eq cid }.singleOrNull() ?: return@dbQuery null to emptyList()
                                if (c[Chats.userA] != uid && c[Chats.userB] != uid) return@dbQuery null to emptyList()
                                val otherId = if (c[Chats.userA] == uid) c[Chats.userB] else c[Chats.userA]
                                val now = Instant.now()
                                val ids = Messages.selectAll().where {
                                    (Messages.chatId eq cid) and (Messages.senderId eq otherId) and (Messages.status neq "READ")
                                }.map { it[Messages.id] }
                                if (ids.isNotEmpty()) {
                                    Messages.update({ Messages.id inList ids }) {
                                        it[Messages.status] = "READ"
                                        it[Messages.readAt] = now
                                    }
                                }
                                otherId to ids
                            }
                            if (partnerId != null && readIds.isNotEmpty()) {
                                hub.sendTo(partnerId, WsEvent(type = "status", chatId = cid, messageIds = readIds, status = "READ"))
                            }
                        }
                    }
                }
            }
        } finally {
            val becameOffline = hub.unregister(uid, this)
            if (becameOffline) {
                val contacts = dbQuery {
                    Chats.selectAll().where { (Chats.userA eq uid) or (Chats.userB eq uid) }
                        .map { if (it[Chats.userA] == uid) it[Chats.userB] else it[Chats.userA] }.distinct()
                }
                contacts.forEach { hub.sendTo(it, WsEvent(type = "presence", userId = uid, isOnline = false)) }
            }
        }
    }
}
