package app.blackgram.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.SequenceInputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration
import java.util.UUID

class TelegramException(val code: Int, message: String, val retryAfter: Int? = null) : RuntimeException(message)

/** Минимальный клиент Telegram Bot API. Токен бота никогда не попадает в логи и тексты ошибок. */
class TelegramApi(private val token: String, private val baseUrl: String = "https://api.telegram.org") {
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private val json = Json { ignoreUnknownKeys = true }

    private fun uri(method: String) = URI.create("$baseUrl/bot$token/$method")

    fun call(method: String, params: JsonObject = JsonObject(emptyMap()), timeoutSec: Long = 40): JsonElement {
        val req = HttpRequest.newBuilder(uri(method))
            .timeout(Duration.ofSeconds(timeoutSec))
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(BodyPublishers.ofString(params.toString()))
            .build()
        return parse(send(method, req))
    }

    private fun send(method: String, req: HttpRequest): String = try {
        http.send(req, BodyHandlers.ofString()).body()
    } catch (e: IOException) {
        // не включаем e.message: в нём может оказаться URL с токеном
        throw IOException("Сбой сети при вызове Telegram «$method» (${e::class.simpleName})")
    }

    private fun parse(body: String): JsonElement {
        val obj = json.parseToJsonElement(body).jsonObject
        if (obj["ok"]?.jsonPrimitive?.boolean == true) return obj["result"] ?: JsonNull
        val code = obj["error_code"]?.jsonPrimitive?.int ?: 0
        val desc = obj["description"]?.jsonPrimitive?.content ?: "unknown"
        val retry = obj["parameters"]?.jsonObject?.get("retry_after")?.jsonPrimitive?.int
        throw TelegramException(code, desc, retry)
    }

    private fun chatElement(chat: String): JsonElement =
        chat.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(chat)

    fun sendMessage(chat: String, html: String, markup: JsonObject? = null) {
        call("sendMessage", buildJsonObject {
            put("chat_id", chatElement(chat))
            put("text", html)
            put("parse_mode", "HTML")
            put("disable_web_page_preview", true)
            if (markup != null) put("reply_markup", markup)
        })
    }

    fun answerCallback(id: String, text: String? = null) {
        call("answerCallbackQuery", buildJsonObject {
            put("callback_query_id", id)
            if (text != null) put("text", text)
        })
    }

    /** Отправка уже загруженного в Telegram файла по file_id (без повторной загрузки). */
    fun sendDocumentById(chat: String, fileId: String, captionHtml: String) {
        call("sendDocument", buildJsonObject {
            put("chat_id", chatElement(chat))
            put("document", fileId)
            put("caption", captionHtml)
            put("parse_mode", "HTML")
        })
    }

    /** Загрузка файла в Telegram (multipart). Возвращает file_id для последующих отправок. */
    fun sendDocumentFile(chat: String, file: File, fileName: String, captionHtml: String): String {
        val boundary = "----bg" + UUID.randomUUID().toString().replace("-", "")
        fun field(name: String, value: String) =
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
        val head = (field("chat_id", chat) + field("caption", captionHtml) + field("parse_mode", "HTML") +
            "--$boundary\r\nContent-Disposition: form-data; name=\"document\"; filename=\"$fileName\"\r\n" +
            "Content-Type: application/vnd.android.package-archive\r\n\r\n").toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val length = head.size + file.length() + tail.size

        val stream = BodyPublishers.ofInputStream {
            SequenceInputStream(
                java.util.Collections.enumeration(
                    listOf(ByteArrayInputStream(head), FileInputStream(file), ByteArrayInputStream(tail)),
                ),
            )
        }
        val req = HttpRequest.newBuilder(uri("sendDocument"))
            .timeout(Duration.ofMinutes(15))
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(BodyPublishers.fromPublisher(stream, length))
            .build()
        val result = parse(send("sendDocument", req)).jsonObject
        return result["document"]?.jsonObject?.get("file_id")?.jsonPrimitive?.content
            ?: throw IOException("Telegram не вернул file_id")
    }

    fun inlineKeyboard(rows: List<List<Pair<String, String>>>): JsonObject = buildJsonObject {
        putJsonArray("inline_keyboard") {
            rows.forEach { row ->
                addJsonArray {
                    row.forEach { (text, data) ->
                        addJsonObject {
                            put("text", text)
                            put("callback_data", data)
                        }
                    }
                }
            }
        }
    }
}
