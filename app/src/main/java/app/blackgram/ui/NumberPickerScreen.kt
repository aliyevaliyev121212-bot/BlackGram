package app.blackgram.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.blackgram.net.UserDto
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary

/** Экран виртуальных номеров BLACKGRAM. */
@Composable
fun NumberPickerScreen(vm: app.blackgram.session.SessionViewModel, user: UserDto, onBack: () -> Unit) {
    Scaffold(topBar = { BlackgramTopBar("Виртуальные номера", onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("🏴‍☠️  +888 Анонимный", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = GoldPrimary)
                Text("Скоро в BLACKGRAM", style = MaterialTheme.typography.titleMedium, color = GoldPrimary)
                Text(
                    "Готовим запуск анонимных номеров. Вы сможете выбрать собственные цифры и закрепить +888 за своим аккаунтом. Пока выдача ещё закрыта.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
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
