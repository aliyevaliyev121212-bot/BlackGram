package app.blackgram.net

import app.blackgram.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder

class ApiException(message: String, val status: Int) : Exception(message)

object ApiClient {
    private val jsonCfg = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val http = HttpClient(OkHttp) {
        install(ContentNegotiation) { json(jsonCfg) }
        install(WebSockets)
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 10_000
        }
    }

    val baseUrl: String get() = BuildConfig.SERVER_URL

    @Volatile var token: String? = null

    private val _wsEvents = MutableSharedFlow<WsEvent>(extraBufferCapacity = 64)
    val wsEvents: SharedFlow<WsEvent> = _wsEvents.asSharedFlow()
    private var wsJob: Job? = null
    @Volatile private var wsSend: (suspend (String) -> Unit)? = null

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun HttpRequestBuilder.auth() {
        token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    private suspend fun HttpResponse.ensureOk(): HttpResponse {
        if (status.isSuccess()) return this
        val msg = runCatching { body<ErrorBody>().error }.getOrNull() ?: "Ошибка сервера (${status.value})"
        throw ApiException(msg, status.value)
    }

    private suspend inline fun <reified T> getJson(path: String): T =
        http.get("$baseUrl$path") { auth() }.ensureOk().body()

    private suspend inline fun <reified T> deleteJson(path: String): T =
        http.delete("$baseUrl$path") { auth() }.ensureOk().body()

    private suspend inline fun <reified B : Any, reified T> postJson(path: String, payload: B): T =
        http.post("$baseUrl$path") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.ensureOk().body()

    private suspend inline fun <reified T> postEmpty(path: String): T =
        http.post("$baseUrl$path") { auth() }.ensureOk().body()

    private suspend inline fun <reified B : Any, reified T> patchJson(path: String, payload: B): T =
        http.patch("$baseUrl$path") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.ensureOk().body()

    private suspend inline fun <reified B : Any, reified T> putJson(path: String, payload: B): T =
        http.put("$baseUrl$path") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.ensureOk().body()

    // ---------- WebSocket Real-time Chat ----------
    fun connectWs(scope: CoroutineScope) {
        val currentToken = token ?: return
        wsJob?.cancel()
        wsJob = scope.launch(Dispatchers.IO) {
            val wsUrl = baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
                "/ws/chat"
            while (isActive && token == currentToken) {
                runCatching {
                    http.webSocket(wsUrl, request = {
                        header(HttpHeaders.Authorization, "Bearer $currentToken")
                    }) {
                        wsSend = { payload -> send(Frame.Text(payload)) }
                        try {
                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                runCatching { jsonCfg.decodeFromString<WsEvent>(frame.readText()) }
                                    .onSuccess { _wsEvents.tryEmit(it) }
                            }
                        }
                        } finally {
                            wsSend = null
                        }
                    }
                }
                delay(3_000)
            }
        }
    }

    suspend fun sendTyping(chatId: Long) {
        val sender = wsSend ?: return
        sender(jsonCfg.encodeToString(WsClientEvent(type = "typing", chatId = chatId)))
    }

    fun disconnectWs() {
        wsJob?.cancel()
        wsJob = null
        wsSend = null
    }

    // ---------- Общее и релизы ----------
    suspend fun health(): Result<Health> = runCatching { getJson("/health") }
    suspend fun latestRelease(): Result<ReleaseMetaDto> = runCatching { getJson("/api/releases/latest") }
    suspend fun releases(): Result<List<ReleaseMetaDto>> = runCatching { getJson("/api/releases") }

    // ---------- BLACKGRAM AUTH & Профиль ----------
    suspend fun login(login: String, password: String): Result<AuthResponse> =
        runCatching { postJson("/api/auth/login", CredentialsRequest(login, password)) }

    suspend fun register(username: String, password: String, region: String?): Result<AuthResponse> =
        runCatching { postJson("/api/auth/register", RegisterRequest(username, password, region)) }

    suspend fun requestAuthCode(virtualNumber: String, purpose: String): Result<String> =
        runCatching { postJson<RequestCodeRequest, OkBody>("/api/auth/request-code", RequestCodeRequest(virtualNumber, purpose)).message.orEmpty() }

    suspend fun verifyAuthCode(req: VerifyCodeRequest): Result<AuthResponse> =
        runCatching { postJson("/api/auth/verify-code", req) }

    suspend fun me(): Result<UserDto> = runCatching { getJson("/api/me") }

    suspend fun updateProfile(displayName: String?, bio: String?, username: String?): Result<UserDto> =
        runCatching { patchJson("/api/me", UpdateProfileRequest(displayName, bio, username)) }

    suspend fun uploadAvatar(fileName: String, mime: String, bytes: ByteArray): Result<UserDto> = runCatching {
        http.submitFormWithBinaryData(
            url = "$baseUrl/api/me/avatar",
            formData = formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentType, mime)
                    append(HttpHeaders.ContentDisposition, "filename=\"${fileName.replace("\"", "")}\"")
                })
            },
        ) { auth(); timeout { requestTimeoutMillis = 60_000 } }.ensureOk().body()
    }

    suspend fun sessions(): Result<List<SessionDto>> = runCatching { getJson("/api/auth/sessions") }
    suspend fun logoutSession(): Result<String> = runCatching { postEmpty<OkBody>("/api/auth/logout").message.orEmpty() }
    suspend fun logoutAllSessions(): Result<String> = runCatching { postEmpty<OkBody>("/api/auth/logout-all").message.orEmpty() }

    suspend fun searchUsers(query: String): Result<List<PublicUserDto>> =
        runCatching { getJson("/api/users/search?q=${enc(query)}") }

    suspend fun getPublicUser(id: Long): Result<PublicUserDto> =
        runCatching { getJson("/api/users/$id") }

    // ---------- Виртуальные номера ----------
    suspend fun regions(): Result<List<RegionDto>> = runCatching { getJson("/api/regions") }

    suspend fun checkNumber(region: String, number: String): Result<CheckNumberResponse> =
        runCatching { getJson("/api/numbers/check?region=${enc(region)}&number=${enc(number)}") }

    suspend fun claimNumber(region: String, customNumber: String? = null): Result<String> =
        runCatching { postJson<ClaimNumberRequest, OkBody>("/api/numbers/claim", ClaimNumberRequest(region, customNumber)).message.orEmpty() }

    // ---------- Экономика STARS и Premium ----------
    suspend fun starsLedger(): Result<List<StarLedgerDto>> = runCatching { getJson("/api/stars/ledger") }

    suspend fun transferStars(to: String, amount: Long, note: String?, idempotencyKey: String?): Result<String> =
        runCatching { postJson<TransferStarsRequest, OkBody>("/api/stars/transfer", TransferStarsRequest(to, amount, note, idempotencyKey)).message.orEmpty() }

    suspend fun premiumPlan(): Result<PremiumPlanDto> = runCatching { getJson("/api/premium/plans") }
    suspend fun buyPremium(): Result<String> = runCatching { postEmpty<OkBody>("/api/premium/buy").message.orEmpty() }
    suspend fun premiumHistory(): Result<List<PremiumHistoryDto>> = runCatching { getJson("/api/premium/history") }

    // ---------- Уведомления ----------
    suspend fun notifications(): Result<List<NotificationDto>> = runCatching { getJson("/api/notifications") }
    suspend fun markNotificationsRead(): Result<String> = runCatching { postEmpty<OkBody>("/api/notifications/read").message.orEmpty() }

    // ---------- Каталог подарков, Коллекции, Инвентарь ----------
    suspend fun collections(): Result<List<CollectionDto>> = runCatching { getJson("/api/catalog/collections") }

    suspend fun giftModels(collectionId: Long? = null, category: String? = null, rarity: String? = null, q: String? = null): Result<List<GiftModelDto>> {
        val params = buildList {
            collectionId?.let { add("collectionId=$it") }
            category?.takeIf { it.isNotBlank() }?.let { add("category=${enc(it)}") }
            rarity?.takeIf { it.isNotBlank() }?.let { add("rarity=${enc(it)}") }
            q?.takeIf { it.isNotBlank() }?.let { add("q=${enc(it)}") }
        }
        val suffix = if (params.isEmpty()) "" else "?" + params.joinToString("&")
        return runCatching { getJson("/api/catalog/gifts$suffix") }
    }

    suspend fun inventory(): Result<List<GiftItemDto>> = runCatching { getJson("/api/inventory") }

    suspend fun buyGift(req: BuyGiftRequest): Result<GiftItemDto> =
        runCatching { postJson("/api/gifts/buy", req) }

    suspend fun transferGift(itemId: Long, recipient: String, message: String?): Result<String> =
        runCatching { postJson<TransferGiftRequest, OkBody>("/api/inventory/$itemId/transfer", TransferGiftRequest(recipient, message)).message.orEmpty() }

    suspend fun itemHistory(itemId: Long): Result<List<GiftTransferDto>> =
        runCatching { getJson("/api/inventory/$itemId/history") }

    // ---------- Marketplace ----------
    suspend fun marketListings(q: String? = null, category: String? = null, rarity: String? = null, sort: String = "newest"): Result<List<ListingDto>> {
        val params = buildList {
            q?.takeIf { it.isNotBlank() }?.let { add("q=${enc(it)}") }
            category?.takeIf { it.isNotBlank() }?.let { add("category=${enc(it)}") }
            rarity?.takeIf { it.isNotBlank() }?.let { add("rarity=${enc(it)}") }
            add("sort=${enc(sort)}")
        }
        return runCatching { getJson("/api/market/listings?" + params.joinToString("&")) }
    }

    suspend fun marketHistory(): Result<List<MarketDealDto>> = runCatching { getJson("/api/market/history") }

    suspend fun createListing(itemId: Long, price: Long): Result<String> =
        runCatching { postJson<CreateListingRequest, OkBody>("/api/market/listings", CreateListingRequest(itemId, price)).message.orEmpty() }

    suspend fun cancelListing(listingId: Long): Result<String> =
        runCatching { deleteJson<OkBody>("/api/market/listings/$listingId").message.orEmpty() }

    suspend fun buyListing(listingId: Long): Result<String> =
        runCatching { postEmpty<OkBody>("/api/market/listings/$listingId/buy").message.orEmpty() }

    suspend fun reportListing(listingId: Long, reason: String): Result<String> =
        runCatching { postJson<ReportListingRequest, OkBody>("/api/market/listings/$listingId/report", ReportListingRequest(reason)).message.orEmpty() }

    // ---------- Чаты и Медиа ----------
    suspend fun chats(): Result<List<ChatDto>> = runCatching { getJson("/api/chats") }

    suspend fun openChat(target: String): Result<ChatDto> =
        runCatching { postJson("/api/chats", CreateChatRequest(target)) }

    suspend fun createGroup(title: String, memberUsernames: List<String>): Result<ChatDto> =
        runCatching { postJson("/api/groups", CreateGroupRequest(title, memberUsernames = memberUsernames)) }

    suspend fun groupMembers(chatId: Long): Result<List<GroupMemberDto>> =
        runCatching { getJson("/api/groups/$chatId/members") }

    suspend fun addGroupMember(chatId: Long, userId: Long): Result<String> =
        runCatching { postJson<AddGroupMemberRequest, OkBody>("/api/groups/$chatId/members", AddGroupMemberRequest(userId)).message.orEmpty() }

    suspend fun chatMessages(chatId: Long, beforeId: Long? = null): Result<List<MessageDto>> {
        val cursor = beforeId?.let { "&beforeId=$it" }.orEmpty()
        return runCatching { getJson("/api/chats/$chatId/messages?limit=100$cursor") }
    }

    suspend fun sendMessage(chatId: Long, req: SendMessageRequest): Result<MessageDto> =
        runCatching { postJson("/api/chats/$chatId/messages", req) }

    suspend fun editMessage(chatId: Long, messageId: Long, body: String): Result<MessageDto> = runCatching {
        http.patch("$baseUrl/api/chats/$chatId/messages/$messageId") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(EditMessageRequest(body))
        }.ensureOk().body()
    }

    suspend fun deleteMessage(chatId: Long, messageId: Long): Result<MessageDto> = runCatching {
        http.delete("$baseUrl/api/chats/$chatId/messages/$messageId") { auth() }.ensureOk().body()
    }

    suspend fun markChatRead(chatId: Long): Result<String> =
        runCatching { postEmpty<OkBody>("/api/chats/$chatId/read").message.orEmpty() }

    suspend fun downloadChatMedia(url: String): Result<ByteArray> = runCatching {
        http.get(url) { auth() }.ensureOk().body()
    }

    suspend fun uploadChatMedia(chatId: Long, fileName: String, mime: String, bytes: ByteArray): Result<MediaUploadResponse> = runCatching {
        http.submitFormWithBinaryData(
            url = "$baseUrl/api/media/upload?chatId=$chatId",
            formData = formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentType, mime)
                    append(HttpHeaders.ContentDisposition, "filename=\"${fileName.replace("\"", "")}\"")
                })
            },
        ) { auth(); timeout { requestTimeoutMillis = 120_000 } }.ensureOk().body()
    }

    // ---------- Каталог ботов ----------
    suspend fun bots(q: String? = null, category: String? = null, favorites: Boolean = false): Result<List<BotDto>> {
        val params = buildList {
            q?.takeIf { it.isNotBlank() }?.let { add("q=${enc(it)}") }
            category?.takeIf { it.isNotBlank() }?.let { add("category=${enc(it)}") }
            if (favorites) add("favorites=true")
        }
        val suffix = if (params.isEmpty()) "" else "?" + params.joinToString("&")
        return runCatching { getJson("/api/bots$suffix") }
    }

    suspend fun favoriteBot(botId: Long, add: Boolean): Result<String> = runCatching {
        if (add) postEmpty<OkBody>("/api/bots/$botId/favorite").message.orEmpty()
        else deleteJson<OkBody>("/api/bots/$botId/favorite").message.orEmpty()
    }

    suspend fun updateBotPermissions(botId: Long, permissions: List<String>): Result<String> =
        runCatching { putJson<UpdateBotPermissionsRequest, OkBody>("/api/bots/$botId/permissions", UpdateBotPermissionsRequest(permissions)).message.orEmpty() }


    suspend fun neroWallet(): Result<NeroWalletDto> = runCatching { getJson("/api/nerogram/wallet") }
    suspend fun neroCoinLedger(): Result<List<NeroCoinEntryDto>> = runCatching { getJson("/api/nerogram/wallet/ledger") }
    suspend fun ownerGrantNeroCoins(username: String, amount: Long): Result<String> =
        runCatching { postJson<GrantNeroCoinsRequest, OkBody>("/api/owner/nerogram-coins/grant", GrantNeroCoinsRequest(username, amount)).message.orEmpty() }

    // ---------- OWNER ----------
    suspend fun ownerUsers(query: String): Result<List<UserDto>> =
        runCatching { getJson("/api/owner/users?query=${enc(query)}") }

    suspend fun ownerBanUser(username: String, banned: Boolean, reason: String?): Result<String> =
        runCatching { postJson<BanUserRequest, OkBody>("/api/owner/users/ban", BanUserRequest(username, banned, reason)).message.orEmpty() }

    suspend fun ownerSettings(): Result<PlatformSettingsDto> = runCatching { getJson("/api/owner/settings") }

    suspend fun ownerUpdateSettings(req: UpdateSettingsRequest): Result<PlatformSettingsDto> =
        runCatching { postJson("/api/owner/settings", req) }

    suspend fun ownerRegions(): Result<List<RegionDto>> = runCatching { getJson("/api/owner/regions") }

    suspend fun ownerUpdateRegion(req: UpdateRegionRequest): Result<RegionDto> =
        runCatching { postJson("/api/owner/regions/update", req) }

    suspend fun ownerAudit(): Result<List<AuditDto>> = runCatching { getJson("/api/owner/audit?limit=80") }

    suspend fun grantStars(username: String, amount: Long): Result<String> =
        runCatching { postJson<GrantStarsRequest, OkBody>("/api/owner/grant/stars", GrantStarsRequest(username, amount)).message.orEmpty() }

    suspend fun grantPremium(username: String, days: Int): Result<String> =
        runCatching { postJson<GrantPremiumRequest, OkBody>("/api/owner/grant/premium", GrantPremiumRequest(username, days)).message.orEmpty() }

    suspend fun grantGift(username: String, modelId: Long): Result<String> =
        runCatching { postJson<GrantGiftRequest, OkBody>("/api/owner/grant/gift", GrantGiftRequest(username, modelId)).message.orEmpty() }

    suspend fun createCollection(req: CreateCollectionRequest): Result<CollectionDto> =
        runCatching { postJson("/api/owner/collections", req) }

    suspend fun createGiftModel(req: CreateGiftModelRequest): Result<GiftModelDto> =
        runCatching { postJson("/api/owner/gift-models", req) }

    suspend fun ownerUpdateGiftModel(id: Long, req: UpdateGiftModelRequest): Result<GiftModelDto> =
        runCatching { patchJson("/api/owner/gift-models/$id", req) }

    suspend fun ownerMarketReports(): Result<List<MarketReportDto>> = runCatching { getJson("/api/owner/market/reports") }

    suspend fun ownerResolveReport(id: Long, req: ResolveReportRequest): Result<String> =
        runCatching { postJson<ResolveReportRequest, OkBody>("/api/owner/market/reports/$id/resolve", req).message.orEmpty() }

    suspend fun ownerRemoveListing(id: Long): Result<String> =
        runCatching { postEmpty<OkBody>("/api/owner/market/listings/$id/remove").message.orEmpty() }

    suspend fun ownerBots(): Result<List<BotDto>> = runCatching { getJson("/api/owner/bots") }

    suspend fun ownerCreateBot(req: CreateBotRequest): Result<BotDto> =
        runCatching { postJson("/api/owner/bots", req) }

    suspend fun ownerUpdateBot(id: Long, req: UpdateBotRequest): Result<BotDto> =
        runCatching { patchJson("/api/owner/bots/$id", req) }

    suspend fun ownerReleases(): Result<List<ReleaseMetaDto>> = runCatching { getJson("/api/owner/releases") }

    suspend fun uploadFile(fileName: String, mime: String, bytes: ByteArray): Result<FileUploadResponse> = runCatching {
        http.submitFormWithBinaryData(
            url = "$baseUrl/api/owner/files",
            formData = formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentType, mime)
                    append(HttpHeaders.ContentDisposition, "filename=\"${fileName.replace("\"", "")}\"")
                })
            },
        ) {
            auth()
            timeout { requestTimeoutMillis = 120_000 }
        }.ensureOk().body()
    }

    suspend fun ownerUploadApk(
        fileName: String, bytes: ByteArray, versionName: String, versionCode: Int, notes: String, certSha256: String?, allowKeyChange: Boolean,
    ): Result<ReleaseMetaDto> = runCatching {
        http.submitFormWithBinaryData(
            url = "$baseUrl/api/owner/releases",
            formData = formData {
                append("versionName", versionName)
                append("versionCode", versionCode.toString())
                append("notes", notes)
                certSha256?.let { append("certSha256", it) }
                append("allowKeyChange", allowKeyChange.toString())
                append("apk", bytes, Headers.build {
                    append(HttpHeaders.ContentType, "application/vnd.android.package-archive")
                    append(HttpHeaders.ContentDisposition, "filename=\"${fileName.replace("\"", "")}\"")
                })
            },
        ) {
            auth()
            timeout { requestTimeoutMillis = 300_000 }
        }.ensureOk().body()
    }
}

fun Throwable.userMessage(): String = when (this) {
    is ApiException -> message ?: "Ошибка сервера"
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException,
    is io.ktor.client.plugins.HttpRequestTimeoutException ->
        "Нет связи с сервером ${ApiClient.baseUrl}"
    else -> message ?: this::class.simpleName ?: "Неизвестная ошибка"
}
