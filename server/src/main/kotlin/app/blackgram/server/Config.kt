package app.blackgram.server

import java.io.File

data class AppConfig(
    val port: Int,
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    val jwtSecret: String,
    val jwtIssuer: String,
    val storageDir: File,
    val publicBaseUrl: String,
    val ownerUsername: String,
    val ownerPassword: String,
    val maxUploadBytes: Long,
    val releasesDir: File,
    val maxApkBytes: Long,
    val ciToken: String?,
    val botToken: String?,
    val botUsername: String,
    val authBotToken: String?,
    val authBotUsername: String,
    val botChannel: String?,
    val botApiUrl: String,
    val botMaxSendBytes: Long,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): AppConfig {
            fun req(key: String): String =
                env[key]?.takeIf { it.isNotBlank() } ?: error("Не задана переменная окружения $key")

            val secret = req("JWT_SECRET")
            require(secret.length >= 32) { "JWT_SECRET должен быть не короче 32 символов" }
            val ownerUsername = req("OWNER_USERNAME").lowercase()
            require(Validation.username(ownerUsername) == null) { "OWNER_USERNAME: ${Validation.username(ownerUsername)}" }
            val ownerPassword = req("OWNER_PASSWORD")
            require(ownerPassword.length >= 12) { "OWNER_PASSWORD должен быть не короче 12 символов" }
            val rawDbUrl = req("DB_URL")
            val jdbcDbUrl = when {
                rawDbUrl.startsWith("postgres://") -> "jdbc:postgresql://" + rawDbUrl.removePrefix("postgres://")
                rawDbUrl.startsWith("postgresql://") -> "jdbc:postgresql://" + rawDbUrl.removePrefix("postgresql://")
                else -> rawDbUrl
            }
            val publicBaseUrl = (env["PUBLIC_BASE_URL"] ?: env["RENDER_EXTERNAL_URL"])
                ?.takeIf { it.isNotBlank() }?.trimEnd('/')
                ?: error("Не задана переменная окружения PUBLIC_BASE_URL (или RENDER_EXTERNAL_URL)")

            return AppConfig(
                port = env["PORT"]?.toIntOrNull() ?: 8080,
                dbUrl = jdbcDbUrl,
                dbUser = req("DB_USER"),
                dbPassword = req("DB_PASSWORD"),
                jwtSecret = secret,
                jwtIssuer = env["JWT_ISSUER"] ?: "blackgram",
                storageDir = File(env["STORAGE_DIR"] ?: "./server-data/files"),
                publicBaseUrl = publicBaseUrl,
                ownerUsername = ownerUsername,
                ownerPassword = ownerPassword,
                maxUploadBytes = env["MAX_UPLOAD_BYTES"]?.toLongOrNull() ?: (25L * 1024 * 1024),
                releasesDir = File(env["RELEASES_DIR"] ?: "./server-data/releases"),
                maxApkBytes = env["MAX_APK_BYTES"]?.toLongOrNull() ?: (300L * 1024 * 1024),
                ciToken = env["CI_UPLOAD_TOKEN"]?.takeIf { it.length >= 24 },
                botToken = env["BOT_TOKEN"]?.takeIf { it.isNotBlank() },
                botUsername = env["BOT_USERNAME"] ?: "BlackgramApkBot",
                authBotToken = env["AUTH_BOT_TOKEN"]?.takeIf { it.isNotBlank() },
                authBotUsername = env["AUTH_BOT_USERNAME"] ?: "BlackgramAuthBot",
                botChannel = env["BOT_CHANNEL"]?.takeIf { it.isNotBlank() },
                botApiUrl = (env["BOT_API_URL"] ?: "https://api.telegram.org").trimEnd('/'),
                botMaxSendBytes = env["BOT_MAX_SEND_BYTES"]?.toLongOrNull() ?: (50L * 1024 * 1024),
            )
        }
    }
}
