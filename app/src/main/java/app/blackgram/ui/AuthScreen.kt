package app.blackgram.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.blackgram.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.VerifyCodeRequest
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Экран 2 (Регистрация) и Экран 3 (Авторизация):
 * - Классический вход / регистрация с бесплатным виртуальным номером (+1, +52, +222)
 * - Собственная авторизация боте NeroGram (виртуальный номер + одноразовый код NEROGRAM)
 * - Начисление приветственного бонуса 1000 STARS при первой регистрации.
 */
@Composable
fun AuthScreen(vm: SessionViewModel) {
    var modeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Авторизация, 1 = Регистрация
    var useAuthBot by rememberSaveable { mutableStateOf(true) }

    var login by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf<String?>("+1") }

    // боте NeroGram одноразовый код
    var virtualNumber by rememberSaveable { mutableStateOf("") }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var codeRequested by rememberSaveable { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { vm.loadRegions() }
    val freeRegions = vm.regions.filter { it.priceStars == 0L }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(
                painter = painterResource(R.drawable.nerogram_mascot),
                contentDescription = "Логотип NeroGram",
                modifier = Modifier.size(76.dp),
                contentScale = ContentScale.Fit,
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("NEROGRAM", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = GoldPrimary)
                Text("Мессенджер и цифровая экосистема", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        TabRow(selectedTabIndex = modeTab) {
            Tab(selected = modeTab == 0, onClick = { modeTab = 0; error = null; info = null }, text = { Text("Авторизация") })
            Tab(selected = modeTab == 1, onClick = { modeTab = 1; error = null; info = null }, text = { Text("Регистрация") })
        }

        SectionCard {
            Text("🏴‍☠️ +888 Анонимный", style = MaterialTheme.typography.titleMedium, color = GoldPrimary)
            Text("Скоро в NEROGRAM", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (modeTab == 1) {
            SectionCard {
                Text("Приветственный бонус: 1000 STARS", style = MaterialTheme.typography.titleSmall, color = GoldPrimary)
                Text(
                    "Начисляется сервером один раз при создании нового аккаунта. Повторный вход или переустановка бонус не дублируют.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!useAuthBot) {
            OutlinedTextField(
                value = login,
                onValueChange = { login = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (modeTab == 1) "Уникальный username (a-z, 0-9, _)" else "Username или виртуальный номер +…") },
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Пароль (от 8 символов)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            if (modeTab == 1 && freeRegions.isNotEmpty()) {
                Text("Бесплатный виртуальный номер", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    freeRegions.forEach { r ->
                        FilterChip(selected = region == r.code, onClick = { region = r.code }, label = { Text(r.code) })
                    }
                    FilterChip(selected = region == null, onClick = { region = null }, label = { Text("Позже") })
                }
                Text("Платный номер +888 можно выбрать и купить после входа в разделе «Номера».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusBanner(info, isError = false)
            StatusBanner(error, isError = true)
            Button(
                enabled = !busy && login.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        error = if (modeTab == 1) vm.register(login, password, region) else vm.login(login, password)
                        busy = false
                    }
                },
            ) { Text(if (busy) "Подождите…" else if (modeTab == 1) "Создать аккаунт (+1000 STARS)" else "Войти") }
        } else {
            Text(
                if (modeTab == 1) "Создать аккаунт" else "Войти в NeroGram",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                if (modeTab == 1) "Введите номер NeroGram. Мы отправим код подтверждения." else "Введите номер телефона, привязанный к аккаунту NeroGram.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = virtualNumber,
                onValueChange = { virtualNumber = it; codeRequested = false },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Номер телефона") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            OutlinedButton(
                enabled = !busy && virtualNumber.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true; error = null; info = null
                    scope.launch {
                        val purpose = if (modeTab == 1) "REGISTER" else "LOGIN"
                        ApiClient.requestAuthCode(virtualNumber.trim(), purpose).fold(
                            onSuccess = { info = it; codeRequested = true },
                            onFailure = { error = it.userMessage() },
                        )
                        busy = false
                    }
                },
            ) { Text(if (busy) "Подождите…" else if (codeRequested) "Отправить код повторно" else "Продолжить") }

            OutlinedTextField(
                value = otpCode,
                onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Код из сообщения") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (modeTab == 1 && codeRequested) {
                Text("Настройка профиля", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = login,
                    onValueChange = { login = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Имя пользователя") },
                    supportingText = { Text("Латинские буквы, цифры и _") },
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ваше имя (необязательно)") },
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Придумайте пароль") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            StatusBanner(info, isError = false)
            StatusBanner(error, isError = true)
            Button(
                enabled = !busy && codeRequested && virtualNumber.isNotBlank() && otpCode.length == 6 && (modeTab == 0 || (login.isNotBlank() && password.length >= 8)),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        val req = VerifyCodeRequest(
                            virtualNumber = virtualNumber.trim(),
                            code = otpCode,
                            username = if (modeTab == 1) login.trim() else null,
                            password = if (modeTab == 1) password else null,
                            displayName = if (modeTab == 1) displayName.trim() else null,
                        )
                        error = vm.verifyAuthCode(req)
                        busy = false
                    }
                },
            ) { Text(if (busy) "Проверка…" else if (modeTab == 1) "Подтвердить и создать аккаунт" else "Войти по коду") }
        }

        TextButton(onClick = { modeTab = if (modeTab == 0) 1 else 0; error = null; info = null }) {
            Text(if (modeTab == 1) "Уже есть аккаунт? Авторизация" else "Нет аккаунта? Регистрация (+1000 STARS)")
        }
    }
}
