package app.blackgram.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.partialcontent.PartialContent
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant

const val APP_VERSION = "1.0.0"

fun main() {
    val cfg = AppConfig.fromEnv()
    Db.init(cfg)
    Db.ensureOwner(cfg)
    embeddedServer(Netty, port = cfg.port, host = "0.0.0.0") { module(cfg) }.start(wait = true)
}

fun Application.module(cfg: AppConfig) {
    val urls = Urls(cfg.publicBaseUrl)
    val storage = FileStorage(cfg.storageDir, cfg.maxUploadBytes)
    val releases = ReleaseService(cfg)
    val chatHub = ChatHub()

    val botScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Один Telegram-бот и один getUpdates poller обслуживают APK и авторизацию.
    val telegramApi = cfg.botToken?.let { TelegramApi(it, cfg.botApiUrl) }
    val authBot = telegramApi?.let { AuthBotService(cfg, it, log) }
    val apkBot = telegramApi?.let { BotService(cfg, it, releases, log, authBot) }
    if (apkBot != null) apkBot.start(botScope)
    else log.warn("BOT_TOKEN не задан: Telegram-функции BlackGram отключены")

    // Кнопка Mini App устанавливается в меню единственного @BlackgramApkBot.
    cfg.botToken?.let { token ->
        runCatching {
            val payload = Json.parseToJsonElement(
                """{"menu_button":{"type":"web_app","text":"Открыть BlackGram","web_app":{"url":"${cfg.publicBaseUrl}/miniapp"}}}""",
            ) as kotlinx.serialization.json.JsonObject
            TelegramApi(token, cfg.botApiUrl).call("setChatMenuButton", payload)
        }.onFailure { log.warn("Не удалось установить кнопку Mini App в меню BlackGram bot: ${it::class.simpleName}") }
    }

    environment.monitor.subscribe(ApplicationStopped) { botScope.cancel() }

    install(CallLogging)
    install(PartialContent)
    install(WebSockets) {
        pingPeriod = Duration.ofSeconds(20)
        timeout = Duration.ofSeconds(30)
        maxFrameSize = 64L * 1024
        masking = false
    }
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true; encodeDefaults = true })
    }
    install(StatusPages) {
        exception<ApiException> { call, e -> call.respond(e.status, ErrorBody(e.message)) }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorBody("Некорректный запрос"))
        }
        exception<SerializationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorBody("Некорректный JSON"))
        }
        exception<Throwable> { call, e ->
            call.application.log.error("Необработанная ошибка", e)
            call.respond(HttpStatusCode.InternalServerError, ErrorBody("Внутренняя ошибка сервера"))
        }
    }
    install(Authentication) {
        jwt("auth") {
            verifier(JWT.require(Algorithm.HMAC256(cfg.jwtSecret)).withIssuer(cfg.jwtIssuer).build())
            validate { cred ->
                val uid = cred.payload.getClaim("uid").asLong()
                val jti = cred.payload.getClaim("jti").asString()
                if (uid != null && !jti.isNullOrBlank()) JWTPrincipal(cred.payload) else null
            }
            challenge { _, _ -> call.respond(HttpStatusCode.Unauthorized, ErrorBody("Нужна авторизация")) }
        }
    }
    routing {
        get("/") { call.respondRedirect("/miniapp") }
        get("/miniapp") {
            val html = Application::class.java.classLoader.getResource("miniapp/index.html")?.readText()
            if (html == null) call.respond(HttpStatusCode.NotFound, ErrorBody("Mini App не найдено"))
            else call.respondText(html, ContentType.Text.Html)
        }
        get("/admin") {
            val html = Application::class.java.classLoader.getResource("admin/index.html")?.readText()
            if (html == null) call.respond(HttpStatusCode.NotFound, ErrorBody("Админ-панель не найдена"))
            else call.respondText(html, ContentType.Text.Html)
        }
        get("/health") { call.respond(HealthDto("ok", APP_VERSION, Instant.now().toString())) }
        fileRoutes(storage, urls)
        authRoutes(
            cfg = cfg,
            storage = storage,
            urls = urls,
            sendAuthCodeToTelegram = authBot?.let { bot -> { tgId, html -> bot.sendDirect(tgId, html) } },
        )
        numberRoutes()
        economyRoutes()
        contestRoutes()
        neroCoinRoutes()
        catalogRoutes(urls)
        marketRoutes(urls)
        chatRoutes(cfg, chatHub, urls)
        botCatalogRoutes(urls)
        ownerRoutes(storage, urls)
        ownerToolsRoutes(releases)
        releaseRoutes(cfg, releases) { release -> if (apkBot != null) botScope.launch { apkBot.announce(release) } }
    }
}
