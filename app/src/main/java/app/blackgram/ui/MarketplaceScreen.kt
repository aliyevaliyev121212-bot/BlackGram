package app.blackgram.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.ListingDto
import app.blackgram.net.MarketDealDto
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/** Экран 15: NEROGRAM Marketplace — поиск, фильтры, безопасная покупка, жалобы и история сделок. */
@Composable
fun MarketplaceScreen(vm: SessionViewModel, user: UserDto) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Лоты, 1 = История сделок
    var search by remember { mutableStateOf("") }
    var rarity by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf("newest") }
    var listings by remember { mutableStateOf<List<ListingDto>>(emptyList()) }
    var deals by remember { mutableStateOf<List<MarketDealDto>>(emptyList()) }
    var reportTarget by remember { mutableStateOf<ListingDto?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun reload() {
        ApiClient.marketListings(q = search.trim(), rarity = rarity, sort = sort).fold(
            onSuccess = { listings = it },
            onFailure = { isError = true; status = it.userMessage() },
        )
        ApiClient.marketHistory().onSuccess { deals = it }
    }

    LaunchedEffect(rarity, sort) { reload() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionCard {
            Text("Торговая площадка", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Покупка и продажа коллекционных предметов NeroGram", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("ВАШ БАЛАНС", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${user.stars} STARS", style = MaterialTheme.typography.titleMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("АКТИВНЫЕ ЛОТЫ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${listings.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Лоты (${listings.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Мои сделки (${deals.size})") })
        }

        StatusBanner(status, isError = isError)

        if (tab == 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Поиск предмета или продавца") },
                )
                Button(onClick = { scope.launch { reload() } }) { Text("Найти") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = rarity == null, onClick = { rarity = null }, label = { Text("Все") })
                listOf("RARE", "EPIC", "LEGENDARY").forEach { r ->
                    FilterChip(selected = rarity == r, onClick = { rarity = r }, label = { Text(r.take(4)) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = sort == "newest", onClick = { sort = "newest" }, label = { Text("Новые") })
                FilterChip(selected = sort == "price_asc", onClick = { sort = "price_asc" }, label = { Text("Дешевле") })
                FilterChip(selected = sort == "price_desc", onClick = { sort = "price_desc" }, label = { Text("Дороже") })
            }

            if (listings.isEmpty()) {
                SectionCard { Text("Активных лотов пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                listings.forEach { l ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = l.item.model.imageUrl,
                                contentDescription = l.item.model.name,
                                modifier = Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Column(Modifier.weight(1f)) {
                                Text("${l.item.model.name} #${l.item.serial}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${l.item.model.rarity} · продавец @${l.sellerName}", style = MaterialTheme.typography.bodySmall, color = rarityColor(l.item.model.rarity))
                                Text("${l.price} STARS", color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (l.sellerId == user.id) {
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            ApiClient.cancelListing(l.id).fold(
                                                onSuccess = { isError = false; status = it; reload() },
                                                onFailure = { isError = true; status = it.userMessage() },
                                            )
                                        }
                                    },
                                ) { Text("Снять лот") }
                            } else {
                                Button(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            ApiClient.buyListing(l.id).fold(
                                                onSuccess = { isError = false; status = it; vm.refreshUser(); reload() },
                                                onFailure = { isError = true; status = it.userMessage() },
                                            )
                                        }
                                    },
                                ) { Text("Купить за ${l.price} ★") }
                                OutlinedButton(onClick = { reportReason = ""; reportTarget = l }) { Text("Жалоба") }
                            }
                        }
                    }
                }
            }
        } else {
            if (deals.isEmpty()) {
                SectionCard { Text("Завершённых сделок пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                SectionCard {
                    deals.forEach { d ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${d.itemName} #${d.serial} (${d.role})", fontWeight = FontWeight.Medium)
                                Text("Контрагент: @${d.counterparty} · комиссия ${d.fee} ★", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${d.price} ★", color = GoldPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    reportTarget?.let { l ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("Жалоба на лот #${l.id}") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("Причина жалобы") },
                    maxLines = 3,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val reason = reportReason.trim()
                    if (reason.isEmpty()) return@Button
                    reportTarget = null
                    scope.launch {
                        ApiClient.reportListing(l.id, reason).fold(
                            onSuccess = { isError = false; status = it },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                    }
                }) { Text("Отправить") }
            },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("Отмена") } },
        )
    }
}
