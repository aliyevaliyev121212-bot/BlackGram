package app.blackgram.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.AuditDto
import app.blackgram.net.BotDto
import app.blackgram.net.CollectionDto
import app.blackgram.net.CreateBotRequest
import app.blackgram.net.CreateCollectionRequest
import app.blackgram.net.CreateGiftModelRequest
import app.blackgram.net.GiftModelDto
import app.blackgram.net.MarketReportDto
import app.blackgram.net.RegionDto
import app.blackgram.net.ReleaseMetaDto
import app.blackgram.net.ResolveReportRequest
import app.blackgram.net.UpdateBotRequest
import app.blackgram.net.UpdateGiftModelRequest
import app.blackgram.net.UpdateRegionRequest
import app.blackgram.net.UpdateSettingsRequest
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.ui.theme.CrimsonErr
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private val OWNER_SECTIONS = listOf("Экономика", "Каталог", "Регионы", "Пользователи", "Маркет", "Боты", "APK", "Журнал")

/** Экран 20: OWNER-панель (полное управление платформой; права проверяются сервером). */
@Composable
fun OwnerScreen() {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        SectionCard {
            Text("Центр управления NEROGRAM", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Настройки платформы, пользователи, каталог и безопасность",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Раздел: ${OWNER_SECTIONS[section]}",
                style = MaterialTheme.typography.labelLarge,
                color = GoldPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
        ScrollableTabRow(selectedTabIndex = section, edgePadding = 8.dp) {
            OWNER_SECTIONS.forEachIndexed { i, title ->
                Tab(selected = section == i, onClick = { section = i }, text = { Text(title) })
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (section) {
                0 -> EconomyAndGrantsSection()
                1 -> CatalogSection()
                2 -> RegionsSection()
                3 -> UsersSection()
                4 -> MarketModerationSection()
                5 -> BotsAdminSection()
                6 -> ApkAdminSection()
                else -> AuditSection()
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
    )
}

@Composable
private fun UploadButton(label: String, uploadedName: String?, onUploaded: (String?) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .mapCatching { f -> ApiClient.uploadFile(f.name, f.mime, f.bytes).getOrThrow() }
                    .fold(onSuccess = { onUploaded(it.name) }, onFailure = { onError(it.userMessage()) })
                busy = false
            }
        }
    }
    OutlinedButton(enabled = !busy, onClick = { launcher.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
        Text(if (busy) "Загрузка…" else if (uploadedName != null) "$label ✔" else label)
    }
}

@Composable
private fun EconomyAndGrantsSection() {
    val scope = rememberCoroutineScope()
    var username by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var neroAmount by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("") }
    var modelId by rememberSaveable { mutableStateOf<Long?>(null) }
    var models by remember { mutableStateOf<List<GiftModelDto>>(emptyList()) }

    var welcomeBonus by remember { mutableStateOf("1000") }
    var premPrice by remember { mutableStateOf("300") }
    var premDays by remember { mutableStateOf("30") }
    var feePct by remember { mutableStateOf("5") }

    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ApiClient.giftModels().onSuccess { models = it }
        ApiClient.ownerSettings().onSuccess { s ->
            welcomeBonus = s.welcomeBonusStars.toString()
            premPrice = s.premiumPriceStars.toString()
            premDays = s.premiumDurationDays.toString()
            feePct = s.marketFeePercent.toString()
        }
    }

    fun report(r: Result<String>) {
        isError = r.isFailure
        status = r.fold({ it }, { it.userMessage() })
    }

    SectionCard {
        Text("Настройки экономики и Premium", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Field("Приветственный бонус (STARS)", welcomeBonus, number = true) { welcomeBonus = it.filter(Char::isDigit) }
        Field("Стоимость Premium (STARS)", premPrice, number = true) { premPrice = it.filter(Char::isDigit) }
        Field("Срок Premium (дней)", premDays, number = true) { premDays = it.filter(Char::isDigit) }
        Field("Комиссия маркета (%)", feePct, number = true) { feePct = it.filter(Char::isDigit) }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    ApiClient.ownerUpdateSettings(
                        UpdateSettingsRequest(
                            welcomeBonusStars = welcomeBonus.toLongOrNull(),
                            premiumPriceStars = premPrice.toLongOrNull(),
                            premiumDurationDays = premDays.toIntOrNull(),
                            marketFeePercent = feePct.toLongOrNull(),
                        ),
                    ).fold(
                        onSuccess = { isError = false; status = "Настройки экономики обновлены" },
                        onFailure = { isError = true; status = it.userMessage() },
                    )
                }
            },
        ) { Text("Сохранить настройки") }
    }

    SectionCard {
        Text("Операции с пользователем", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Field("Username получателя", username) { username = it }
        Field("STARS (можно с минусом для списания)", amount) { amount = it.filter { ch -> ch.isDigit() || ch == '-' } }
        Button(
            enabled = username.isNotBlank() && amount.toLongOrNull() != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = { scope.launch { report(ApiClient.grantStars(username.trim(), amount.toLong())) } },
        ) { Text("Начислить / списать STARS") }

        HorizontalDivider()
        Field("Premium (дней 1–3650)", days, number = true) { days = it.filter(Char::isDigit) }
        Button(
            enabled = username.isNotBlank() && days.toIntOrNull() != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = { scope.launch { report(ApiClient.grantPremium(username.trim(), days.toInt())) } },
        ) { Text("Выдать Premium") }

        HorizontalDivider()
        Text("Выдать подарок", style = MaterialTheme.typography.titleSmall)
        models.forEach { m ->
            FilterChip(
                selected = modelId == m.id,
                onClick = { modelId = m.id },
                label = { Text("#${m.id} ${m.name} (${m.rarity})") },
            )
        }
        Button(
            enabled = username.isNotBlank() && modelId != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = { scope.launch { report(ApiClient.grantGift(username.trim(), modelId!!)) } },
        ) { Text("Выдать подарок") }
    }
    SectionCard {
        Text("NeroGram Coins (отдельно от STARS)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("Начисление и списание внутренних монет NeroGram. Можно указать собственный username.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Field("Username получателя", username) { username = it }
        Field("Количество NeroGram Coins (+ или -)", neroAmount) { neroAmount = it.filter { ch -> ch.isDigit() || ch == '-' } }
        Button(
            enabled = username.isNotBlank() && neroAmount.toLongOrNull() != null && neroAmount.toLongOrNull() != 0L,
            modifier = Modifier.fillMaxWidth(),
            onClick = { scope.launch { report(ApiClient.ownerGrantNeroCoins(username.trim(), neroAmount.toLong())) } },
        ) { Text("Начислить / списать NeroGram Coins") }
    }
    StatusBanner(status, isError = isError)
}

@Composable
private fun CatalogSection() {
    val scope = rememberCoroutineScope()
    var collections by remember { mutableStateOf<List<CollectionDto>>(emptyList()) }
    var models by remember { mutableStateOf<List<GiftModelDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    var slug by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var colDesc by rememberSaveable { mutableStateOf("") }
    var cover by rememberSaveable { mutableStateOf<String?>(null) }

    var collectionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var modelDesc by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("COLLECTIBLE") }
    var rarity by rememberSaveable { mutableStateOf("COMMON") }
    var image by rememberSaveable { mutableStateOf<String?>(null) }
    var animation by rememberSaveable { mutableStateOf<String?>(null) }
    var supply by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }

    fun fail(msg: String) { isError = true; status = msg }
    fun ok(msg: String) { isError = false; status = msg }
    suspend fun reload() {
        ApiClient.collections().onSuccess { collections = it }
        ApiClient.giftModels().onSuccess { models = it }
    }

    LaunchedEffect(Unit) { reload() }

    SectionCard {
        Text("Новая коллекция", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Field("slug (a-z, 0-9, -)", slug) { slug = it.lowercase() }
        Field("Название", title) { title = it }
        Field("Описание", colDesc) { colDesc = it }
        UploadButton("Обложка коллекции", cover, { cover = it }, ::fail)
        Button(
            enabled = slug.length >= 2 && title.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    ApiClient.createCollection(CreateCollectionRequest(slug, title, colDesc, cover)).fold(
                        onSuccess = { ok("Коллекция «${it.title}» создана (#${it.id})"); slug = ""; title = ""; colDesc = ""; cover = null; reload() },
                        onFailure = { fail(it.userMessage()) },
                    )
                }
            },
        ) { Text("Создать коллекцию") }
    }

    SectionCard {
        Text("Новая модель подарка", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        collections.forEach { c ->
            FilterChip(selected = collectionId == c.id, onClick = { collectionId = c.id }, label = { Text("#${c.id} ${c.title}") })
        }
        Field("Название модели", name) { name = it }
        Field("Описание", modelDesc) { modelDesc = it }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("COLLECTIBLE", "BADGE", "CELEBRATION", "ART", "VIP", "OTHER").forEach { c ->
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY").forEach { r ->
                FilterChip(selected = rarity == r, onClick = { rarity = r }, label = { Text(r) })
            }
        }
        UploadButton("Изображение подарка", image, { image = it }, ::fail)
        UploadButton("Анимация (необязательно)", animation, { animation = it }, ::fail)
        Field("Лимит тиража (пусто = без лимита)", supply, number = true) { supply = it.filter(Char::isDigit) }
        Field("Цена в STARS (необязательно)", price, number = true) { price = it.filter(Char::isDigit) }
        Button(
            enabled = collectionId != null && name.isNotBlank() && image != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val req = CreateGiftModelRequest(
                        collectionId = collectionId!!, name = name.trim(), description = modelDesc.trim(),
                        category = category, rarity = rarity, imageFile = image!!, animationFile = animation,
                        supplyLimit = supply.toIntOrNull(), priceStars = price.toLongOrNull(),
                    )
                    ApiClient.createGiftModel(req).fold(
                        onSuccess = { ok("Модель «${it.name}» создана (#${it.id})"); name = ""; modelDesc = ""; image = null; animation = null; supply = ""; price = ""; reload() },
                        onFailure = { fail(it.userMessage()) },
                    )
                }
            },
        ) { Text("Создать подарок") }
    }

    if (models.isNotEmpty()) {
        SectionCard {
            Text("Изменить редкость моделей", style = MaterialTheme.typography.titleSmall)
            models.forEach { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${m.name} (${m.rarity})")
                    OutlinedButton(onClick = {
                        val nextRarity = when (m.rarity) {
                            "COMMON" -> "RARE"
                            "RARE" -> "EPIC"
                            "EPIC" -> "LEGENDARY"
                            else -> "COMMON"
                        }
                        scope.launch {
                            ApiClient.ownerUpdateGiftModel(m.id, UpdateGiftModelRequest(rarity = nextRarity)).onSuccess { reload() }
                        }
                    }) { Text("Редкость →") }
                }
            }
        }
    }
    StatusBanner(status, isError = isError)
}

@Composable
private fun RegionsSection() {
    var regions by remember { mutableStateOf<List<RegionDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ApiClient.ownerRegions().fold({ regions = it }, { isError = true; status = it.userMessage() })
    }

    regions.forEach { r ->
        RegionRow(r) { updated ->
            regions = regions.map { if (it.code == updated.code) updated else it }
            isError = false
            status = "Сохранено: ${updated.code}"
        }
    }
    StatusBanner(status, isError = isError)
}

@Composable
private fun RegionRow(region: RegionDto, onSaved: (RegionDto) -> Unit) {
    val scope = rememberCoroutineScope()
    var price by remember(region) { mutableStateOf(region.priceStars.toString()) }
    var minD by remember(region) { mutableStateOf(region.minDigits.toString()) }
    var maxD by remember(region) { mutableStateOf(region.maxDigits.toString()) }
    var enabled by remember(region) { mutableStateOf(region.enabled) }
    var allowCustom by remember(region) { mutableStateOf(region.allowCustom) }
    var error by remember { mutableStateOf<String?>(null) }

    SectionCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${region.code} · ${region.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Самостоятельный выбор номера", style = MaterialTheme.typography.bodySmall)
            Switch(checked = allowCustom, onCheckedChange = { allowCustom = it })
        }
        Field("Цена в STARS (0 = бесплатно)", price, number = true) { price = it.filter(Char::isDigit) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = minD, onValueChange = { minD = it.filter(Char::isDigit) }, label = { Text("Мин. цифр") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = maxD, onValueChange = { maxD = it.filter(Char::isDigit) }, label = { Text("Макс. цифр") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        StatusBanner(error, isError = true)
        Button(
            enabled = price.toLongOrNull() != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    ApiClient.ownerUpdateRegion(
                        UpdateRegionRequest(region.code, price.toLong(), enabled, minD.toIntOrNull(), maxD.toIntOrNull(), allowCustom),
                    ).fold(onSuccess = { error = null; onSaved(it) }, onFailure = { error = it.userMessage() })
                }
            },
        ) { Text("Сохранить ${region.code}") }
    }
}

@Composable
private fun UsersSection() {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var users by remember { mutableStateOf<List<UserDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun search() {
        scope.launch {
            ApiClient.ownerUsers(query.trim()).fold(
                onSuccess = { users = it; isError = false },
                onFailure = { isError = true; status = it.userMessage() },
            )
        }
    }

    LaunchedEffect(Unit) { search() }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Поиск по логину") }, modifier = Modifier.weight(1f), singleLine = true)
        Button(onClick = { search() }) { Text("Найти") }
    }
    StatusBanner(status, isError = isError)
    users.forEach { u ->
        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${u.username} · ${u.role} · ${u.stars} ★", fontWeight = FontWeight.SemiBold)
                    if (u.numbers.isNotEmpty()) Text(u.numbers.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = GoldPrimary)
                    u.premiumUntil?.let { Text("Premium до ${it.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (u.isBanned) Text("ЗАБЛОКИРОВАН: ${u.banReason ?: ""}", color = CrimsonErr, style = MaterialTheme.typography.bodySmall)
                }
                if (u.role != "OWNER") {
                    OutlinedButton(onClick = {
                        scope.launch {
                            ApiClient.ownerBanUser(u.username, !u.isBanned, if (!u.isBanned) "Нарушение правил NEROGRAM" else null).fold(
                                onSuccess = { isError = false; status = it; search() },
                                onFailure = { isError = true; status = it.userMessage() },
                            )
                        }
                    }) { Text(if (u.isBanned) "Разбан" else "Бан") }
                }
            }
        }
    }
}

@Composable
private fun MarketModerationSection() {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<MarketReportDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun load() {
        ApiClient.ownerMarketReports().fold(
            onSuccess = { reports = it },
            onFailure = { isError = true; status = it.userMessage() },
        )
    }

    LaunchedEffect(Unit) { load() }

    StatusBanner(status, isError = isError)
    if (reports.isEmpty()) {
        SectionCard { Text("Жалоб на лоты Marketplace нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    } else {
        reports.forEach { r ->
            SectionCard {
                Text("Жалоба #${r.id} на лот #${r.listingId} · ${r.status}", fontWeight = FontWeight.SemiBold)
                Text("От @${r.reporterName}: ${r.reason}", style = MaterialTheme.typography.bodySmall)
                if (r.status == "OPEN") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    ApiClient.ownerResolveReport(r.id, ResolveReportRequest("RESOLVED", true, "Лот удалён модератором"))
                                        .onSuccess { status = it; load() }
                                }
                            },
                        ) { Text("Снять лот") }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    ApiClient.ownerResolveReport(r.id, ResolveReportRequest("DISMISSED", false, "Нарушений не найдено"))
                                        .onSuccess { status = it; load() }
                                }
                            },
                        ) { Text("Отклонить") }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotsAdminSection() {
    val scope = rememberCoroutineScope()
    var bots by remember { mutableStateOf<List<BotDto>>(emptyList()) }
    var slug by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("TOOLS") }
    var ageRestricted by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun load() { ApiClient.ownerBots().onSuccess { bots = it } }
    LaunchedEffect(Unit) { load() }

    SectionCard {
        Text("Добавить бота в каталог", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Field("slug", slug) { slug = it.lowercase() }
        Field("Название", name) { name = it }
        Field("Username бота", username) { username = it }
        Field("Описание", desc) { desc = it }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("GAMES", "ENTERTAINMENT", "SHOPPING", "TOOLS", "FINANCE", "MARKETPLACES", "OTHER").forEach { c ->
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = ageRestricted, onCheckedChange = { ageRestricted = it })
            Text("Возрастное ограничение 18+")
        }
        Button(
            enabled = slug.length >= 2 && name.isNotBlank() && username.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    ApiClient.ownerCreateBot(CreateBotRequest(slug, name, username, desc, category, ageRestricted = ageRestricted)).fold(
                        onSuccess = { isError = false; status = "Бот добавлен"; slug = ""; name = ""; username = ""; desc = ""; load() },
                        onFailure = { isError = true; status = it.userMessage() },
                    )
                }
            },
        ) { Text("Создать бота") }
    }

    StatusBanner(status, isError = isError)
    bots.forEach { b ->
        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${b.name} (@${b.username})", fontWeight = FontWeight.SemiBold)
                    Text("${b.category} · Одобрен: ${b.isApproved} · Активен: ${b.isActive}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = b.isActive, onCheckedChange = { active ->
                    scope.launch { ApiClient.ownerUpdateBot(b.id, UpdateBotRequest(isActive = active)).onSuccess { load() } }
                })
            }
        }
    }
}

@Composable
private fun ApkAdminSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var releases by remember { mutableStateOf<List<ReleaseMetaDto>>(emptyList()) }
    var versionName by remember { mutableStateOf("") }
    var versionCode by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var allowKeyChange by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() { ApiClient.ownerReleases().onSuccess { releases = it } }
    LaunchedEffect(Unit) { load() }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val code = versionCode.toIntOrNull()
        if (uri != null && versionName.isNotBlank() && code != null) {
            busy = true; status = null
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .mapCatching { f ->
                        ApiClient.ownerUploadApk(f.name, f.bytes, versionName.trim(), code, notes.trim(), null, allowKeyChange).getOrThrow()
                    }
                    .fold(
                        onSuccess = { rel -> isError = false; status = "Опубликован релиз ${rel.versionName} (${rel.versionCode})"; versionName = ""; versionCode = ""; notes = ""; load() },
                        onFailure = { isError = true; status = it.userMessage() },
                    )
                busy = false
            }
        } else if (uri != null) {
            isError = true; status = "Укажите versionName и числовой versionCode перед выбором APK"
        }
    }

    SectionCard {
        Text("Публикация APK (NEROGRAM APK BOT)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Field("versionName (например 1.0.1)", versionName) { versionName = it }
        Field("versionCode (целое > последнего)", versionCode, number = true) { versionCode = it.filter(Char::isDigit) }
        Field("Описание изменений", notes) { notes = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = allowKeyChange, onCheckedChange = { allowKeyChange = it })
            Text("Разрешить смену ключа подписи")
        }
        Button(
            enabled = !busy && versionName.isNotBlank() && versionCode.toIntOrNull() != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = { apkPicker.launch("application/vnd.android.package-archive") },
        ) { Text(if (busy) "Загрузка APK…" else "Выбрать и опубликовать APK") }
        StatusBanner(status, isError = isError)
    }

    releases.forEach { r ->
        SectionCard {
            Text("v${r.versionName} (сборка ${r.versionCode}) · ${formatBytes(r.sizeBytes)}", fontWeight = FontWeight.SemiBold, color = GoldPrimary)
            Text("SHA-256: ${r.sha256}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AuditSection() {
    var items by remember { mutableStateOf<List<AuditDto>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { ApiClient.ownerAudit().fold({ items = it }, { error = it.userMessage() }) }

    Text("Журнал безопасности и действий OWNER", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    StatusBanner(error, isError = true)
    items.forEach { a ->
        SectionCard {
            Text("${a.action} · ${a.actor ?: "система"} · ${a.createdAt.take(19).replace('T', ' ')}", style = MaterialTheme.typography.labelMedium, color = GoldPrimary)
            Text(a.details, style = MaterialTheme.typography.bodySmall)
        }
    }
}
