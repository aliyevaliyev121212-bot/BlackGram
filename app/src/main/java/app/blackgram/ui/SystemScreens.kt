package app.blackgram.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import app.blackgram.BuildConfig
import app.blackgram.net.ApiClient
import app.blackgram.net.NotificationDto
import app.blackgram.net.ReleaseMetaDto
import app.blackgram.net.SessionDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Экран 17: Уведомления NEROGRAM. */
@Composable
fun NotificationsScreen(vm: SessionViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<NotificationDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        ApiClient.notifications().fold(
            onSuccess = { list = it; loadError = null },
            onFailure = { loadError = it.userMessage() },
        )
        vm.refreshNotificationsCount()
        loading = false
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        topBar = {
            BlackgramTopBar(
                title = "Уведомления",
                onBack = onBack,
                trailing = {
                    if (list.any { !it.isRead }) {
                        Button(onClick = {
                            scope.launch {
                                ApiClient.markNotificationsRead().onSuccess { status = it; load() }
                            }
                        }) { Text("Прочитать") }
                    }
                },
            )
        },
    ) { padding ->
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
                        Text("Центр уведомлений", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (list.isEmpty()) "Все важные события NeroGram будут здесь"
                            else "Всего: ${list.size} · Непрочитано: ${list.count { !it.isRead }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (list.any { !it.isRead }) {
                        Text(
                            list.count { !it.isRead }.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            StatusBanner(status, isError = false)
            StatusBanner(loadError, isError = true)
            if (loading && list.isEmpty()) {
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                    }
                }
            } else if (loadError != null && list.isEmpty()) {
                SectionCard {
                    Text("Не удалось загрузить уведомления", fontWeight = FontWeight.SemiBold)
                    Text(loadError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { scope.launch { load() } }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                }
            } else if (list.isEmpty()) {
                SectionCard { Text("Уведомлений пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                list.forEach { n ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(n.title, fontWeight = FontWeight.SemiBold, color = if (!n.isRead) GoldPrimary else MaterialTheme.colorScheme.onSurface)
                            if (!n.isRead) Text("Новое", color = GoldPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(n.body, style = MaterialTheme.typography.bodyMedium)
                        Text(n.createdAt.take(19).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Telegram-style settings: grouped rows, compact dividers and account-first layout. */
@Composable
fun SettingsScreen(vm: SessionViewModel, onBack: () -> Unit, onNavigate: (AppRoute) -> Unit) {
    val scope = rememberCoroutineScope()
    var sessions by remember { mutableStateOf<List<SessionDto>>(emptyList()) }
    var sessionsError by remember { mutableStateOf<String?>(null) }
    var sessionsLoading by remember { mutableStateOf(false) }
    var showLogoutAllConfirm by remember { mutableStateOf(false) }
    var serverHealth by remember { mutableStateOf("Проверка…") }

    suspend fun refreshSessions() {
        sessionsLoading = true
        ApiClient.sessions().fold(
            onSuccess = { sessions = it; sessionsError = null },
            onFailure = { sessionsError = it.userMessage() },
        )
        sessionsLoading = false
    }

    LaunchedEffect(Unit) {
        refreshSessions()
        serverHealth = ApiClient.health().fold(
            onSuccess = { "Подключено · v" + it.version },
            onFailure = { it.userMessage() },
        )
    }

    Scaffold(topBar = { BlackgramTopBar("Настройки", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            SettingsGroupTitle("АККАУНТ")
            TelegramSettingRow("●", "Профиль", "Имя, фотография, username", onClick = { onNavigate(AppRoute.Profile) })
            TelegramSettingRow("♧", "Уведомления и звуки", "Управление уведомлениями", onClick = { onNavigate(AppRoute.Notifications) })
            TelegramSettingRow("▦", "Виртуальные номера", "Ваши номера NeroGram", onClick = { onNavigate(AppRoute.NumberPicker) })
            TelegramSettingRow("◇", "Подарки и коллекции", "Инвентарь и цифровые предметы", onClick = { onNavigate(AppRoute.Gifts) })

            SettingsGroupTitle("НАСТРОЙКИ")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("◐", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(42.dp))
                Column(Modifier.weight(1f)) {
                    Text("Оформление", style = MaterialTheme.typography.bodyLarge)
                    Text(if (vm.darkTheme) "Тёмная тема" else "Светлая тема", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = vm.darkTheme, onCheckedChange = { vm.updateDarkTheme(it) })
            }
            HorizontalDivider(Modifier.padding(start = 62.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("☷", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(42.dp))
                Column(Modifier.weight(1f)) {
                    Text("Компактный список чатов", style = MaterialTheme.typography.bodyLarge)
                    Text("Меньше высота строк диалогов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = vm.compactChatMode, onCheckedChange = { vm.updateCompactChatMode(it) })
            }
            HorizontalDivider(Modifier.padding(start = 62.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("♧", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(42.dp))
                Column(Modifier.weight(1f)) {
                    Text("Уведомления приложения", style = MaterialTheme.typography.bodyLarge)
                    Text("Локальный параметр; push-доставка ещё не подключена", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = vm.pushAlertsEnabled, onCheckedChange = { vm.updatePushAlertsEnabled(it) })
            }

            SettingsGroupTitle("КОНФИДЕНЦИАЛЬНОСТЬ И БЕЗОПАСНОСТЬ")
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Активные сеансы", style = MaterialTheme.typography.bodyLarge)
                Text("Открытые устройства и входы в аккаунт", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Всего сеансов: " + sessions.size, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                StatusBanner(sessionsError, isError = true)
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !sessionsLoading) { scope.launch { refreshSessions() } }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (sessionsLoading) CircularProgressIndicator(modifier = Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                    Text(if (sessionsLoading) "Обновление…" else "Обновить список", color = MaterialTheme.colorScheme.primary)
                }
                if (!sessionsLoading && sessionsError == null && sessions.isEmpty()) {
                    Text("Нет активных сеансов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                sessions.forEach { session ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                        Text(session.deviceInfo + if (session.current) " · текущее устройство" else "", style = MaterialTheme.typography.bodyMedium)
                        Text("Создана " + session.createdAt.take(10) + " · до " + session.expiresAt.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
                OutlinedButton(onClick = { showLogoutAllConfirm = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Завершить все сеансы")
                }
            }

            SettingsGroupTitle("ПОДДЕРЖКА")
            TelegramSettingRow("ⓘ", "О NeroGram", "Версия и информация", onClick = { onNavigate(AppRoute.About) })
            SectionCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Состояние сервера", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(serverHealth, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("●", color = if (serverHealth.startsWith("Подключено")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            serverHealth = "Проверка…"
                            serverHealth = ApiClient.health().fold(
                                onSuccess = { "Подключено · v" + it.version },
                                onFailure = { it.userMessage() },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Проверить соединение")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLogoutAllConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLogoutAllConfirm = false },
            title = { Text("Завершить все сеансы?") },
            text = { Text("Вы выйдете из NeroGram на всех устройствах, включая это. Потребуется войти снова.") },
            confirmButton = {
                Button(onClick = {
                    showLogoutAllConfirm = false
                    vm.logoutAll()
                }) { Text("Завершить") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showLogoutAllConfirm = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(
        title,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun TelegramSettingRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(42.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
    }
    HorizontalDivider(Modifier.padding(start = 62.dp))
}

/** Экран 19: Информация о приложении NEROGRAM и проверка обновлений APK. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    var releases by remember { mutableStateOf<List<ReleaseMetaDto>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ApiClient.releases().fold(
            onSuccess = { releases = it },
            onFailure = { error = it.userMessage() },
        )
    }

    Scaffold(topBar = { BlackgramTopBar("О приложении", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("NEROGRAM", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = GoldPrimary)
                Text("Версия приложения: ${BuildConfig.VERSION_NAME} (код ${BuildConfig.VERSION_CODE})")
                Text("Сервер: ${ApiClient.baseUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Самостоятельный мессенджер и цифровая экосистема: собственные аккаунты, виртуальные номера, NEROGRAM STARS, Premium, подарки, коллекции, Marketplace и боты.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard {
                Text("Официальные APK-релизы (NEROGRAM APK BOT)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                StatusBanner(error, isError = true)
                if (releases.isEmpty() && error == null) {
                    Text("История релизов пуста", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    releases.forEach { r ->
                        Text("v${r.versionName} (сборка ${r.versionCode}) · ${formatBytes(r.sizeBytes)}", fontWeight = FontWeight.SemiBold, color = GoldPrimary)
                        Text("SHA-256: ${r.sha256}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
