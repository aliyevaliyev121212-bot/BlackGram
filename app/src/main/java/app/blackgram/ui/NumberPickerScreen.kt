package app.blackgram.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.RegionDto
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Экран выдачи внутренних номеров NEROGRAM. */
@Composable
fun NumberPickerScreen(vm: SessionViewModel, user: UserDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var regions by remember { mutableStateOf<List<RegionDto>>(emptyList()) }
    var selectedCode by remember { mutableStateOf<String?>(null) }
    var customSuffix by remember { mutableStateOf("") }
    var checkedNumber by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val selectedRegion = regions.firstOrNull { it.code == selectedCode }
    val alreadyHasRegion = selectedRegion?.let { region -> user.numbers.any { it.startsWith(region.code) } } == true

    LaunchedEffect(Unit) {
        ApiClient.regions().fold(
            onSuccess = {
                regions = it
                selectedCode = it.firstOrNull { r -> r.allowCustom }?.code ?: it.firstOrNull()?.code
            },
            onFailure = {
                isError = true
                status = it.userMessage()
            },
        )
    }

    Scaffold(topBar = { BlackgramTopBar("Виртуальные номера", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("Ваш номер NeroGram", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GoldPrimary)
                Text(
                    "Выберите доступный регион и получите внутренний номер аккаунта. Это не SIM-карта: обычные SMS и звонки на него не поступают.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                androidx.compose.material3.HorizontalDivider()
                Text("ВАШИ НОМЕРА", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("${user.numbers.size}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }

            if (regions.isNotEmpty()) {
                SectionCard {
                    Text("Доступные регионы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${regions.count { it.enabled }} из ${regions.size} регионов доступны для выдачи", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    regions.forEach { region ->
                        FilterChip(
                            selected = selectedCode == region.code,
                            onClick = {
                                selectedCode = region.code
                                customSuffix = ""
                                checkedNumber = null
                                available = null
                                status = null
                            },
                            label = { Text("${region.code} · ${region.title}") },
                            enabled = region.enabled,
                        )
                    }
                }
            }

            selectedRegion?.let { region ->
                SectionCard {
                    Text(region.code + " · " + region.title, style = MaterialTheme.typography.titleMedium, color = GoldPrimary)
                    Text(
                        if (region.priceStars == 0L) "Бесплатно" else "Стоимость: ${region.priceStars} STARS",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (alreadyHasRegion) {
                        Text("У вас уже есть номер этого региона.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (region.allowCustom) {
                        OutlinedTextField(
                            value = customSuffix,
                            onValueChange = {
                                customSuffix = it.filter(Char::isDigit).take(region.maxDigits)
                                checkedNumber = null
                                available = null
                                status = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Ваши цифры (${region.minDigits}–${region.maxDigits})") },
                            prefix = { Text(region.code) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        OutlinedButton(
                            enabled = !busy && customSuffix.length in region.minDigits..region.maxDigits,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                busy = true
                                status = null
                                scope.launch {
                                    ApiClient.checkNumber(region.code, customSuffix).fold(
                                        onSuccess = {
                                            checkedNumber = it.number
                                            available = it.available
                                            isError = !it.available
                                            status = it.reason ?: if (it.available) "Номер свободен" else "Номер занят"
                                        },
                                        onFailure = {
                                            isError = true
                                            status = it.userMessage()
                                        },
                                    )
                                    busy = false
                                }
                            },
                        ) { Text(if (busy) "Проверяем…" else "Проверить номер") }
                        checkedNumber?.let { Text("Номер: $it", color = GoldPrimary, fontWeight = FontWeight.SemiBold) }
                    } else {
                        Text("Номер будет подобран автоматически.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (user.stars < region.priceStars) {
                        Text("Недостаточно STARS для покупки.", color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        enabled = !busy && !alreadyHasRegion && user.stars >= region.priceStars &&
                            (!region.allowCustom || available == true),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true
                            status = null
                            scope.launch {
                                ApiClient.claimNumber(
                                    region = region.code,
                                    customNumber = if (region.allowCustom) checkedNumber else null,
                                ).fold(
                                    onSuccess = { number ->
                                        isError = false
                                        status = "Номер $number закреплён за вашим аккаунтом"
                                        customSuffix = ""
                                        checkedNumber = null
                                        available = null
                                        vm.refreshUser()
                                    },
                                    onFailure = {
                                        isError = true
                                        status = it.userMessage()
                                    },
                                )
                                busy = false
                            }
                        },
                    ) { Text(if (busy) "Подождите…" else if (region.priceStars == 0L) "Получить номер" else "Купить за ${region.priceStars} STARS") }
                }
            }

            status?.let { SectionCard { StatusBanner(it, isError = isError) } }

            if (user.numbers.isNotEmpty()) {
                SectionCard {
                    Text("Ваши номера", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    user.numbers.forEach { number ->
                        Text(number, style = MaterialTheme.typography.titleLarge, color = GoldPrimary)
                    }
                }
            }
        }
    }
}
