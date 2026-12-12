package app.blackgram.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.ChatDto
import app.blackgram.net.GiftModelDto
import app.blackgram.net.ReleaseMetaDto
import app.blackgram.net.UserDto
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary

/** Экран 5: Главная — центр экосистемы NEROGRAM. */
@Composable
fun HomeScreen(
    vm: SessionViewModel,
    user: UserDto,
    onNavigate: (AppRoute) -> Unit,
) {
    var recentChats by remember { mutableStateOf<List<ChatDto>>(emptyList()) }
    var featuredGifts by remember { mutableStateOf<List<GiftModelDto>>(emptyList()) }
    var latestRelease by remember { mutableStateOf<ReleaseMetaDto?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshUser()
        ApiClient.chats().onSuccess { recentChats = it.take(3) }
        ApiClient.giftModels().onSuccess { featuredGifts = it.take(4) }
        ApiClient.latestRelease().onSuccess { latestRelease = it }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                UserAvatar(
                    name = user.displayName.ifBlank { user.username },
                    avatarUrl = user.avatarUrl,
                    isPremium = user.premiumUntil != null,
                    size = 48.dp,
                )
                Column {
                    Text(
                        user.displayName.ifBlank { user.username },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row {
                IconButton(onClick = { onNavigate(AppRoute.UserSearch) }) {
                    Icon(Icons.Filled.Search, contentDescription = "Поиск пользователей")
                }
                IconButton(onClick = { onNavigate(AppRoute.Notifications) }) {
                    BadgedBox(
                        badge = {
                            if (vm.unreadNotifications > 0) {
                                Badge { Text("${vm.unreadNotifications}") }
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Уведомления")
                    }
                }
            }
        }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("NEROGRAM STARS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${user.stars} ★", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = GoldPrimary)
                    Text(
                        if (user.premiumUntil != null) "Premium активен до ${user.premiumUntil.take(10)}" else "Стандартный аккаунт",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                    Button(onClick = { onNavigate(AppRoute.Stars) }) { Text("Кошелёк") }
                    OutlinedButton(onClick = { onNavigate(AppRoute.Premium) }) { Text("Premium") }
                }
            }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("НОМЕРА", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${user.numbers.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GoldPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("НЕПРОЧИТАННЫЕ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${vm.unreadNotifications}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GoldPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ПОСЛЕДНИЕ ЧАТЫ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${recentChats.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GoldPrimary)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("СЕРВИСЫ NEROGRAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text("Экосистема", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        QuickActionGrid(
            items = listOf(
                Triple("Номера", Icons.Filled.Dialpad, AppRoute.NumberPicker),
                Triple("Подарки", Icons.Filled.CardGiftcard, AppRoute.Gifts),
                Triple("Коллекции", Icons.Filled.CollectionsBookmark, AppRoute.Collections),
                Triple("Инвентарь", Icons.Filled.Inventory2, AppRoute.Inventory),
                Triple("Маркет", Icons.Filled.Storefront, AppRoute.Marketplace),
                Triple("Боты", Icons.Filled.SmartToy, AppRoute.BotCatalog),
                Triple("Stars", Icons.Filled.Star, AppRoute.Stars),
                Triple("Premium", Icons.Filled.WorkspacePremium, AppRoute.Premium),
                Triple("Настройки", Icons.Filled.Settings, AppRoute.Settings),
                Triple("О приложении", Icons.Filled.Info, AppRoute.About),
            ),
            onNavigate = onNavigate,
        )

        if (recentChats.isNotEmpty()) {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Последние чаты", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Все →", color = GoldPrimary, modifier = Modifier.clickable { onNavigate(AppRoute.Chats) })
                }
                recentChats.forEach { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(AppRoute.ChatDetail(c.id, c.partner.displayName.ifBlank { c.partner.username })) }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.partner.displayName.ifBlank { c.partner.username }, fontWeight = FontWeight.Medium)
                            Text(
                                c.lastMessage?.body?.ifBlank { "[Вложение]" } ?: "Нет сообщений",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (c.unreadCount > 0) {
                            Text("${c.unreadCount}", color = GoldPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (featuredGifts.isNotEmpty()) {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Подарки в каталоге", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Открыть →", color = GoldPrimary, modifier = Modifier.clickable { onNavigate(AppRoute.Gifts) })
                }
                featuredGifts.forEach { g ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(AppRoute.Gifts) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${g.name} · ${g.rarity}", style = MaterialTheme.typography.bodyMedium)
                        Text(g.priceStars?.let { "$it ★" } ?: "Эксклюзив", color = GoldPrimary)
                    }
                }
            }
        }

        latestRelease?.let { rel ->
            SectionCard {
                Text("Актуальный APK: v${rel.versionName} (сборка ${rel.versionCode})", style = MaterialTheme.typography.titleSmall)
                Text("Размер: ${formatBytes(rel.sizeBytes)} · SHA-256: ${rel.sha256.take(16)}…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuickActionGrid(
    items: List<Triple<String, ImageVector, AppRoute>>,
    onNavigate: (AppRoute) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (title, icon, route) ->
                    OutlinedButton(
                        onClick = { onNavigate(route) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(title, maxLines = 1)
                    }
                }
            }
        }
    }
}
