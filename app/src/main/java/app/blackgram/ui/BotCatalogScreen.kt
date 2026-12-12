package app.blackgram.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.BotDto
import app.blackgram.net.userMessage
import app.blackgram.ui.theme.CrimsonErr
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private val BOT_CATEGORIES = listOf(
    null to "Все",
    "GAMES" to "Игры",
    "ENTERTAINMENT" to "Развлечения",
    "SHOPPING" to "Магазины",
    "TOOLS" to "Инструменты",
    "FINANCE" to "Финансы",
    "MARKETPLACES" to "Маркетплейсы",
    "OTHER" to "Другое",
)

private val ALL_PERMISSIONS = listOf("profile_read", "balance_read", "market_read", "notifications", "auth_codes", "virtual_numbers", "release_read")

/** Экран 16: Каталог ботов NEROGRAM — поиск, категории, избранное, страница бота и разрешения. */
@Composable
fun BotCatalogScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var favOnly by remember { mutableStateOf(false) }
    var bots by remember { mutableStateOf<List<BotDto>>(emptyList()) }
    var selectedBot by remember { mutableStateOf<BotDto?>(null) }
    var permSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    suspend fun load() {
        ApiClient.bots(q = search.trim(), category = category, favorites = favOnly).fold(
            onSuccess = { bots = it },
            onFailure = { isError = true; status = it.userMessage() },
        )
    }

    LaunchedEffect(category, favOnly) { load() }

    Scaffold(topBar = { BlackgramTopBar("Каталог ботов", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionCard {
                Text("Экосистема ботов", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Сервисы и мини-приложения NeroGram. Перед подключением проверяйте, к каким данным запрашивается доступ.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                androidx.compose.material3.HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("НАЙДЕНО БОТОВ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${bots.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Поиск бота") },
                )
                Button(onClick = { scope.launch { load() } }) { Text("Найти") }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = favOnly, onClick = { favOnly = !favOnly }, label = { Text("Избранное") })
                BOT_CATEGORIES.forEach { (code, title) ->
                    FilterChip(selected = category == code, onClick = { category = code }, label = { Text(title) })
                }
            }

            StatusBanner(status, isError = isError)

            if (bots.isEmpty()) {
                SectionCard { Text("Боты по выбранным фильтрам не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                bots.forEach { b ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("@${b.username} · ${b.category}", style = MaterialTheme.typography.bodySmall, color = GoldPrimary)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    ApiClient.favoriteBot(b.id, !b.isFavorite).fold(
                                        onSuccess = { load() },
                                        onFailure = { isError = true; status = it.userMessage() },
                                    )
                                }
                            }) {
                                Icon(
                                    if (b.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = "Избранное",
                                    tint = GoldPrimary,
                                )
                            }
                        }
                        if (b.ageRestricted) {
                            Text("Возрастное ограничение 18+ · Модерация OWNER", color = CrimsonErr, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(b.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                permSet = b.userPermissions.toSet()
                                selectedBot = b
                            },
                        ) { Text("Страница бота и разрешения") }
                    }
                }
            }
        }
    }

    selectedBot?.let { bot ->
        AlertDialog(
            onDismissRequest = { selectedBot = null },
            title = { Text(bot.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("@${bot.username} · ${bot.category}", color = GoldPrimary)
                    Text(bot.description, style = MaterialTheme.typography.bodySmall)
                    Text("Настройки разрешений:", fontWeight = FontWeight.SemiBold)
                    ALL_PERMISSIONS.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = perm in permSet,
                                onCheckedChange = { checked ->
                                    permSet = if (checked) permSet + perm else permSet - perm
                                },
                            )
                            Text(perm, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val botId = bot.id
                    val list = permSet.toList()
                    selectedBot = null
                    scope.launch {
                        ApiClient.updateBotPermissions(botId, list).fold(
                            onSuccess = { isError = false; status = it; load() },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                    }
                }) { Text("Сохранить разрешения") }
            },
            dismissButton = { TextButton(onClick = { selectedBot = null }) { Text("Закрыть") } },
        )
    }
}
