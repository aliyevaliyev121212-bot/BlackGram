package app.blackgram.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.blackgram.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.blackgram.ui.theme.BgElevated
import app.blackgram.ui.theme.BgHairline
import app.blackgram.ui.theme.BgObsidian
import app.blackgram.ui.theme.BgSurface
import app.blackgram.ui.theme.CrimsonErr
import app.blackgram.ui.theme.EmeraldOk
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

class PickedUploadFile(val name: String, val mime: String, val bytes: ByteArray)

private const val MAX_CHAT_UPLOAD_BYTES = 25L * 1024 * 1024

suspend fun readPickedFile(context: Context, uri: Uri): PickedUploadFile = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    var name = "file"
    var reportedSize: Long? = null
    resolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) reportedSize = cursor.getLong(sizeIndex)
        }
    }
    require(reportedSize == null || reportedSize!! <= MAX_CHAT_UPLOAD_BYTES) {
        "Файл больше 25 МБ. Выберите файл меньшего размера."
    }
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_CHAT_UPLOAD_BYTES) {
                "Файл больше 25 МБ. Выберите файл меньшего размера."
            }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("Не удалось прочитать файл")
    PickedUploadFile(name, resolver.getType(uri) ?: "application/octet-stream", bytes)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlackgramTopBar(title: String, onBack: (() -> Unit)? = null, onMenu: (() -> Unit)? = null, showBrandIcon: Boolean = false, avatarName: String? = null, avatarUrl: String? = null, avatarPremium: Boolean = false, onAvatarClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (avatarName != null) {
            Box(Modifier.then(if (onAvatarClick != null) Modifier.clickable(onClick = onAvatarClick) else Modifier)) {
                UserAvatar(avatarName, avatarUrl, avatarPremium, size = 36.dp)
            }
        } else if (showBrandIcon) Image(painter = painterResource(R.drawable.nerogram_mascot), contentDescription = "NeroGram", modifier = Modifier.size(32.dp), contentScale = ContentScale.Fit); Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) } },
        navigationIcon = {
            when {
                onBack != null -> IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                onMenu != null -> IconButton(onClick = onMenu) {
                    Icon(Icons.Filled.Menu, contentDescription = "Открыть меню")
                }
            }
        },
        actions = { trailing() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primary, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White),
    )
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            content()
        }
    }
}

@Composable
fun UserAvatar(name: String, avatarUrl: String?, isPremium: Boolean, size: Dp = 44.dp) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B"
    Box(contentAlignment = Alignment.BottomEnd) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(if (isPremium) 2.dp else 1.dp, if (isPremium) GoldPrimary else MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    modifier = Modifier.size(size).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(initial, style = MaterialTheme.typography.titleMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
            }
        }
        if (isPremium) {
            Icon(
                Icons.Filled.Verified,
                contentDescription = "Premium",
                tint = GoldPrimary,
                modifier = Modifier.size(16.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
            )
        }
    }
}

@Composable
fun StatusBanner(text: String?, isError: Boolean = false) {
    if (text.isNullOrBlank()) return
    Text(
        text = text,
        color = if (isError) CrimsonErr else EmeraldOk,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isError) CrimsonErr.copy(alpha = 0.12f) else EmeraldOk.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

fun rarityColor(rarity: String): Color = when (rarity.uppercase()) {
    "LEGENDARY" -> Color(0xFFFFB800)
    "EPIC" -> Color(0xFFB36BFF)
    "RARE" -> Color(0xFF4CA6FF)
    "UNCOMMON" -> EmeraldOk
    else -> TextSecondary
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / 1048576.0)
    bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}
