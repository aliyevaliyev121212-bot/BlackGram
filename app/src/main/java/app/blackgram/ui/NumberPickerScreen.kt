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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.CheckNumberResponse
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Экран 4: Выбор виртуального номера BLACKGRAM.
 * Бесплатные регионы (+1, +52, +222) выдаются автоматически из пула;
 * платный регион (+888) позволяет выбрать собственный номер разной длины с проверкой доступности и атомарным списанием Stars.
 */
@Composable
fun NumberPickerScreen(vm: SessionViewModel, user: UserDto, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var custom888 by remember { mutableStateOf("") }
    var checkResult by remember { mutableStateOf<CheckNumberResponse?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadRegions(); vm.refreshUser() }

    val ownedRegions = user.numbers.mapNotNull { n -> vm.regions.firstOrNull { n.startsWith(it.code) }?.code }.toSet()

    Scaffold(topBar = { BlackgramTopBar("Виртуальные номера", onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("Внутренние номера BLACKGRAM", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Это внутренние идентификаторы платформы для входа и поиска. Приём обычных SMS и телефонных звонков не поддерживается.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text("Ваш баланс: ${user.stars} STARS", color = GoldPrimary, fontWeight = FontWeight.SemiBold)
            }

            if (user.numbers.isNotEmpty()) {
                SectionCard {
                    Text("Ваши номера", style = MaterialTheme.typography.titleSmall)
                    user.numbers.forEach { n ->
                        Text(n, style = MaterialTheme.typography.titleMedium, color = GoldPrimary)
                    }
                }
            }

            vm.regions.forEach { r ->
                val alreadyOwned = r.code in ownedRegions
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${r.code}  ·  ${r.title}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (r.priceStars == 0L) "Бесплатно · автоподбор из пула (${r.minDigits} цифр)"
                                else "${r.priceStars} STARS · длина ${r.minDigits}–${r.maxDigits} цифр",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        if (alreadyOwned) {
                            Text("Получен", color = GoldPrimary, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (!alreadyOwned && r.allowCustom) {
                        OutlinedTextField(
                            value = custom888,
                            onValueChange = { custom888 = it.filter(Char::isDigit).take(r.maxDigits); checkResult = null },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Выберите цифры после ${r.code} (например 1488, 123456, 77777777)") },
                            prefix = { Text("${r.code} ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        checkResult?.let { chk ->
                            StatusBanner(
                                text = if (chk.available) "${chk.number} свободен · Цена: ${chk.priceStars} STARS" else "${chk.number}: ${chk.reason ?: "занят"}",
                                isError = !chk.available,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy && custom888.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    busy = true; status = null
                                    scope.launch {
                                        ApiClient.checkNumber(r.code, custom888).fold(
                                            onSuccess = { checkResult = it },
                                            onFailure = { isError = true; status = it.userMessage() },
                                        )
                                        busy = false
                                    }
                                },
                            ) { Text("Проверить") }

                            Button(
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    busy = true; status = null
                                    scope.launch {
                                        ApiClient.claimNumber(r.code, custom888.takeIf { it.isNotBlank() }).fold(
                                            onSuccess = {
                                                isError = false
                                                status = "Номер $it закреплён за вашим аккаунтом"
                                                custom888 = ""
                                                checkResult = null
                                                vm.refreshUser()
                                            },
                                            onFailure = { isError = true; status = it.userMessage() },
                                        )
                                        busy = false
                                    }
                                },
                            ) { Text("Купить за ${r.priceStars} ★") }
                        }
                    } else if (!alreadyOwned) {
                        Button(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                busy = true; status = null
                                scope.launch {
                                    ApiClient.claimNumber(r.code).fold(
                                        onSuccess = {
                                            isError = false
                                            status = "Выдан виртуальный номер: $it"
                                            vm.refreshUser()
                                        },
                                        onFailure = { isError = true; status = it.userMessage() },
                                    )
                                    busy = false
                                }
                            },
                        ) { Text("Получить ${r.code} бесплатно") }
                    }
                }
            }

            StatusBanner(status, isError = isError)
        }
    }
}
