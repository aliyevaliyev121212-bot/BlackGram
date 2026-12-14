package app.blackgram.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blackgram.R
import app.blackgram.net.ApiClient
import app.blackgram.net.VerifyCodeRequest
import app.blackgram.net.userMessage
import app.blackgram.session.SessionViewModel
import kotlinx.coroutines.launch

private data class PhoneCountry(val name: String, val dial: String, val flag: String)

private val phoneCountries = listOf(
    PhoneCountry("Азербайджан", "+994", "🇦🇿"),
    PhoneCountry("Россия", "+7", "🇷🇺"),
    PhoneCountry("Украина", "+380", "🇺🇦"),
    PhoneCountry("Турция", "+90", "🇹🇷"),
    PhoneCountry("США", "+1", "🇺🇸"),
    PhoneCountry("Германия", "+49", "🇩🇪"),
    PhoneCountry("Великобритания", "+44", "🇬🇧"),
)

private val NeroBlue = Color(0xFF229ED9)

/**
 * NeroGram onboarding: welcome -> phone number -> confirmation code.
 * The existing NeroGram API remains responsible for issuing and verifying codes.
 */
@Composable
fun AuthScreen(vm: SessionViewModel) {
    var page by rememberSaveable { mutableStateOf("welcome") }
    var isRegister by rememberSaveable { mutableStateOf(false) }
    var selectedCountry by rememberSaveable { mutableStateOf("Азербайджан") }
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var countryMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val country = phoneCountries.firstOrNull { it.name == selectedCountry } ?: phoneCountries.first()

    fun fullPhone(): String = country.dial + phone.filter(Char::isDigit)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (page == "welcome") {
            Spacer(Modifier.weight(1f))
            Image(
                painter = painterResource(R.drawable.nerogram_mascot),
                contentDescription = "NeroGram",
                modifier = Modifier.size(178.dp).clip(RoundedCornerShape(36.dp)),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(24.dp))
            Text("NEROGRAM", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = NeroBlue)
            Spacer(Modifier.height(12.dp))
            Text(
                "Общайтесь, находите друзей и собирайте коллекции.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { page = "phone" }) {
                Text("Продолжить на русском", color = NeroBlue, fontSize = 16.sp)
            }
            Button(
                onClick = { page = "phone" },
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeroBlue),
            ) {
                Text("Начать общение", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "‹",
                    modifier = Modifier.clickable {
                        error = null
                        info = null
                        page = if (page == "code") "phone" else "welcome"
                    }.padding(8.dp),
                    color = NeroBlue,
                    fontSize = 34.sp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when (page) {
                        "phone" -> "Номер телефона"
                        else -> "Код подтверждения"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.weight(0.55f))
            if (page == "phone") {
                Text(
                    "Проверьте код страны и введите свой номер телефона.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(34.dp))
                Box(Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { countryMenu = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(country.flag, fontSize = 21.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(country.name, modifier = Modifier.weight(1f), fontSize = 17.sp)
                            Text(country.dial, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("  ›", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 22.sp)
                        }
                    }
                    DropdownMenu(expanded = countryMenu, onDismissRequest = { countryMenu = false }) {
                        phoneCountries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text("${item.flag}  ${item.name}  ${item.dial}") },
                                onClick = { selectedCountry = item.name; countryMenu = false },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter(Char::isDigit).take(15); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Номер телефона") },
                    prefix = { Text(country.dial) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (isRegister) "Регистрация нового аккаунта" else "Вход в NeroGram",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { isRegister = !isRegister; error = null; info = null }) {
                    Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться", color = NeroBlue)
                }
            } else {
                Text(
                    "Мы отправили код подтверждения на номер",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(fullPhone(), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Spacer(Modifier.height(28.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Код из сообщения") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                )
                if (isRegister) {
                    Spacer(Modifier.height(18.dp))
                    Text("Настройка профиля", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(username, { username = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Имя пользователя") })
                    OutlinedTextField(displayName, { displayName = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Ваше имя") })
                    OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Придумайте пароль") }, visualTransformation = PasswordVisualTransformation())
                }
            }
            if (info != null) {
                Text(info!!, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            if (error != null) {
                Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Spacer(Modifier.weight(0.45f))
            Button(
                enabled = !busy && if (page == "phone") phone.filter(Char::isDigit).length >= 6 else code.length == 6 && (!isRegister || (username.isNotBlank() && password.length >= 8)),
                onClick = {
                    busy = true
                    error = null
                    info = null
                    scope.launch {
                        if (page == "phone") {
                            ApiClient.requestAuthCode(fullPhone(), if (isRegister) "REGISTER" else "LOGIN").fold(
                                onSuccess = {
                                    info = it
                                    page = "code"
                                },
                                onFailure = { error = it.userMessage() },
                            )
                        } else {
                            error = vm.verifyAuthCode(
                                VerifyCodeRequest(
                                    virtualNumber = fullPhone(),
                                    code = code,
                                    username = if (isRegister) username.trim() else null,
                                    password = if (isRegister) password else null,
                                    displayName = if (isRegister) displayName.trim() else null,
                                )
                            )
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeroBlue),
            ) {
                Text(
                    when {
                        busy -> "Подождите…"
                        page == "phone" -> "→"
                        isRegister -> "Создать аккаунт"
                        else -> "Продолжить"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
