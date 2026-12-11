package app.blackgram.server

import io.ktor.http.ContentDisposition
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.utils.io.core.Input
import io.ktor.utils.io.core.readAvailable
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.selectAll
import java.io.File
import java.util.UUID

/** Определяет реальный тип файла по первым байтам (имени и типу от клиента не верим). */
data class SniffedType(val ext: String, val mime: String, val kind: String = "DOCUMENT")

fun sniffType(head: ByteArray, allowDocuments: Boolean = false): SniffedType? {
    fun starts(vararg b: Int) = head.size >= b.size && b.indices.all { (head[it].toInt() and 0xFF) == b[it] }
    return when {
        starts(0x89, 0x50, 0x4E, 0x47) -> SniffedType("png", "image/png", "PHOTO")
        starts(0xFF, 0xD8, 0xFF) -> SniffedType("jpg", "image/jpeg", "PHOTO")
        starts(0x47, 0x49, 0x46, 0x38) -> SniffedType("gif", "image/gif", "PHOTO")
        starts(0x52, 0x49, 0x46, 0x46) && head.size >= 12 &&
            String(head, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> SniffedType("webp", "image/webp", "PHOTO")
        starts(0x1A, 0x45, 0xDF, 0xA3) -> SniffedType("webm", "video/webm", "VIDEO")
        head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> SniffedType("mp4", "video/mp4", "VIDEO")
        head.isNotEmpty() && head.toString(Charsets.UTF_8).trimStart().startsWith("{") ->
            SniffedType("json", "application/json", "DOCUMENT")
        allowDocuments && starts(0x25, 0x50, 0x44, 0x46) -> SniffedType("pdf", "application/pdf", "DOCUMENT")
        allowDocuments && starts(0x50, 0x4B, 0x03, 0x04) -> SniffedType("zip", "application/zip", "DOCUMENT")
        allowDocuments && isPlainText(head) -> SniffedType("txt", "text/plain", "DOCUMENT")
        else -> null
    }
}

private fun isPlainText(head: ByteArray): Boolean {
    if (head.isEmpty()) return false
    val text = head.toString(Charsets.UTF_8)
    val trimmed = text.trimStart()
    if (trimmed.startsWith("<")) return false // запрещаем HTML/SVG/XML во избежание XSS
    return head.none { b ->
        val u = b.toInt() and 0xFF
        u == 0 || (u < 0x09) || (u in 0x0E..0x1F)
    }
}

class FileStorage(private val dir: File, private val maxBytes: Long) {
    init { dir.mkdirs() }

    fun resolve(name: String): File? =
        if (Validation.fileName(name)) File(dir, name).takeIf { it.isFile } else null

    /** Сохраняет поток во временный файл с контролем размера, затем переименовывает по реальному типу. */
    fun save(input: Input, allowDocuments: Boolean = false): Triple<String, SniffedType, Long> {
        val tmp = File.createTempFile("upload-", ".part", dir)
        try {
            var total = 0L
            tmp.outputStream().use { out ->
                input.use { source ->
                    val buffer = ByteArray(64 * 1024)
                    while (!source.endOfInput) {
                        val count = source.readAvailable(buffer, 0, buffer.size)
                        if (count < 0) break
                        if (count == 0) continue
                        total += count
                        if (total > maxBytes) throw ApiException(HttpStatusCode.PayloadTooLarge, "Файл больше ${maxBytes / 1024 / 1024} МБ")
                        out.write(buffer, 0, count)
                    }
                }
            }
            if (total == 0L) badRequest("Пустой файл")
            val head = tmp.inputStream().use { it.readNBytes(512) }
            val type = sniffType(head, allowDocuments)
                ?: badRequest("Неподдерживаемый формат файла")
            val name = UUID.randomUUID().toString().replace("-", "") + "." + type.ext
            if (!tmp.renameTo(File(dir, name))) error("Не удалось сохранить файл")
            return Triple(name, type, total)
        } finally {
            tmp.delete()
        }
    }
}

fun Route.fileRoutes(storage: FileStorage, urls: Urls) {
    // Публичная раздача каталога, обложек и аватаров (случайные имена, приватные медиа-вложения — через /api/media/{name})
    get("/files/{name}") {
        val name = call.parameters["name"].orEmpty()
        val file = storage.resolve(name) ?: throw ApiException(HttpStatusCode.NotFound, "Файл не найден")
        val isPrivateMedia = dbQuery { MediaAccess.selectAll().where { MediaAccess.fileName eq name }.any() }
        if (isPrivateMedia) forbidden("Доступ к личному вложению только через /api/media/{name}")
        call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
        call.response.header("X-Content-Type-Options", "nosniff")
        call.respondFile(file)
    }

    authenticate("auth") {
        post("/api/media/upload") {
            val uid = call.requireActiveUser()
            val chatId = call.request.queryParameters["chatId"]?.toLongOrNull()
            if (chatId != null) {
                dbQuery {
                    val c = Chats.selectAll().where { Chats.id eq chatId }.singleOrNull()
                        ?: notFound("Чат не найден")
                    if (c[Chats.userA] != uid && c[Chats.userB] != uid) forbidden("Нет доступа к чату")
                }
            }
            val (name, type, size) = call.receiveUpload(storage, allowDocuments = true)
            dbQuery {
                StoredFiles.insert {
                    it[StoredFiles.name] = name
                    it[StoredFiles.contentType] = type.mime
                    it[StoredFiles.sizeBytes] = size
                    it[StoredFiles.uploadedBy] = uid
                }
                MediaAccess.insert {
                    it[MediaAccess.fileName] = name
                    it[MediaAccess.ownerId] = uid
                    it[MediaAccess.chatId] = chatId
                }
            }
            call.respond(
                HttpStatusCode.Created,
                MediaUploadResponse(name, urls.media(name)!!, type.mime, size, type.kind),
            )
        }

        get("/api/media/{name}") {
            val uid = call.requireActiveUser()
            val name = call.parameters["name"].orEmpty()
            val file = storage.resolve(name) ?: notFound("Файл не найден")
            dbQuery {
                val access = MediaAccess.selectAll().where { MediaAccess.fileName eq name }.singleOrNull()
                    ?: notFound("Метаданные файла не найдены")
                if (access[MediaAccess.ownerId] != uid) {
                    val chatId = access[MediaAccess.chatId] ?: forbidden("Нет доступа к файлу")
                    val chat = Chats.selectAll().where { Chats.id eq chatId }.singleOrNull() ?: forbidden("Нет доступа к файлу")
                    if (chat[Chats.userA] != uid && chat[Chats.userB] != uid) forbidden("Нет доступа к файлу")
                }
            }
            call.response.header(HttpHeaders.CacheControl, "private, max-age=86400")
            call.response.header("X-Content-Type-Options", "nosniff")
            if (call.request.queryParameters["download"] == "1") {
                call.response.header(
                    HttpHeaders.ContentDisposition,
                    ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name).toString(),
                )
            }
            call.respondFile(file)
        }
    }
}

suspend fun ApplicationCall.receiveUpload(
    storage: FileStorage,
    allowDocuments: Boolean = false,
): Triple<String, SniffedType, Long> {
    var result: Triple<String, SniffedType, Long>? = null
    receiveMultipart().forEachPart { part ->
        try {
            if (part is PartData.FileItem && result == null) {
                result = storage.save(part.provider(), allowDocuments)
            }
        } finally {
            part.dispose()
        }
        Unit
    }
    return result ?: badRequest("В запросе нет файла (поле multipart с файлом)")
}
