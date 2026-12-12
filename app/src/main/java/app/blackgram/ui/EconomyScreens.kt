package app.blackgram.ui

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.PremiumHistoryDto
import app.blackgram.net.PremiumPlanDto
import app.blackgram.net.StarLedgerDto
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.CrimsonErr
import app.blackgram.ui.theme.EmeraldOk
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.UUID

/** Экран 10: NEROGRAM STARS — баланс, переводы и история транзакций. */
@Composable
fun StarsScreen(vm: SessionViewModel, user: UserDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ledger by remember { mutableStateOf<List<StarLedgerDto>>(emptyList()) }
    var recipient by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        vm.refreshUser()
        ApiClient.starsLedger().onSuccess { ledger = it }
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(topBar = { BlackgramTopBar("NEROGRAM STARS", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("Текущий баланс", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${user.stars} STARS", style = MaterialTheme.typography.headlineMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "Внутренняя валюта NEROGRAM. Все операции проверяются сервером в атомарных транзакциях PostgreSQL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard {
                Text("Перевод пользователю", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Username или виртуальный номер") },
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter(Char::isDigit) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Количество STARS") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Комментарий (необязательно)") },
                )
                StatusBanner(status, isError = isError)
                Button(
                    enabled = !busy && recipient.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true; status = null
                        val idem = UUID.randomUUID().toString()
                        scope.launch {
                            ApiClient.transferStars(recipient.trim(), amount.toLong(), note.trim(), idem).fold(
                                onSuccess = {
                                    isError = false
                                    status = it
                                    recipient = ""
                                    amount = ""
                                    note = ""
                                    reload()
                                },
                                onFailure = { isError = true; status = it.userMessage() },
                            )
                            busy = false
                        }
                    },
                ) { Text("Перевести STARS") }
            }

            SectionCard {
                Text("История транзакций", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (ledger.isEmpty()) {
                    Text("Операций пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ledger.forEach { entry ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.reason, style = MaterialTheme.typography.bodyMedium)
                                Text(entry.createdAt.take(19).replace('T', ' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = (if (entry.delta >= 0) "+" else "") + "${entry.delta} ★",
                                color = if (entry.delta >= 0) EmeraldOk else CrimsonErr,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** Экран 11: NEROGRAM Premium — покупка, преимущества, срок действия и история подписок. */
@Composable
fun PremiumScreen(vm: SessionViewModel, user: UserDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<PremiumPlanDto?>(null) }
    var history by remember { mutableStateOf<List<PremiumHistoryDto>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        vm.refreshUser()
        ApiClient.premiumPlan().onSuccess { plan = it }
        ApiClient.premiumHistory().onSuccess { history = it }
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(topBar = { BlackgramTopBar("NEROGRAM Premium", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("NEROGRAM PREMIUM", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (user.premiumUntil != null) "Активна до ${user.premiumUntil.take(10)}" else "Не активна",
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (user.premiumUntil != null) GoldPrimary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Баланс: ${user.stars} STARS", color = GoldPrimary)
                    }
                    Text("✦", style = MaterialTheme.typography.headlineLarge, color = GoldPrimary)
                }
            }

            plan?.let { p ->
                SectionCard {
                    Text("Преимущества NEROGRAM Premium", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    p.benefits.forEach { b ->
                        Text("• $b", style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider()
                    Text("Стоимость: ${p.priceStars} STARS за ${p.durationDays} дней", color = GoldPrimary, fontWeight = FontWeight.SemiBold)
                    StatusBanner(status, isError = isError)
                    Button(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true; status = null
                            scope.launch {
                                ApiClient.buyPremium().fold(
                                    onSuccess = { isError = false; status = it; reload() },
                                    onFailure = { isError = true; status = it.userMessage() },
                                )
                                busy = false
                            }
                        },
                    ) { Text(if (user.premiumUntil != null) "Продлить за ${p.priceStars} ★" else "Активировать за ${p.priceStars} ★") }
                }
            }

            SectionCard {
                Text("История подписок", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (history.isEmpty()) {
                    Text("Подписок пока не было", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.forEach { h ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${h.days} дн. · ${h.source}", fontWeight = FontWeight.Medium)
                                Text("до ${h.expiresAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (h.priceStars > 0) "${h.priceStars} ★" else "OWNER", color = GoldPrimary)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
