package app.blackgram.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.origin
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Instant

fun Route.authRoutes(
    cfg: AppConfig,
    storage: FileStorage,
    urls: Urls,
    sendAuthCodeToTelegram: (suspend (telegramUserId: Long, messageHtml: String) -> Unit)? = null,
) {
    val authLimiter = RateLimiter(maxHits = 12, windowMs = 60_000)
    val otpLimiter = RateLimiter(maxHits = 6, windowMs = 60_000)
    val userSearchLimiter = RateLimiter(maxHits = 30, windowMs = 60_000)

    route("/api/auth") {
        post("/register") {
            if (!authLimiter.allow("reg:" + call.request.origin.remoteHost)) {
                throw ApiException(HttpStatusCode.TooManyRequests, "Слишком много попыток, подождите минуту")
            }
            val req = call.receive<RegisterRequest>()
            Validation.username(req.username)?.let { badRequest(it) }
            Validation.password(req.password)?.let { badRequest(it) }
            val name = req.username.lowercase()
            val hash = hashPassword(req.password)
            val result = dbQuery {
                if (Users.selectAll().where { Users.username eq name }.any()) conflict("Логин уже занят")
                val id = Users.insert {
                    it[Users.username] = name
                    it[Users.passwordHash] = hash
                    it[Users.displayName] = req.username.trim()
                }[Users.id]
                req.region?.takeIf { it.isNotBlank() }?.let { claimNumber(id, it.trim(), allowPaid = false) }
                val bonusAwarded = grantWelcomeBonusIfEligible(id)
                val token = createSessionToken(cfg, id, req.deviceInfo ?: "Android")
                val user = fullUserDto(Users.selectAll().where { Users.id eq id }.single(), urls)
                AuthResponse(
                    token = token,
                    user = user,
                    welcomeBonusAwarded = bonusAwarded,
                    welcomeMessage = if (bonusAwarded) WELCOME_BONUS_MESSAGE else null,
                )
            }
            call.respond(HttpStatusCode.Created, result)
        }

        post("/login") {
            if (!authLimiter.allow("login:" + call.request.origin.remoteHost)) {
                throw ApiException(HttpStatusCode.TooManyRequests, "Слишком много попыток, подождите минуту")
            }
            val req = call.receive<CredentialsRequest>()
            val row = dbQuery { findUserByLoginOrNumber(req.username) }
            if (row == null || !verifyPassword(req.password, row[Users.passwordHash])) {
                throw ApiException(HttpStatusCode.Unauthorized, "Неверный логин или пароль")
            }
            if (row[Users.isBanned]) {
                val reason = row[Users.banReason]?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                throw ApiException(HttpStatusCode.Forbidden, "Аккаунт заблокирован$reason")
            }
            val resp = dbQuery {
                val token = createSessionToken(cfg, row[Users.id], req.deviceInfo ?: "Android")
                AuthResponse(
                    token = token,
                    user = fullUserDto(Users.selectAll().where { Users.id eq row[Users.id] }.single(), urls),
                    welcomeBonusAwarded = false,
                    welcomeMessage = null,
                )
            }
            call.respond(resp)
        }

        /** Запрос одноразового кода BLACKGRAM через BLACKGRAM AUTH BOT по выданному виртуальному номеру. */
        post("/request-code") {
            if (sendAuthCodeToTelegram == null) {
                throw ApiException(HttpStatusCode.ServiceUnavailable, "BLACKGRAM AUTH BOT is not configured")
            }
            val host = call.request.origin.remoteHost
            if (!otpLimiter.allow("otp-req:$host")) {
                throw ApiException(HttpStatusCode.TooManyRequests, "Слишком много запросов кода, подождите минуту")
            }
            val req = call.receive<RequestCodeRequest>()
            val phone = PhoneNumbers.normalize(req.virtualNumber) ?: badRequest("Некорректный виртуальный номер")
            val purpose = req.purpose.uppercase()
            if (purpose !in setOf("REGISTER", "LOGIN")) badRequest("purpose: REGISTER или LOGIN")

            val (tgId, plainCode) = dbQuery {
                val binding = AuthBotNumbers.selectAll().where { AuthBotNumbers.virtualNumber eq phone }.singleOrNull()
                    ?: notFound("Номер не привязан к BLACKGRAM AUTH BOT. Сначала получите номер в @${cfg.botUsername}")
                val tgUserId = binding[AuthBotNumbers.telegramUserId]
                if (!otpLimiter.allow("otp-tg:$tgUserId")) {
                    throw ApiException(HttpStatusCode.TooManyRequests, "Лимит отправки кодов исчерпан, подождите минуту")
                }
                if (purpose == "REGISTER") {
                    val existingTg = Users.selectAll().where { Users.telegramUserId eq tgUserId }.singleOrNull()
                    if (existingTg != null) {
                        conflict("Аккаунт для этого Telegram ID уже зарегистрирован — выполните вход")
                    }
                } else {
                    val existingNum = VirtualNumbers.selectAll().where { VirtualNumbers.number eq phone }.singleOrNull()
                        ?: notFound("Аккаунт с этим номером ещё не создан")
                    val user = Users.selectAll().where { Users.id eq existingNum[VirtualNumbers.userId] }.single()
                    if (user[Users.isBanned]) forbidden("Аккаунт заблокирован")
                }

                // Деактивируем предыдущие неиспользованные коды
                val now = Instant.now()
                AuthCodes.update({
                    (AuthCodes.virtualNumber eq phone) and (AuthCodes.usedAt.isNull())
                }) { it[AuthCodes.usedAt] = now }

                val code = generateOtpCode()
                AuthCodes.insert {
                    it[AuthCodes.telegramUserId] = tgUserId
                    it[AuthCodes.virtualNumber] = phone
                    it[AuthCodes.codeHash] = sha256Hex(code)
                    it[AuthCodes.purpose] = purpose
                    it[AuthCodes.expiresAt] = now.plusSeconds(300)
                }
                tgUserId to code
            }

            sendAuthCodeToTelegram(
                    tgId,
                    "🔐 <b>Код подтверждения BLACKGRAM</b>\n\n" +
                        "Номер: <code>$phone</code>\n" +
                        "Одноразовый код: <code>$plainCode</code>\n" +
                        "Действует 5 минут. Никому не передавайте этот код.",
            )
            call.respond(OkBody(message = "Одноразовый код отправлен в @${cfg.botUsername}"))
        }

        /** Подтверждение одноразового кода BLACKGRAM: завершение регистрации (с бонусом 1000 STARS) или входа. */
        post("/verify-code") {
            val host = call.request.origin.remoteHost
            if (!otpLimiter.allow("otp-ver:$host")) {
                throw ApiException(HttpStatusCode.TooManyRequests, "Слишком много попыток проверки кода")
            }
            val req = call.receive<VerifyCodeRequest>()
            val phone = PhoneNumbers.normalize(req.virtualNumber) ?: badRequest("Некорректный виртуальный номер")
            val codeTrimmed = req.code.trim()
            if (!Regex("^[0-9]{6}$").matches(codeTrimmed)) badRequest("Код должен состоять из 6 цифр")

            var verificationError: ApiException? = null
            val resp = dbQuery {
                val now = Instant.now()
                val latestCode = AuthCodes.selectAll()
                    .where { (AuthCodes.virtualNumber eq phone) and (AuthCodes.usedAt.isNull()) }
                    .orderBy(AuthCodes.id, SortOrder.DESC)
                    .limit(1)
                    .forUpdate()
                    .singleOrNull()
                    ?: throw ApiException(HttpStatusCode.Unauthorized, "Активный код не найден, запросите новый")

                if (latestCode[AuthCodes.expiresAt].isBefore(now)) {
                    AuthCodes.update({ AuthCodes.id eq latestCode[AuthCodes.id] }) { it[AuthCodes.usedAt] = now }
                    verificationError = ApiException(HttpStatusCode.Unauthorized, "Срок действия кода истёк")
                    return@dbQuery null
                }
                val attempts = latestCode[AuthCodes.attempts] + 1
                if (attempts > latestCode[AuthCodes.maxAttempts]) {
                    AuthCodes.update({ AuthCodes.id eq latestCode[AuthCodes.id] }) {
                        it[AuthCodes.usedAt] = now
                        it[AuthCodes.attempts] = attempts
                    }
                    verificationError = ApiException(HttpStatusCode.TooManyRequests, "Превышено число попыток ввода кода")
                    return@dbQuery null
                }
                if (!constantTimeEquals(latestCode[AuthCodes.codeHash], sha256Hex(codeTrimmed))) {
                    AuthCodes.update({ AuthCodes.id eq latestCode[AuthCodes.id] }) { it[AuthCodes.attempts] = attempts }
                    verificationError = ApiException(HttpStatusCode.Unauthorized, "Неверный одноразовый код")
                    return@dbQuery null
                }

                // Помечаем код использованным сразу
                AuthCodes.update({ AuthCodes.id eq latestCode[AuthCodes.id] }) {
                    it[AuthCodes.usedAt] = now
                    it[AuthCodes.attempts] = attempts
                }

                val tgUserId = latestCode[AuthCodes.telegramUserId]
                val purpose = latestCode[AuthCodes.purpose]
                if (purpose == "REGISTER") {
                    if (Users.selectAll().where { Users.telegramUserId eq tgUserId }.any()) {
                        conflict("Повторная регистрация запрещена: этот Telegram ID уже привязан к аккаунту")
                    }
                    if (VirtualNumbers.selectAll().where { VirtualNumbers.number eq phone }.any()) {
                        conflict("Номер $phone уже закреплён за другим аккаунтом")
                    }
                    val username = req.username?.trim()?.lowercase()
                        ?: "bg_${tgUserId.toString().takeLast(8)}"
                    Validation.username(username)?.let { badRequest(it) }
                    if (Users.selectAll().where { Users.username eq username }.any()) {
                        conflict("Логин уже занят")
                    }
                    val passwordRaw = req.password?.takeIf { it.isNotEmpty() }
                        ?: badRequest("Задайте пароль (от 8 символов) для защиты аккаунта")
                    Validation.password(passwordRaw)?.let { badRequest(it) }

                    val binding = AuthBotNumbers.selectAll().where { AuthBotNumbers.virtualNumber eq phone }.singleOrNull()
                        ?: notFound("Привязка номера не найдена")

                    val userId = Users.insert {
                        it[Users.username] = username
                        it[Users.passwordHash] = hashPassword(passwordRaw)
                        it[Users.displayName] = req.displayName?.trim()?.take(64).orEmpty().ifBlank { username }
                        it[Users.telegramUserId] = tgUserId
                    }[Users.id]

                    VirtualNumbers.insert {
                        it[VirtualNumbers.number] = phone
                        it[VirtualNumbers.regionCode] = binding[AuthBotNumbers.regionCode]
                        it[VirtualNumbers.userId] = userId
                    }

                    val bonusAwarded = grantWelcomeBonusIfEligible(userId)
                    val token = createSessionToken(cfg, userId, req.deviceInfo ?: "Android")
                    val user = fullUserDto(Users.selectAll().where { Users.id eq userId }.single(), urls)
                    AuthResponse(
                        token = token,
                        user = user,
                        welcomeBonusAwarded = bonusAwarded,
                        welcomeMessage = if (bonusAwarded) WELCOME_BONUS_MESSAGE else null,
                    )
                } else {
                    val vNum = VirtualNumbers.selectAll().where { VirtualNumbers.number eq phone }.singleOrNull()
                        ?: notFound("Аккаунт для номера $phone не найден")
                    val userRow = Users.selectAll().where { Users.id eq vNum[VirtualNumbers.userId] }.single()
                    if (userRow[Users.isBanned]) forbidden("Аккаунт заблокирован")
                    val token = createSessionToken(cfg, userRow[Users.id], req.deviceInfo ?: "Android")
                    AuthResponse(
                        token = token,
                        user = fullUserDto(userRow, urls),
                        welcomeBonusAwarded = false,
                        welcomeMessage = null,
                    )
                }
            }
            verificationError?.let { throw it }
            val response = resp ?: throw ApiException(HttpStatusCode.InternalServerError, "Не удалось подтвердить код")
            val status = if (response.welcomeBonusAwarded) HttpStatusCode.Created else HttpStatusCode.OK
            call.respond(status, response)
        }
    }

    authenticate("auth") {
        get("/api/me") {
            val id = call.requireActiveUser()
            val user = dbQuery { Users.selectAll().where { Users.id eq id }.singleOrNull()?.let { fullUserDto(it, urls) } }
                ?: throw ApiException(HttpStatusCode.Unauthorized, "Аккаунт не найден")
            call.respond(user)
        }

        patch("/api/me") {
            val id = call.requireActiveUser()
            val req = call.receive<UpdateProfileRequest>()
            req.displayName?.let { Validation.displayName(it)?.let { e -> badRequest(e) } }
            req.bio?.let { Validation.bio(it)?.let { e -> badRequest(e) } }
            req.username?.let { Validation.username(it.trim())?.let { e -> badRequest(e) } }
            val user = dbQuery {
                val newUsername = req.username?.trim()?.lowercase()
                if (newUsername != null) {
                    val taken = Users.selectAll().where { (Users.username eq newUsername) and (Users.id neq id) }.any()
                    if (taken) conflict("Логин уже занят")
                }
                Users.update({ Users.id eq id }) {
                    req.displayName?.let { d -> it[Users.displayName] = d.trim() }
                    req.bio?.let { b -> it[Users.bio] = b.trim() }
                    newUsername?.let { u -> it[Users.username] = u }
                    it[Users.updatedAt] = Instant.now()
                }
                fullUserDto(Users.selectAll().where { Users.id eq id }.single(), urls)
            }
            call.respond(user)
        }

        post("/api/me/avatar") {
            val id = call.requireActiveUser()
            val (name, type, size) = call.receiveUpload(storage)
            if (!type.mime.startsWith("image/")) badRequest("Аватар должен быть изображением (PNG, JPG, GIF, WEBP)")
            val user = dbQuery {
                StoredFiles.insert {
                    it[StoredFiles.name] = name
                    it[StoredFiles.contentType] = type.mime
                    it[StoredFiles.sizeBytes] = size
                    it[StoredFiles.uploadedBy] = id
                }
                Users.update({ Users.id eq id }) {
                    it[Users.avatarFile] = name
                    it[Users.updatedAt] = Instant.now()
                }
                fullUserDto(Users.selectAll().where { Users.id eq id }.single(), urls)
            }
            call.respond(user)
        }

        get("/api/auth/sessions") {
            val uid = call.requireActiveUser()
            val currentJti = call.sessionJti()
            val list = dbQuery {
                UserSessions.selectAll()
                    .where { (UserSessions.userId eq uid) and (UserSessions.revokedAt.isNull()) }
                    .orderBy(UserSessions.createdAt, SortOrder.DESC)
                    .map {
                        SessionDto(
                            jti = it[UserSessions.jti],
                            deviceInfo = it[UserSessions.deviceInfo],
                            createdAt = it[UserSessions.createdAt].toString(),
                            expiresAt = it[UserSessions.expiresAt].toString(),
                            current = it[UserSessions.jti] == currentJti,
                        )
                    }
            }
            call.respond(list)
        }

        post("/api/auth/logout") {
            val uid = call.requireActiveUser()
            val jti = call.sessionJti()
            if (jti != null) {
                dbQuery {
                    UserSessions.update({ (UserSessions.jti eq jti) and (UserSessions.userId eq uid) }) {
                        it[UserSessions.revokedAt] = Instant.now()
                    }
                }
            }
            call.respond(OkBody(message = "Сессия завершена"))
        }

        post("/api/auth/logout-all") {
            val uid = call.requireActiveUser()
            dbQuery {
                UserSessions.update({ (UserSessions.userId eq uid) and (UserSessions.revokedAt.isNull()) }) {
                    it[UserSessions.revokedAt] = Instant.now()
                }
            }
            call.respond(OkBody(message = "Все сессии завершены"))
        }

        get("/api/users/search") {
            val uid = call.requireActiveUser()
            if (!userSearchLimiter.allow("user-search:" + call.request.origin.remoteHost)) {
                throw ApiException(HttpStatusCode.TooManyRequests, "Слишком много поисковых запросов, подождите минуту")
            }
            val q = call.request.queryParameters["q"].orEmpty().trim()
            if (q.length !in 2..64) badRequest("Для поиска введи от 2 до 64 символов")
            val phone = PhoneNumbers.normalize(q)
            val list = dbQuery {
                val users = Users.selectAll().orderBy(Users.id, SortOrder.DESC).limit(100).toList()
                val nums = numbersByUser(users.map { it[Users.id] })
                users.filter { row ->
                    row[Users.id] != uid && !row[Users.isBanned] && (
                        q.isEmpty() ||
                            row[Users.username].contains(q.lowercase()) ||
                            row[Users.displayName].lowercase().contains(q.lowercase()) ||
                            (phone != null && nums[row[Users.id]].orEmpty().contains(phone)) ||
                            nums[row[Users.id]].orEmpty().any { it.contains(q.replace(" ", "")) }
                        )
                }.take(30).map { row ->
                    val targetId = row[Users.id]
                    val items = GiftItems.selectAll().where { GiftItems.ownerId eq targetId }.toList()
                    PublicUserDto(
                        id = targetId,
                        username = row[Users.username],
                        displayName = row[Users.displayName],
                        bio = row[Users.bio],
                        avatarUrl = urls.file(row[Users.avatarFile]),
                        premiumUntil = row[Users.premiumUntil]?.takeIf { it.isAfter(Instant.now()) }?.toString(),
                        createdAt = row[Users.createdAt].toString(),
                        numbers = nums[targetId].orEmpty(),
                        giftsCount = items.size,
                        collectionsCount = 0,
                    )
                }
            }
            call.respond(list)
        }

        get("/api/users/{id}") {
            call.requireActiveUser()
            val targetId = call.parameters["id"]?.toLongOrNull() ?: badRequest("Некорректный id")
            val dto = dbQuery {
                val row = Users.selectAll().where { Users.id eq targetId }.singleOrNull() ?: notFound("Пользователь не найден")
                val nums = numbersOf(targetId)
                val items = GiftItems.selectAll().where { GiftItems.ownerId eq targetId }.toList()
                val modelIds = items.map { it[GiftItems.modelId] }.toSet()
                val colCount = if (modelIds.isEmpty()) 0 else {
                    GiftModels.selectAll().where { GiftModels.id inList modelIds }.map { it[GiftModels.collectionId] }.toSet().size
                }
                PublicUserDto(
                    id = targetId,
                    username = row[Users.username],
                    displayName = row[Users.displayName],
                    bio = row[Users.bio],
                    avatarUrl = urls.file(row[Users.avatarFile]),
                    premiumUntil = row[Users.premiumUntil]?.takeIf { it.isAfter(Instant.now()) }?.toString(),
                    createdAt = row[Users.createdAt].toString(),
                    numbers = nums,
                    giftsCount = items.size,
                    collectionsCount = colCount,
                )
            }
            call.respond(dto)
        }
    }
}
