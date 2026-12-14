package app.blackgram.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.BuyGiftRequest
import app.blackgram.net.CollectionDto
import app.blackgram.net.GiftItemDto
import app.blackgram.net.GiftModelDto
import app.blackgram.net.GiftTransferDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.util.UUID

/** Экран 12: Каталог подарков NEROGRAM — покупка себе или отправка другому пользователю. */
@Composable
fun GiftsScreen(vm: SessionViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var gifts by remember { mutableStateOf<List<GiftModelDto>>(emptyList()) }
    var selectedRarity by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var buyTarget by remember { mutableStateOf<GiftModelDto?>(null) }
    var recipient by remember { mutableStateOf("") }
    var giftMessage by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun load() {
        ApiClient.giftModels(rarity = selectedRarity, q = search.trim()).fold(
            onSuccess = { gifts = it },
            onFailure = { isError = true; status = it.userMessage() },
        )
    }

    LaunchedEffect(selectedRarity) { load() }

    Scaffold(topBar = { BlackgramTopBar("Подарки NEROGRAM", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Поиск подарка") },
                )
                Button(onClick = { scope.launch { load() } }) { Text("Найти") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedRarity == null, onClick = { selectedRarity = null }, label = { Text("Все") })
                listOf("COMMON", "RARE", "EPIC", "LEGENDARY").forEach { r ->
                    FilterChip(selected = selectedRarity == r, onClick = { selectedRarity = r }, label = { Text(r.take(4)) })
                }
            }

            StatusBanner(status, isError = isError)

            if (gifts.isEmpty()) {
                SectionCard { Text("Подарки пока не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                gifts.forEach { m ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = m.imageUrl,
                                contentDescription = m.name,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${m.rarity} · ${m.category} · ${m.minted}/${m.supplyLimit ?: "∞"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = rarityColor(m.rarity),
                                )
                                if (m.description.isNotBlank()) {
                                    Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(m.priceStars?.let { "$it ★" } ?: "Только выдача", color = GoldPrimary, fontWeight = FontWeight.Bold)
                            if (m.priceStars != null) {
                                Button(onClick = { recipient = ""; giftMessage = ""; buyTarget = m }) {
                                    Text("Купить / Подарить")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    buyTarget?.let { m ->
        AlertDialog(
            onDismissRequest = { buyTarget = null },
            title = { Text(m.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Цена: ${m.priceStars} STARS", color = GoldPrimary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        singleLine = true,
                        label = { Text("Получатель (пусто = себе)") },
                    )
                    OutlinedTextField(
                        value = giftMessage,
                        onValueChange = { giftMessage = it },
                        singleLine = true,
                        label = { Text("Подпись к подарку (необязательно)") },
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val modelId = m.id
                    val rec = recipient.trim().takeIf { it.isNotEmpty() }
                    val msg = giftMessage.trim().takeIf { it.isNotEmpty() }
                    buyTarget = null
                    scope.launch {
                        ApiClient.buyGift(BuyGiftRequest(modelId, rec, msg, UUID.randomUUID().toString())).fold(
                            onSuccess = { item ->
                                isError = false
                                status = if (rec == null) "Куплен предмет ${item.model.name} #${item.serial}" else "Подарок #${item.serial} отправлен $rec"
                                vm.refreshUser()
                                load()
                            },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                    }
                }) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { buyTarget = null }) { Text("Отмена") } },
        )
    }
}

/** Экран 13: Коллекции подарков NEROGRAM. */
@Composable
fun CollectionsScreen(onBack: () -> Unit) {
    var collections by remember { mutableStateOf<List<CollectionDto>>(emptyList()) }
    var models by remember { mutableStateOf<List<GiftModelDto>>(emptyList()) }
    var selectedCollection by remember { mutableStateOf<CollectionDto?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ApiClient.collections().fold(
            onSuccess = {
                collections = it
                selectedCollection = it.firstOrNull()
            },
            onFailure = { error = it.userMessage() },
        )
    }

    LaunchedEffect(selectedCollection?.id) {
        val cid = selectedCollection?.id ?: return@LaunchedEffect
        ApiClient.giftModels(collectionId = cid).onSuccess { models = it }
    }

    Scaffold(topBar = { BlackgramTopBar("Коллекции", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusBanner(error, isError = true)
            if (collections.isEmpty()) {
                SectionCard { Text("Коллекции пока не созданы", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                collections.forEach { c ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!c.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = c.coverUrl,
                                    contentDescription = c.title,
                                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${c.slug} · предметов в серии: ${c.itemsCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (c.description.isNotBlank()) Text(c.description, style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = { selectedCollection = c }) {
                                Text(if (selectedCollection?.id == c.id) "Выбрано" else "Открыть")
                            }
                        }
                    }
                }

                selectedCollection?.let { c ->
                    SectionCard {
                        Text("Модели коллекции «${c.title}»", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (models.isEmpty()) {
                            Text("В этой коллекции пока нет предметов", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            models.forEach { m ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${m.name} (${m.rarity})")
                                    Text("${m.minted}/${m.supplyLimit ?: "∞"}", color = GoldPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun RotatingGiftCard(item: GiftItemDto) {
    val transition = rememberInfiniteTransition()
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6200),
            repeatMode = RepeatMode.Restart,
        ),
    )
    val rarity = rarityColor(item.model.rarity)
    Box(
        modifier = Modifier
            .size(width = 104.dp, height = 132.dp)
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(rarity.copy(alpha = 0.95f), rarity.copy(alpha = 0.38f), MaterialTheme.colorScheme.surfaceVariant)
                )
            )
            .border(1.dp, rarity.copy(alpha = 0.85f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = item.model.imageUrl,
            contentDescription = "NFT ${item.model.name}",
            modifier = Modifier.fillMaxSize().padding(8.dp),
            contentScale = ContentScale.Fit,
        )
        Text(
            text = "#${item.serial}",
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Экран 14: Инвентарь — предметы пользователя, продажа на маркете, передача и история перемещений. */
@Composable
fun InventoryScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<GiftItemDto>>(emptyList()) }
    var sellItem by remember { mutableStateOf<GiftItemDto?>(null) }
    var transferItem by remember { mutableStateOf<GiftItemDto?>(null) }
    var historyItem by remember { mutableStateOf<GiftItemDto?>(null) }
    var historyList by remember { mutableStateOf<List<GiftTransferDto>>(emptyList()) }

    var price by remember { mutableStateOf("") }
    var recipient by remember { mutableStateOf("") }
    var transferMsg by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun load() {
        ApiClient.inventory().fold(
            onSuccess = { items = it },
            onFailure = { isError = true; status = it.userMessage() },
        )
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(topBar = { BlackgramTopBar("Инвентарь", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Мои предметы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Коллекция и управление подарками", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(items.size.toString(), style = MaterialTheme.typography.headlineSmall, color = GoldPrimary, fontWeight = FontWeight.Bold)
                }
            }
            StatusBanner(status, isError = isError)
            if (items.isEmpty()) {
                SectionCard { Text("Ваш инвентарь пуст. Купите подарок в каталоге, чтобы он появился здесь.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items.forEach { item ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RotatingGiftCard(item)
                            Column(Modifier.weight(1f)) {
                                Text("${item.model.name} #${item.serial}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${item.model.rarity} · ID предмета ${item.id}", style = MaterialTheme.typography.bodySmall, color = rarityColor(item.model.rarity))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { price = ""; sellItem = item }, modifier = Modifier.weight(1f)) { Text("Продать") }
                            OutlinedButton(onClick = { recipient = ""; transferMsg = ""; transferItem = item }, modifier = Modifier.weight(1f)) { Text("Передать") }
                            OutlinedButton(onClick = {
                                historyItem = item
                                scope.launch { ApiClient.itemHistory(item.id).onSuccess { historyList = it } }
                            }) { Text("История") }
                        }
                    }
                }
            }
        }
    }

    sellItem?.let { item ->
        AlertDialog(
            onDismissRequest = { sellItem = null },
            title = { Text("Выставить ${item.model.name} #${item.serial}") },
            text = {
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.filter(Char::isDigit) },
                    singleLine = true,
                    label = { Text("Цена в STARS") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val p = price.toLongOrNull() ?: return@Button
                    sellItem = null
                    scope.launch {
                        ApiClient.createListing(item.id, p).fold(
                            onSuccess = { isError = false; status = it; load() },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                    }
                }) { Text("Выставить") }
            },
            dismissButton = { TextButton(onClick = { sellItem = null }) { Text("Отмена") } },
        )
    }

    transferItem?.let { item ->
        AlertDialog(
            onDismissRequest = { transferItem = null },
            title = { Text("Передать ${item.model.name} #${item.serial}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = recipient, onValueChange = { recipient = it }, singleLine = true, label = { Text("Username или номер +…") })
                    OutlinedTextField(value = transferMsg, onValueChange = { transferMsg = it }, singleLine = true, label = { Text("Сообщение (необязательно)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val rec = recipient.trim()
                    if (rec.isEmpty()) return@Button
                    transferItem = null
                    scope.launch {
                        ApiClient.transferGift(item.id, rec, transferMsg.trim().takeIf { it.isNotEmpty() }).fold(
                            onSuccess = { isError = false; status = it; load() },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                    }
                }) { Text("Передать") }
            },
            dismissButton = { TextButton(onClick = { transferItem = null }) { Text("Отмена") } },
        )
    }

    historyItem?.let { item ->
        AlertDialog(
            onDismissRequest = { historyItem = null },
            title = { Text("История ${item.model.name} #${item.serial}") },
            text = {
                Column(Modifier.height(240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (historyList.isEmpty()) Text("Записей пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    historyList.forEach { h ->
                        Text("${h.transferType}: ${h.fromUsername ?: "система"} → ${h.toUsername}", fontWeight = FontWeight.Medium)
                        h.priceStars?.let { Text("Цена: $it ★", color = GoldPrimary, style = MaterialTheme.typography.bodySmall) }
                        Text(h.createdAt.take(19).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyItem = null }) { Text("Закрыть") } },
        )
    }
}
