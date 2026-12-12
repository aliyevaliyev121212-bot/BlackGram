package app.blackgram.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.GiftItemDto
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Экран 9: Профиль пользователя NEROGRAM. */
@Composable
fun ProfileScreen(
    vm: SessionViewModel,
    user: UserDto,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(user.displayName) { mutableStateOf(user.displayName) }
    var username by remember(user.username) { mutableStateOf(user.username) }
    var bio by remember(user.bio) { mutableStateOf(user.bio) }
    var inventory by remember { mutableStateOf<List<GiftItemDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshUser()
        ApiClient.inventory().onSuccess { inventory = it }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true; status = null
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .mapCatching { f -> ApiClient.uploadAvatar(f.name, f.mime, f.bytes).getOrThrow() }
                    .fold(
                        onSuccess = { isError = false; status = "Аватар обновлён"; vm.refreshUser() },
                        onFailure = { isError = true; status = it.userMessage() },
                    )
                busy = false
            }
        }
    }

    Scaffold(topBar = { BlackgramTopBar("Профиль", onBack = onBack) }) { padding ->
        Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UserAvatar(user.displayName.ifBlank { user.username }, user.avatarUrl, user.premiumUntil != null, size = 104.dp)
            Text(user.displayName.ifBlank { user.username }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("@${user.username}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (user.bio.isNotBlank()) {
                Text(user.bio, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Text(
                (if (user.premiumUntil != null) "Premium" else "NeroGram") + " · ${user.role}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("В NeroGram с ${user.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(enabled = !busy, onClick = { avatarPicker.launch("image/*") }) {
                Text("Изменить фото профиля", color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Баланс Stars", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${user.stars} ★", style = MaterialTheme.typography.titleLarge, color = GoldPrimary, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("NEROGRAM Premium", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(user.premiumUntil?.let { "до ${it.take(10)}" } ?: "Не подключён", fontWeight = FontWeight.Medium)
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("НОМЕРА", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${user.numbers.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ПОДАРКИ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${inventory.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNavigate(AppRoute.Stars) }, modifier = Modifier.weight(1f)) { Text("Stars") }
                OutlinedButton(onClick = { onNavigate(AppRoute.Premium) }, modifier = Modifier.weight(1f)) { Text("Premium") }
                OutlinedButton(onClick = { onNavigate(AppRoute.Inventory) }, modifier = Modifier.weight(1f)) { Text("Подарки (${inventory.size})") }
            }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Виртуальные номера", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { onNavigate(AppRoute.NumberPicker) }) { Text("Управлять") }
            }
            if (user.numbers.isEmpty()) {
                Text("Номера пока не получены", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                user.numbers.forEach { Text(it, style = MaterialTheme.typography.titleMedium, color = GoldPrimary) }
            }
        }

        SectionCard {
            Text("Редактировать профиль", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(value = displayName, onValueChange = { displayName = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Отображаемое имя") })
            OutlinedTextField(value = username, onValueChange = { username = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Уникальный username") })
            OutlinedTextField(value = bio, onValueChange = { bio = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Описание профиля") }, maxLines = 3)
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true; status = null
                    scope.launch {
                        ApiClient.updateProfile(displayName, bio, username).fold(
                            onSuccess = { isError = false; status = "Профиль сохранён"; vm.refreshUser() },
                            onFailure = { isError = true; status = it.userMessage() },
                        )
                        busy = false
                    }
                },
            ) { Text("Сохранить изменения") }
        }

        StatusBanner(status, isError = isError)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onNavigate(AppRoute.Settings) }, modifier = Modifier.weight(1f)) { Text("Настройки") }
            OutlinedButton(onClick = { onNavigate(AppRoute.About) }, modifier = Modifier.weight(1f)) { Text("О приложении") }
        }
        HorizontalDivider()
        OutlinedButton(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
        }
    }
}
