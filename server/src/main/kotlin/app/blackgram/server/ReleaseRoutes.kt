package app.blackgram.server

import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.io.File
import java.security.MessageDigest
import io.ktor.utils.io.core.readAvailable

private class ApkUpload(val tmp: File, val fields: Map<String, String>)

private suspend fun ApplicationCall.receiveApkUpload(cfg: AppConfig): ApkUpload {
    val fields = mutableMapOf<String, String>()
    var tmp: File? = null
    try {
        receiveMultipart().forEachPart { part ->
            try {
                when (part) {
                    is PartData.FormItem -> {
                        val name = part.name
                        if (name != null && part.value.length <= 4000) fields[name] = part.value
                    }
                    is PartData.FileItem -> if (part.name == "apk" && tmp == null) {
                        val target = File.createTempFile("apk-", ".part", cfg.releasesDir)
                        tmp = target
                        var total = 0L
                        target.outputStream().use { out ->
                            part.provider().use { source ->
                                val buffer = ByteArray(64 * 1024)
                                while (!source.endOfInput) {
                                    val count = source.readAvailable(buffer, 0, buffer.size)
                                    if (count < 0) break
                                    if (count == 0) continue
                                    total += count
                                    if (total > cfg.maxApkBytes) {
                                        throw ApiException(HttpStatusCode.PayloadTooLarge, "APK больше ${cfg.maxApkBytes / 1024 / 1024} МБ")
                                    }
                                    out.write(buffer, 0, count)
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            } finally {
                part.dispose()
            }
            Unit
        }
    } catch (e: Throwable) {
        tmp?.delete()
        throw e
    }
    val file = tmp ?: badRequest("В запросе нет файла (поле multipart «apk»)")
    return ApkUpload(file, fields)
}

private suspend fun ApplicationCall.handleReleaseUpload(
    cfg: AppConfig, svc: ReleaseService, uploadedBy: Long?, ownerMode: Boolean, announce: (ReleaseInfo) -> Unit,
) {
    val up = receiveApkUpload(cfg)
    val f = up.fields
    val release = try {
        svc.ingest(
            tmp = up.tmp,
            versionName = f["versionName"].orEmpty().trim(),
            versionCode = f["versionCode"]?.trim()?.toIntOrNull() ?: badRequest("versionCode: целое число"),
            notes = f["notes"].orEmpty(),
            certSha256 = f["certSha256"]?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
            allowKeyChange = ownerMode && f["allowKeyChange"] == "true",
            uploadedBy = uploadedBy,
        )
    } catch (e: Throwable) {
        up.tmp.delete()
        throw e
    }
    announce(release)
    respond(HttpStatusCode.Created, release.toMeta())
}

fun Route.releaseRoutes(cfg: AppConfig, svc: ReleaseService, announce: (ReleaseInfo) -> Unit) {
    // Публично отдаём только метаданные (для проверки обновлений); сам APK раздаёт только Telegram-бот.
    get("/api/releases/latest") {
        val r = svc.latest() ?: notFound("Релизов пока нет")
        call.respond(r.toMeta())
    }

    get("/api/releases") {
        call.respond(svc.recent(10).map { it.toMeta() })
    }

    // Загрузка APK из GitHub Actions по секретному токену
    post("/api/ci/releases") {
        val expected = cfg.ciToken ?: throw ApiException(HttpStatusCode.NotFound, "Не найдено")
        val given = call.request.headers["X-CI-Token"].orEmpty()
        if (!MessageDigest.isEqual(given.toByteArray(), expected.toByteArray())) {
            throw ApiException(HttpStatusCode.Unauthorized, "Неверный токен")
        }
        call.handleReleaseUpload(cfg, svc, uploadedBy = null, ownerMode = false, announce = announce)
    }

    // Ручная загрузка из OWNER-панели
    authenticate("auth") {
        post("/api/owner/releases") {
            val owner = call.requireOwner()
            call.handleReleaseUpload(cfg, svc, uploadedBy = owner, ownerMode = true, announce = announce)
        }
    }
}
