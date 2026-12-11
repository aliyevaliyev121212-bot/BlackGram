package app.blackgram.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import java.util.zip.ZipFile

object AppReleases : Table("app_releases") {
    val id = long("id").autoIncrement()
    val versionName = varchar("version_name", 32)
    val versionCode = integer("version_code")
    val fileName = varchar("file_name", 96)
    val sizeBytes = long("size_bytes")
    val sha256 = varchar("sha256", 64)
    val certSha256 = varchar("cert_sha256", 64).nullable()
    val notes = text("notes").default("")
    val tgFileId = text("tg_file_id").nullable()
    val announcedAt = timestamp("announced_at").nullable()
    val uploadedBy = long("uploaded_by").nullable()
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(id)
}

object BotSubscribers : Table("bot_subscribers") {
    val chatId = long("chat_id")
    val subscribed = bool("subscribed").default(true)
    val createdAt = timestamp("created_at").clientDefault { Instant.now() }
    override val primaryKey = PrimaryKey(chatId)
}

data class ReleaseInfo(
    val id: Long, val versionName: String, val versionCode: Int, val fileName: String, val sizeBytes: Long,
    val sha256: String, val certSha256: String?, val notes: String, val tgFileId: String?, val createdAt: Instant,
)

fun ResultRow.toRelease() = ReleaseInfo(
    id = this[AppReleases.id], versionName = this[AppReleases.versionName], versionCode = this[AppReleases.versionCode],
    fileName = this[AppReleases.fileName], sizeBytes = this[AppReleases.sizeBytes], sha256 = this[AppReleases.sha256],
    certSha256 = this[AppReleases.certSha256], notes = this[AppReleases.notes], tgFileId = this[AppReleases.tgFileId],
    createdAt = this[AppReleases.createdAt],
)

@Serializable
data class ReleaseMetaDto(
    val versionName: String, val versionCode: Int, val sizeBytes: Long, val sha256: String,
    val certSha256: String?, val notes: String, val createdAt: String,
)

fun ReleaseInfo.toMeta() = ReleaseMetaDto(versionName, versionCode, sizeBytes, sha256, certSha256, notes, createdAt.toString())

object Fmt {
    fun size(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / 1048576.0)
        bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
        else -> "$bytes Б"
    }

    fun escapeHtml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

fun sha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(128 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

/** APK — это ZIP с AndroidManifest.xml и classes.dex. Проверяем структуру, а не расширение. */
fun looksLikeApk(file: File): Boolean = try {
    ZipFile(file).use { z -> z.getEntry("AndroidManifest.xml") != null && z.getEntry("classes.dex") != null }
} catch (e: Exception) {
    false
}

class ReleaseService(private val cfg: AppConfig) {
    private val versionName = Regex("^[0-9A-Za-z._+-]{1,32}$")
    private val hex64 = Regex("^[0-9a-f]{64}$")

    init { cfg.releasesDir.mkdirs() }

    fun fileOf(r: ReleaseInfo) = File(cfg.releasesDir, r.fileName)

    suspend fun latest(): ReleaseInfo? = dbQuery {
        AppReleases.selectAll().orderBy(AppReleases.versionCode, SortOrder.DESC).limit(1).firstOrNull()?.toRelease()
    }

    suspend fun recent(n: Int): List<ReleaseInfo> = dbQuery {
        AppReleases.selectAll().orderBy(AppReleases.versionCode, SortOrder.DESC).limit(n).map { it.toRelease() }
    }

    suspend fun byId(id: Long): ReleaseInfo? = dbQuery {
        AppReleases.selectAll().where { AppReleases.id eq id }.singleOrNull()?.toRelease()
    }

    suspend fun bySha256(hash: String): ReleaseInfo? = dbQuery {
        AppReleases.selectAll().where { AppReleases.sha256 eq hash }.singleOrNull()?.toRelease()
    }

    suspend fun setFileId(id: Long, fileId: String) = dbQuery {
        AppReleases.update({ AppReleases.id eq id }) { it[AppReleases.tgFileId] = fileId }
        Unit
    }

    suspend fun markAnnounced(id: Long) = dbQuery {
        AppReleases.update({ AppReleases.id eq id }) { it[AppReleases.announcedAt] = Instant.now() }
        Unit
    }

    /** Файл на диске должен совпадать с размером и SHA-256, записанными при загрузке. */
    suspend fun verify(r: ReleaseInfo): Boolean = withContext(Dispatchers.IO) {
        val f = fileOf(r)
        f.isFile && f.length() == r.sizeBytes && sha256(f) == r.sha256
    }

    /** Проверяет загруженный APK, сверяет подпись и версию, переносит файл в хранилище релизов и записывает в БД. */
    suspend fun ingest(
        tmp: File, versionName: String, versionCode: Int, notes: String,
        certSha256: String?, allowKeyChange: Boolean, uploadedBy: Long?,
    ): ReleaseInfo {
        if (!this.versionName.matches(versionName)) badRequest("versionName: 1–32 символа (буквы, цифры, . _ + -)")
        if (versionCode <= 0) badRequest("versionCode должен быть больше 0")
        if (notes.length > 2000) badRequest("Описание релиза слишком длинное (макс. 2000 символов)")
        if (certSha256 != null && !hex64.matches(certSha256)) badRequest("certSha256: 64 символа hex")

        val (size, hash, isApk) = withContext(Dispatchers.IO) { Triple(tmp.length(), sha256(tmp), looksLikeApk(tmp)) }
        if (!isApk) badRequest("Это не APK: внутри нет AndroidManifest.xml и classes.dex")

        dbQuery {
            val prev = AppReleases.selectAll().orderBy(AppReleases.versionCode, SortOrder.DESC).limit(1).firstOrNull()
            if (prev != null && versionCode <= prev[AppReleases.versionCode]) {
                conflict("versionCode должен быть больше последнего релиза (${prev[AppReleases.versionCode]})")
            }
            val prevCert = prev?.get(AppReleases.certSha256)
            if (!allowKeyChange && prevCert != null && certSha256 != null && prevCert != certSha256) {
                conflict("Подпись APK отличается от предыдущего релиза: Android не сможет обновить приложение")
            }
        }

        val target = File(cfg.releasesDir, "blackgram-$versionName-$versionCode.apk")
        try {
            withContext(Dispatchers.IO) { Files.move(tmp.toPath(), target.toPath()) }
        } catch (e: FileAlreadyExistsException) {
            conflict("Файл этого релиза уже существует")
        }
        try {
            val id = dbQuery {
                val newId = AppReleases.insert {
                    it[AppReleases.versionName] = versionName
                    it[AppReleases.versionCode] = versionCode
                    it[AppReleases.fileName] = target.name
                    it[AppReleases.sizeBytes] = size
                    it[AppReleases.sha256] = hash
                    it[AppReleases.certSha256] = certSha256
                    it[AppReleases.notes] = notes.trim()
                    it[AppReleases.uploadedBy] = uploadedBy
                }[AppReleases.id]
                audit(uploadedBy, "release_upload", "id=$newId version=$versionName code=$versionCode sha256=$hash size=$size")
                newId
            }
            return byId(id) ?: error("Релиз не найден после записи")
        } catch (e: Throwable) {
            Files.deleteIfExists(target.toPath())
            throw e
        }
    }
}
