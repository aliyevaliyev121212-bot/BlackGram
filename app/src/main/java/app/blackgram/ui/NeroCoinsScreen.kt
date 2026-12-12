package app.blackgram.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.NeroCoinEntryDto
import app.blackgram.net.userMessage
import app.blackgram.ui.theme.CrimsonErr
import app.blackgram.ui.theme.EmeraldOk
import app.blackgram.ui.theme.GoldPrimary
import kotlinx.coroutines.launch

@Composable
fun NeroCoinsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var balance by remember { mutableLongStateOf(0L) }
    var ledger by remember { mutableStateOf<List<NeroCoinEntryDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    suspend fun reload() {
        ApiClient.neroWallet().onSuccess { balance = it.balance }.onFailure { error = true; status = it.userMessage() }
        ApiClient.neroCoinLedger().onSuccess { ledger = it }.onFailure { error = true; status = it.userMessage() }
    }
    LaunchedEffect(Unit) { reload() }
    Scaffold(topBar = { BlackgramTopBar("NEROGRAM COINS", onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard {
                Text("Мой баланс", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$balance NeroGram Coins", style = MaterialTheme.typography.headlineMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                Text("Внутренняя валюта NeroGram. Не является Telegram Stars и не конвертируется в них.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(enabled = !busy, onClick = { busy = true; scope.launch { reload(); busy = false } }, modifier = Modifier.fillMaxWidth()) { Text("Обновить баланс") }
            }
            StatusBanner(status, isError = error)
            SectionCard {
                Text("История операций", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (ledger.isEmpty()) Text("Операций пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                ledger.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.reason, style = MaterialTheme.typography.bodyMedium)
                            Text(entry.createdAt.take(19).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text((if (entry.delta >= 0) "+" else "") + entry.delta, color = if (entry.delta >= 0) EmeraldOk else CrimsonErr, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
