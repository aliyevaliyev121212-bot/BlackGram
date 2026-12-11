package app.blackgram.server

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.slf4j.Logger
import java.security.SecureRandom
import java.time.Instant

object AuthBotNumbers : Table("auth_bot_numbers") {
    val virtualNumber = varchar("virtual_number", 20)
    val regionCode = varchar("region_code", 8)
    val telegramUserId = long("telegram_user_id")
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(virtualNumber)
}

/**
 * BLACKGRAM AUTH BOT — собственный бот авторизации BLACKGRAM.
 * Выдаёт внутренние виртуальные номера (+1, +52, +222), привязывает Telegram user ID,
 * отправляет одноразовые коды BLACKGRAM и защищает от спама и повторного использования кодов.
 * Никогда не запрашивает пароль Telegram или коды входа Telegram.
 */
class AuthBotService(
    private val cfg: AppConfig,
    private val api: TelegramApi,
    private val log: Logger,
) {
    private val cmdLimiter = RateLimiter(maxHits = 10, windowMs = 60_000)
    private val codeLimiter = RateLimiter(maxHits = 5, windowMs = 60_000)
    private val random = SecureRandom()

    fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) { pollLoop() }

    suspend fun sendDirect(telegramUserId: Long, html: String) {
        withContext(Dispatchers.IO) {
            api.sendMessage(telegramUserId.toString(), html)
        }
    }

    private suspend fun pollLoop() {
        runCatching { api.call("deleteWebhook") }
        var offset = 0L
        log.info("BLACKGRAM AUTH BOT @${cfg.authBotUsername} запущен")
        while (currentCoroutineContext().isActive) {
            try {
                val updates = api.call(
                    "getUpdates",
                    buildJsonObject {
                        put("offset", offset)
                        put("timeout", 30)
                        putJsonArray("allowed_updates") { add("message"); add("callback_query") }
                    },
                    timeoutSec = 45,
                ).jsonArray
                for (u in updates) {
                    val obj = u.jsonObject
                    offset = obj["update_id"]!!.jsonPrimitive.long + 1
                    try {
                        handle(obj)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log.warn("AUTH BOT ошибка обработки: ${e.message}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TelegramException) {
                log.warn("AUTH BOT Telegram API: ${e.code} ${e.message}")
                delay(((e.retryAfter ?: if (e.code == 409) 15 else 5) * 1000L))
            } catch (e: Exception) {
                log.warn("AUTH BOT сбой опроса: ${e.message}")
                delay(5_000)
            }
        }
    }

    private suspend fun handle(update: JsonObject) {
        update["callback_query"]?.jsonObject?.let { handleCallback(it); return }
        val msg = update["message"]?.jsonObject ?: return
        val chat = msg["chat"]!!.jsonObject
        if (chat["type"]?.jsonPrimitive?.content != "private") return
        val chatId = chat["id"]!!.jsonPrimitive.long
        val tgUserId = msg["from"]?.jsonObject?.get("id")?.jsonPrimitive?.long ?: chatId
        if (!cmdLimiter.allow("cmd:$tgUserId")) {
            send(chatId, "⏳ Слишком много запросов. Подождите минуту.")
            return
        }
        val text = msg["text"]?.jsonPrimitive?.content?.trim() ?: return
        val cmd = text.split(Regex("\\s+"), limit = 2)[0].substringBefore('@').lowercase()

        when (cmd) {
            "/start" -> sendWelcome(chatId)
            "/number" -> sendRegionPicker(chatId)
            "/code" -> issueAndSendCode(chatId, tgUserId)
            "/status" -> sendStatus(chatId, tgUserId)
            else -> send(
                chatId,
                "Команды BLACKGRAM AUTH BOT:\n/number — получить виртуальный номер\n/code — получить одноразовый код\n/status — статус привязки",
            )
        }
    }

    private suspend fun handleCallback(cb: JsonObject) {
        val id = cb["id"]!!.jsonPrimitive.content
        val chatId = cb["message"]?.jsonObject?.get("chat")?.jsonObject?.get("id")?.jsonPrimitive?.long
            ?: cb["from"]!!.jsonObject["id"]!!.jsonPrimitive.long
        val tgUserId = cb["from"]!!.jsonObject["id"]!!.jsonPrimitive.long
        withContext(Dispatchers.IO) { runCatching { api.answerCallback(id) } }

        if (!cmdLimiter.allow("cb:$tgUserId")) {
            send(chatId, "⏳ Слишком много запросов. Подождите минуту.")
            return
        }
        val data = cb["data"]?.jsonPrimitive?.content.orEmpty()
        when {
            data == "auth:regions" -> sendRegionPicker(chatId)
            data == "auth:code" -> issueAndSendCode(chatId, tgUserId)
            data == "auth:status" -> sendStatus(chatId, tgUserId)
            data.startsWith("auth:num:") -> {
                val regionCode = data.removePrefix("auth:num:")
                issueFreeNumber(chatId, tgUserId, regionCode)
            }
        }
    }

    private suspend fun send(chatId: Long, html: String, markup: JsonObject? = null) =
        withContext(Dispatchers.IO) { api.sendMessage(chatId.toString(), html, markup) }

    private suspend fun sendWelcome(chatId: Long) {
        send(
            chatId,
            "🔐 <b>BLACKGRAM AUTH BOT</b>\n\n" +
                "Здесь вы получаете внутренний виртуальный номер BLACKGRAM и одноразовые коды подтверждения.\n" +
                "⚠️ Мы никогда не запрашиваем пароль или коды входа Telegram.\n\n" +
                "При первой регистрации на сервере вам начисляется приветственный бонус <b>1000 STARS</b>.",
            api.inlineKeyboard(
                listOf(
                    listOf("📱 Получить виртуальный номер" to "auth:regions"),
                    listOf("🔑 Одноразовый код BLACKGRAM" to "auth:code"),
                    listOf("ℹ️ Статус привязки" to "auth:status"),
                ),
            ),
        )
    }

    private suspend fun sendRegionPicker(chatId: Long) {
        val freeRegions = dbQuery {
            Regions.selectAll()
                .where { (Regions.enabled eq true) and (Regions.priceStars eq 0L) }
                .orderBy(Regions.code, SortOrder.ASC)
                .map { it[Regions.code] }
        }
        if (freeRegions.isEmpty()) {
            send(chatId, "Нет доступных бесплатных регионов.")
            return
        }
        val rows = freeRegions.map { code -> listOf("Выбрать $code (бесплатно)" to "auth:num:$code") }
        send(
            chatId,
            "Выберите регион для внутреннего виртуального номера BLACKGRAM:\n(платный регион +888 доступен внутри приложения за Stars)",
            api.inlineKeyboard(rows),
        )
    }

    private suspend fun issueFreeNumber(chatId: Long, tgUserId: Long, regionCode: String) {
        val result = dbQuery {
            val region = Regions.selectAll().where { Regions.code eq regionCode }.singleOrNull()
                ?: return@dbQuery "Регион $regionCode не найден."
            if (!region[Regions.enabled] || region[Regions.priceStars] > 0L) {
                return@dbQuery "В AUTH BOT выдаются только бесплатные регионы (+1, +52, +222)."
            }
            val existing = AuthBotNumbers.selectAll().where {
                (AuthBotNumbers.telegramUserId eq tgUserId) and (AuthBotNumbers.regionCode eq regionCode)
            }.singleOrNull()
            if (existing != null) {
                return@dbQuery "У вас уже выдан номер в регионе $regionCode:\n<code>${existing[AuthBotNumbers.virtualNumber]}</code>"
            }

            var picked: String? = null
            var attempt = 0
            while (picked == null && attempt < 25) {
                attempt++
                val candidate = PhoneNumbers.generate(regionCode, region[Regions.digits], random)
                val busyInAuth = AuthBotNumbers.selectAll().where { AuthBotNumbers.virtualNumber eq candidate }.any()
                val busyInUsers = VirtualNumbers.selectAll().where { VirtualNumbers.number eq candidate }.any()
                if (!busyInAuth && !busyInUsers) picked = candidate
            }
            val num = picked ?: return@dbQuery "Не удалось подобрать номер, попробуйте позже."
            AuthBotNumbers.insert {
                it[AuthBotNumbers.virtualNumber] = num
                it[AuthBotNumbers.regionCode] = regionCode
                it[AuthBotNumbers.telegramUserId] = tgUserId
            }
            "Ваш виртуальный номер BLACKGRAM:\n<code>$num</code>\n\nВведите его в приложении BLACKGRAM и нажмите «Получить код» (или отправьте /code)."
        }
        send(chatId, result)
    }

    private suspend fun issueAndSendCode(chatId: Long, tgUserId: Long) {
        if (!codeLimiter.allow("code:$tgUserId")) {
            send(chatId, "⏳ Слишком частый запрос кодов. Подождите минуту.")
            return
        }
        val msg = dbQuery {
            val numRow = AuthBotNumbers.selectAll()
                .where { AuthBotNumbers.telegramUserId eq tgUserId }
                .orderBy(AuthBotNumbers.createdAt, SortOrder.DESC)
                .limit(1)
                .singleOrNull()
                ?: return@dbQuery "Сначала получите виртуальный номер командой /number."

            val number = numRow[AuthBotNumbers.virtualNumber]
            val userExists = Users.selectAll().where { Users.telegramUserId eq tgUserId }.any()
            val purpose = if (userExists) "LOGIN" else "REGISTER"

            val now = Instant.now()
            AuthCodes.update({ (AuthCodes.telegramUserId eq tgUserId) and (AuthCodes.usedAt.isNull()) }) {
                it[AuthCodes.usedAt] = now
            }
            val code = generateOtpCode()
            AuthCodes.insert {
                it[AuthCodes.telegramUserId] = tgUserId
                it[AuthCodes.virtualNumber] = number
                it[AuthCodes.codeHash] = sha256Hex(code)
                it[AuthCodes.purpose] = purpose
                it[AuthCodes.expiresAt] = now.plusSeconds(300)
            }
            "🔑 <b>Одноразовый код BLACKGRAM</b> (${if (purpose == "REGISTER") "Регистрация" else "Вход"})\n\n" +
                "Номер: <code>$number</code>\n" +
                "Код: <code>$code</code>\n" +
                "Срок действия: 5 минут (1 использование)."
        }
        send(chatId, msg)
    }

    private suspend fun sendStatus(chatId: Long, tgUserId: Long) {
        val text = dbQuery {
            val nums = AuthBotNumbers.selectAll().where { AuthBotNumbers.telegramUserId eq tgUserId }
                .map { it[AuthBotNumbers.virtualNumber] }
            val user = Users.selectAll().where { Users.telegramUserId eq tgUserId }.singleOrNull()
            val sb = StringBuilder("ℹ️ <b>Статус BLACKGRAM AUTH</b>\n")
            sb.append("Telegram ID: <code>$tgUserId</code>\n")
            if (nums.isEmpty()) {
                sb.append("Виртуальные номера: нет (/number)\n")
            } else {
                sb.append("Виртуальные номера: ${nums.joinToString(", ") { "<code>$it</code>" }}\n")
            }
            if (user != null) {
                sb.append("Аккаунт: <b>${Fmt.escapeHtml(user[Users.username])}</b>\n")
                sb.append("Баланс: <b>${user[Users.stars]} STARS</b>\n")
                sb.append("Приветственный бонус: ${if (user[Users.welcomeBonusClaimed]) "получен ✔" else "ожидает"}")
            } else {
                sb.append("Аккаунт: ещё не создан (при первой регистрации начисляется 1000 STARS)")
            }
            sb.toString()
        }
        send(chatId, text)
    }
}
