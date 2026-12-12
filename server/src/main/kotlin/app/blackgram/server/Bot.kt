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
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.slf4j.Logger

/** Текст подписи к APK. Лимит Telegram на подпись — 1024 символа. */
fun releaseCaption(r: ReleaseInfo): String {
    val sb = StringBuilder()
    sb.append("<b>Blackgram ${Fmt.escapeHtml(r.versionName)}</b> (сборка ${r.versionCode})\n")
    sb.append("Размер: ${Fmt.size(r.sizeBytes)}\n")
    sb.append("SHA-256: <code>${r.sha256}</code>\n")
    r.certSha256?.let { sb.append("Подпись: <code>$it</code>\n") }
    if (r.notes.isNotBlank()) sb.append("\n").append(Fmt.escapeHtml(r.notes.take(400)))
    return sb.toString().take(1024)
}

/** Разбор данных inline-кнопок: "dl:latest", "dl:<id>", "list". */
sealed interface BotAction {
    data object Latest : BotAction
    data object Versions : BotAction
    data class Download(val id: Long) : BotAction
}

fun parseCallback(data: String): BotAction? = when {
    data == "dl:latest" -> BotAction.Latest
    data == "list" -> BotAction.Versions
    data.startsWith("dl:") -> data.removePrefix("dl:").toLongOrNull()?.let { BotAction.Download(it) }
    else -> null
}

class BotService(
    private val cfg: AppConfig,
    private val api: TelegramApi,
    private val releases: ReleaseService,
    private val log: Logger,
    private val authBot: AuthBotService? = null,
) {
    private val downloadLimiter = RateLimiter(maxHits = 5, windowMs = 60_000)
    private val hex64 = Regex("^[0-9a-fA-F]{64}$")

    fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) { pollLoop() }

    private suspend fun pollLoop() {
        runCatching { api.call("deleteWebhook") } // getUpdates не работает, пока установлен webhook
        var offset = 0L
        log.info("Telegram-бот @${cfg.botUsername} запущен")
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
                        log.warn("Ошибка обработки обновления: ${e.message}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TelegramException) {
                log.warn("Telegram API: ${e.code} ${e.message}")
                delay(((e.retryAfter ?: if (e.code == 409) 15 else 5) * 1000L))
            } catch (e: Exception) {
                log.warn("Сбой опроса Telegram: ${e.message}")
                delay(5_000)
            }
        }
    }

    private suspend fun handle(update: JsonObject) {
        update["callback_query"]?.jsonObject?.let { callback ->
            val data = callback["data"]?.jsonPrimitive?.content.orEmpty()
            if (data.startsWith("auth:")) {
                authBot?.handleUpdate(update)
            } else {
                handleCallback(callback)
            }
            return
        }
        val msg = update["message"]?.jsonObject ?: return
        val chat = msg["chat"]!!.jsonObject
        if (chat["type"]?.jsonPrimitive?.content != "private") return // работаем только в личных чатах
        val chatId = chat["id"]!!.jsonPrimitive.long
        val text = msg["text"]?.jsonPrimitive?.content?.trim() ?: return
        val parts = text.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].substringBefore('@').lowercase()
        val arg = parts.getOrNull(1)?.trim().orEmpty()

        if (authBot != null && cmd in setOf("/start", "/number", "/code", "/status")) {
            authBot.handleUpdate(update)
            return
        }

        when (cmd) {
            "/start" -> {
                setSubscribed(chatId, true)
                send(
                    chatId,
                    "<b>Blackgram</b> — официальная раздача приложения.\n\n" +
                        "Команды:\n/latest — последняя версия\n/versions — все версии\n" +
                        "/verify — проверка контрольной суммы\n/stop — отключить уведомления\n/subscribe — включить снова\n\n" +
                        "Вы подписаны на уведомления о новых версиях.",
                    api.inlineKeyboard(listOf(listOf("⬇️ Скачать последнюю" to "dl:latest"), listOf("📜 Все версии" to "list"))),
                )
            }
            "/latest" -> sendRelease(chatId, releases.latest())
            "/versions" -> sendVersions(chatId)
            "/subscribe" -> { setSubscribed(chatId, true); send(chatId, "Уведомления о новых версиях включены.") }
            "/stop" -> { setSubscribed(chatId, false); send(chatId, "Уведомления отключены. Включить: /subscribe") }
            "/verify" -> verify(chatId, arg)
            else -> send(chatId, "Не понял команду. Доступно: /latest, /versions, /verify, /stop")
        }
    }

    private suspend fun handleCallback(cb: JsonObject) {
        val id = cb["id"]!!.jsonPrimitive.content
        val chatId = cb["message"]?.jsonObject?.get("chat")?.jsonObject?.get("id")?.jsonPrimitive?.long
            ?: cb["from"]!!.jsonObject["id"]!!.jsonPrimitive.long
        withContext(Dispatchers.IO) { runCatching { api.answerCallback(id) } }
        when (val action = parseCallback(cb["data"]?.jsonPrimitive?.content.orEmpty())) {
            BotAction.Latest -> sendRelease(chatId, releases.latest())
            BotAction.Versions -> sendVersions(chatId)
            is BotAction.Download -> sendRelease(chatId, releases.byId(action.id))
            null -> Unit
        }
    }

    private suspend fun send(chatId: Long, html: String, markup: JsonObject? = null) =
        withContext(Dispatchers.IO) { api.sendMessage(chatId.toString(), html, markup) }

    private suspend fun sendVersions(chatId: Long) {
        val list = releases.recent(10)
        if (list.isEmpty()) { send(chatId, "Релизов пока нет."); return }
        val rows = list.map { listOf("v${it.versionName} · ${Fmt.size(it.sizeBytes)}" to "dl:${it.id}") }
        send(chatId, "Выберите версию (последние ${list.size}):", api.inlineKeyboard(rows))
    }

    private suspend fun verify(chatId: Long, arg: String) {
        if (arg.isEmpty()) {
            val r = releases.latest()
            val hash = r?.sha256 ?: "—"
            send(
                chatId,
                "Проверка файла: вычислите SHA-256 скачанного APK (на телефоне — Termux: <code>sha256sum файл.apk</code>) " +
                    "и отправьте мне: <code>/verify хеш</code>.\n\nХеш последней версии:\n<code>$hash</code>",
            )
            return
        }
        if (!hex64.matches(arg)) { send(chatId, "Нужен SHA-256: 64 символа 0–9 и a–f."); return }
        val r = releases.bySha256(arg.lowercase())
        if (r != null) {
            send(chatId, "✅ Совпадает с официальной сборкой <b>${Fmt.escapeHtml(r.versionName)}</b> (сборка ${r.versionCode}).")
        } else {
            send(chatId, "❌ Такого хеша нет среди официальных сборок. Не устанавливайте этот файл.")
        }
    }

    /** Отправляет APK. Перед первой загрузкой в Telegram файл на сервере проверяется по SHA-256. */
    private suspend fun sendRelease(chatId: Long, r: ReleaseInfo?) {
        if (r == null) { send(chatId, "Релизов пока нет."); return }
        if (!downloadLimiter.allow("dl:$chatId")) { send(chatId, "Слишком часто. Подождите минуту."); return }
        if (r.sizeBytes > cfg.botMaxSendBytes) {
            log.error("APK ${r.fileName} (${r.sizeBytes} Б) больше лимита отправки ботом (${cfg.botMaxSendBytes} Б)")
            send(chatId, "Файл (${Fmt.size(r.sizeBytes)}) слишком большой для отправки ботом. Администратор уже уведомлён.")
            return
        }
        val caption = releaseCaption(r)
        withContext(Dispatchers.IO) {
            val cached = r.tgFileId
            if (cached != null) {
                try {
                    api.sendDocumentById(chatId.toString(), cached, caption)
                    return@withContext
                } catch (e: TelegramException) {
                    log.warn("file_id релиз ${r.id} не принят Telegram (${e.message}), загружаю заново")
                }
            }
            if (!releases.verify(r)) {
                log.error("ЦЕЛОСТНОСТЬ НАРУШЕНА: ${r.fileName} не совпадает с SHA-256 из базы")
                api.sendMessage(chatId.toString(), "⚠️ Этот файл не прошёл проверку целостности на сервере, отправка остановлена.")
                return@withContext
            }
            val fileId = api.sendDocumentFile(chatId.toString(), releases.fileOf(r), r.fileName, caption)
            releases.setFileId(r.id, fileId)
        }
    }

    private suspend fun setSubscribed(chatId: Long, value: Boolean) = dbQuery {
        val exists = BotSubscribers.selectAll().where { BotSubscribers.chatId eq chatId }.any()
        if (exists) {
            BotSubscribers.update({ BotSubscribers.chatId eq chatId }) { it[BotSubscribers.subscribed] = value }
        } else {
            BotSubscribers.insert {
                it[BotSubscribers.chatId] = chatId
                it[BotSubscribers.subscribed] = value
            }
        }
        Unit
    }

    /** Публикация нового релиза: пост с файлом в канал + уведомление подписчикам бота. */
    suspend fun announce(r: ReleaseInfo) {
        try {
            val channel = cfg.botChannel
            if (channel == null) {
                log.warn("BOT_CHANNEL не задан: APK хранится только на диске экземпляра Render и может стать недоступным после перезапуска. Настройте приватный канал и добавьте бота администратором.")
            }
            if (channel != null) {
                withContext(Dispatchers.IO) {
                    if (!releases.verify(r)) error("Файл релиза не прошёл проверку целостности")
                    if (r.sizeBytes > cfg.botMaxSendBytes) error("Файл больше лимита отправки ботом")
                    val fileId = api.sendDocumentFile(channel, releases.fileOf(r), r.fileName, releaseCaption(r) + "\n\n#релиз")
                    if (r.tgFileId == null) releases.setFileId(r.id, fileId)
                }
                log.info("Релиз ${r.versionName} опубликован в канале")
            }
            val ids = dbQuery {
                BotSubscribers.selectAll().where { BotSubscribers.subscribed eq true }.map { it[BotSubscribers.chatId] }
            }
            val markup = api.inlineKeyboard(listOf(listOf("⬇️ Скачать" to "dl:${r.id}")))
            val text = "🆕 Вышла версия <b>${Fmt.escapeHtml(r.versionName)}</b> (${Fmt.size(r.sizeBytes)})" +
                if (r.notes.isNotBlank()) "\n\n" + Fmt.escapeHtml(r.notes.take(400)) else ""
            var sent = 0
            for (chatId in ids) {
                if (notifyOne(chatId, text, markup)) sent++
                delay(50) // не превышаем лимит Telegram (~30 сообщений в секунду)
            }
            releases.markAnnounced(r.id)
            log.info("Уведомления о релизе ${r.versionName}: доставлено $sent из ${ids.size}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Не удалось опубликовать релиз ${r.versionName}: ${e.message}")
        }
    }

    private suspend fun notifyOne(chatId: Long, text: String, markup: JsonObject): Boolean {
        repeat(2) {
            try {
                withContext(Dispatchers.IO) { api.sendMessage(chatId.toString(), text, markup) }
                return true
            } catch (e: TelegramException) {
                when {
                    e.code == 403 -> { setSubscribed(chatId, false); return false } // пользователь заблокировал бота
                    e.code == 429 -> delay((e.retryAfter ?: 5) * 1000L)
                    else -> return false
                }
            } catch (e: java.io.IOException) {
                return false
            }
        }
        return false
    }
}
