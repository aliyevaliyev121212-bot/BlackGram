package app.blackgram.ui

import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import android.webkit.MimeTypeMap
import java.io.File
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.blackgram.net.ApiClient
import app.blackgram.net.ChatDto
import app.blackgram.net.ChatPartnerDto
import app.blackgram.net.GiftItemDto
import app.blackgram.net.MessageDto
import app.blackgram.net.PublicUserDto
import app.blackgram.net.SendMessageRequest
import app.blackgram.net.UserDto
import app.blackgram.net.userMessage
import app.blackgram.ui.theme.GoldPrimary
import app.blackgram.ui.theme.TextSecondary
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Экран 6: Список чатов NEROGRAM с WebSocket-обновлением в реальном времени. */
@Composable
fun ChatsScreen(
    onOpenChat: (Long, String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    compactMode: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<ChatDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var unreadOnly by remember { mutableStateOf(false) }
    var typingPartners by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var createGroupOpen by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var groupUsernames by remember { mutableStateOf("") }
    var creatingGroup by remember { mutableStateOf(false) }

    suspend fun load() {
        loading = true
        ApiClient.chats().fold(
            onSuccess = { chats = it; error = null },
            onFailure = { error = it.userMessage() },
        )
        loading = false
    }

    LaunchedEffect(Unit) { load() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            load()
        }
    }
    LaunchedEffect(Unit) {
        ApiClient.wsEvents.collect { ev ->
            when (ev.type) {
                "message", "status" -> load()
                "typing" -> {
                    val id = ev.userId ?: return@collect
                    typingPartners = typingPartners + id
                    scope.launch {
                        delay(2_000)
                        typingPartners = typingPartners - id
                    }
                }
                "presence" -> {
                    val id = ev.userId ?: return@collect
                    val online = ev.isOnline ?: false
                    chats = chats.map { chat ->
                        if (chat.partner.id == id) chat.copy(partner = chat.partner.copy(isOnline = online)) else chat
                    }
                }
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenSearch, containerColor = GoldPrimary) {
                Text("✎", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            }
        },
        topBar = {
            BlackgramTopBar(
                title = "NeroGram",
                onMenu = onOpenMenu,
                showBrandIcon = true,
                trailing = {
                    IconButton(onClick = { searchOpen = !searchOpen; searchQuery = "" }) {
                        Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, contentDescription = "Поиск по чатам")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().background(Color.White).padding(padding)) {
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    singleLine = true,
                    placeholder = { Text("Поиск по имени, username или последнему сообщению") },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Очистить поиск")
                            }
                        }
                    },
                )
            }
            Row(
                Modifier.fillMaxWidth().background(Color.White).padding(start = 16.dp, top = 8.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.clickable { unreadOnly = false }.padding(vertical = 5.dp)) {
                    Text("Все чаты", color = if (!unreadOnly) GoldPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (!unreadOnly) FontWeight.SemiBold else FontWeight.Normal)
                    if (!unreadOnly) HorizontalDivider(color = GoldPrimary, thickness = 2.dp)
                }
                Column(Modifier.clickable { unreadOnly = true }.padding(vertical = 5.dp)) {
                    Text("Непрочитанные (" + chats.count { it.unreadCount > 0 } + ")", color = if (unreadOnly) GoldPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (unreadOnly) FontWeight.SemiBold else FontWeight.Normal)
                    if (unreadOnly) HorizontalDivider(color = GoldPrimary, thickness = 2.dp)
                }
                TextButton(onClick = { createGroupOpen = true }) { Text("Создать группу") }
            }
            StatusBanner(error, isError = true)
            if (error != null && chats.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Не удалось загрузить чаты", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { scope.launch { load() } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Повторить")
                    }
                }
            }
            val visibleChats = chats.filter { chat ->
                val partner = chat.partner
                val needle = searchQuery.trim().removePrefix("@")
                (!unreadOnly || chat.unreadCount > 0) && (
                    needle.isBlank() ||
                    partner.displayName.contains(needle, ignoreCase = true) ||
                    partner.username.contains(needle, ignoreCase = true) ||
                    (chat.lastMessage?.body?.contains(needle, ignoreCase = true) == true)
                )
            }
            if (loading && chats.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (chats.isEmpty() && error == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("У вас пока нет диалогов", style = MaterialTheme.typography.titleMedium)
                        Text("Найдите пользователя по @username или виртуальному номеру", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = onOpenSearch) { Text("Найти собеседника") }
                    }
                }
            } else if (visibleChats.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            if (searchQuery.isNotBlank()) "Ничего не найдено" else "Нет непрочитанных чатов",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (searchQuery.isNotBlank()) "Попробуйте изменить запрос" else "Все диалоги уже прочитаны",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = {
                            searchQuery = ""
                            unreadOnly = false
                        }) { Text("Показать все чаты") }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    items(visibleChats, key = { it.id }) { chat ->
                        val title = chat.partner.displayName.ifBlank { chat.partner.username }
                        Column {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenChat(chat.id, title) }
                                    .padding(horizontal = 16.dp, vertical = if (compactMode) 5.dp else 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(13.dp),
                            ) {
                                Box {
                                    UserAvatar(title, chat.partner.avatarUrl, chat.partner.premiumUntil != null, size = if (compactMode) 44.dp else 56.dp)
                                    if (chat.partner.isOnline) {
                                        Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(RoundedCornerShape(50)).background(Color(0xFF35C759)))
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            chat.lastMessage?.createdAt?.drop(11)?.take(5) ?: "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        val preview = if (chat.partner.id in typingPartners) "печатает…" else chat.lastMessage?.let { m ->
                                            when {
                                                m.body.isNotBlank() -> m.body
                                                m.attachmentType != "NONE" -> "[${m.attachmentType}]"
                                                else -> "Сообщение"
                                            }
                                        } ?: "Начните переписку"
                                        Text(preview, style = MaterialTheme.typography.bodySmall, color = if (chat.partner.id in typingPartners) GoldPrimary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                                        if (chat.unreadCount > 0) {
                                            Box(
                                                Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(GoldPrimary).padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text("${chat.unreadCount}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outline, thickness = 0.6.dp)
                        }
                    }
                    if (visibleChats.isEmpty()) {
                        item { Text(if (unreadOnly) "Нет непрочитанных чатов" else "Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp)) }
                    }
                }
            }
        }
    }
    if (createGroupOpen) {
        AlertDialog(
            onDismissRequest = { if (!creatingGroup) createGroupOpen = false },
            title = { Text("Новая группа") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = groupTitle, onValueChange = { groupTitle = it.take(64) }, label = { Text("Название группы") }, singleLine = true)
                    OutlinedTextField(value = groupUsernames, onValueChange = { groupUsernames = it }, label = { Text("Участники: username через запятую") }, placeholder = { Text("@user1, @user2") })
                    Text("Укажи минимум одного участника кроме себя.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            },
            confirmButton = {
                TextButton(enabled = !creatingGroup && groupTitle.isNotBlank() && groupUsernames.isNotBlank(), onClick = {
                    val names = groupUsernames.split(",").map { it.trim().removePrefix("@") }.filter { it.isNotBlank() }.distinct()
                    creatingGroup = true
                    scope.launch {
                        ApiClient.createGroup(groupTitle.trim(), names).fold(
                            onSuccess = { created ->
                                val createdTitle = created.title ?: groupTitle
                                createGroupOpen = false
                                groupTitle = ""
                                groupUsernames = ""
                                load()
                                onOpenChat(created.id, createdTitle)
                            },
                            onFailure = { error = it.userMessage() },
                        )
                        creatingGroup = false
                    }
                }) { Text(if (creatingGroup) "Создание…" else "Создать") }
            },
            dismissButton = { TextButton(onClick = { createGroupOpen = false }) { Text("Отмена") } },
        )
    }
}

/** Экран 7: Переписка (текст, фото, видео, документы, подарки, статусы SENT/DELIVERED/READ). */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ChatDetailScreen(
    chatId: Long,
    title: String,
    currentUser: UserDto,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var loadingMessages by remember { mutableStateOf(true) }
    var chatPartner by remember { mutableStateOf<ChatPartnerDto?>(null) }
    var partnerProfile by remember { mutableStateOf<PublicUserDto?>(null) }
    var expandedPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var loadingPartnerProfile by remember { mutableStateOf(false) }
    var hasOlderMessages by remember { mutableStateOf(false) }
    var loadingOlderMessages by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var uploadingFileName by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var showGiftDialog by remember { mutableStateOf(false) }
    var inventoryLoading by remember { mutableStateOf(false) }
    var myInventory by remember { mutableStateOf<List<GiftItemDto>>(emptyList()) }
    var shouldAutoScroll by remember { mutableStateOf(true) }
    var partnerTyping by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<MessageDto?>(null) }
    var replyToMessage by remember { mutableStateOf<MessageDto?>(null) }
    var editingMessage by remember { mutableStateOf<MessageDto?>(null) }

    suspend fun loadMessages() {
        loadingMessages = true
        error = null
        ApiClient.chatMessages(chatId).fold(
            onSuccess = {
                messages = it
                hasOlderMessages = it.size >= 100
                ApiClient.markChatRead(chatId)
            },
            onFailure = { error = it.userMessage() },
        )
        loadingMessages = false
    }

    fun loadOlderMessages() {
        val firstId = messages.firstOrNull()?.id ?: return
        if (loadingOlderMessages || !hasOlderMessages) return
        loadingOlderMessages = true
        error = null
        scope.launch {
            ApiClient.chatMessages(chatId, beforeId = firstId).fold(
                onSuccess = { older ->
                    val knownIds = messages.mapTo(mutableSetOf()) { it.id }
                    val uniqueOlder = older.filter { it.id !in knownIds }
                    messages = uniqueOlder + messages
                    hasOlderMessages = older.size >= 100
                    if (uniqueOlder.isNotEmpty()) {
                        listState.requestScrollToItem(listState.firstVisibleItemIndex + uniqueOlder.size, listState.firstVisibleItemScrollOffset)
                    }
                },
                onFailure = { error = it.userMessage() },
            )
            loadingOlderMessages = false
        }
    }

    LaunchedEffect(chatId) {
        loadMessages()
        ApiClient.chats().onSuccess { list -> chatPartner = list.firstOrNull { it.id == chatId }?.partner }
    }

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (shouldAutoScroll && messages.isNotEmpty()) {
            val lastIndex = listState.layoutInfo.totalItemsCount - 1
            if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
        }
        shouldAutoScroll = false
    }

    LaunchedEffect(text, chatId) {
        if (text.isNotBlank()) {
            delay(450)
            runCatching { ApiClient.sendTyping(chatId) }
        }
    }

    LaunchedEffect(chatId) {
        ApiClient.wsEvents.collect { ev ->
            if (ev.type == "presence") {
                val id = ev.userId
                if (id != null && chatPartner?.id == id) chatPartner = chatPartner?.copy(isOnline = ev.isOnline ?: false)
                return@collect
            }
            if (ev.chatId != chatId) return@collect
            when (ev.type) {
                "message" -> {
                    val m = ev.message ?: return@collect
                    val existingIndex = messages.indexOfFirst { it.id == m.id }
                    if (existingIndex >= 0) {
                        messages = messages.map { if (it.id == m.id) m else it }
                    } else {
                        val layout = listState.layoutInfo
                        val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                        shouldAutoScroll = layout.totalItemsCount == 0 || lastVisible >= layout.totalItemsCount - 2
                        messages = messages + m
                        if (m.senderId != currentUser.id) {
                            scope.launch { ApiClient.markChatRead(chatId) }
                        }
                    }
                }
                "status" -> {
                    val ids = ev.messageIds?.toSet() ?: emptySet()
                    val st = ev.status ?: return@collect
                    messages = messages.map { if (it.id in ids) it.copy(status = st) else it }
                }
                "typing" -> {
                    if (ev.userId != null && ev.userId != currentUser.id) {
                        partnerTyping = true
                        scope.launch {
                            delay(1_800)
                            partnerTyping = false
                        }
                    }
                }
            }
        }
    }

    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !uploading && !sending) {
            val messageBody = text.trim()
            uploading = true
            uploadingFileName = "Подготовка файла…"
            error = null
            scope.launch {
                runCatching { readPickedFile(context, uri) }
                    .onSuccess { uploadingFileName = it.name }
                    .mapCatching { f -> ApiClient.uploadChatMedia(chatId, f.name, f.mime, f.bytes).getOrThrow() to f.name }
                    .mapCatching { (up, origName) ->
                        ApiClient.sendMessage(
                            chatId,
                            SendMessageRequest(
                                body = messageBody,
                                clientMsgId = UUID.randomUUID().toString(),
                                attachmentFile = up.name,
                                attachmentType = up.attachmentType,
                                attachmentName = origName,
                                attachmentSize = up.size,
                            ),
                        ).getOrThrow()
                    }
                    .fold(
                        onSuccess = { msg ->
                            shouldAutoScroll = true
                            if (text.trim() == messageBody) text = ""
                            if (messages.none { it.id == msg.id }) messages = messages + msg
                        },
                        onFailure = { error = it.userMessage() },
                    )
                uploadingFileName = null
                uploading = false
            }
        }
    }

    fun sendText() {
        val payload = text.trim()
        if (payload.isBlank() || sending || uploading) return
        sending = true
        error = null
        scope.launch {
            val editing = editingMessage
            val result = if (editing != null) {
                ApiClient.editMessage(chatId, editing.id, payload)
            } else {
                ApiClient.sendMessage(
                    chatId,
                    SendMessageRequest(
                        body = payload,
                        clientMsgId = UUID.randomUUID().toString(),
                        replyToMessageId = replyToMessage?.id,
                    ),
                )
            }
            result.fold(
                onSuccess = { msg ->
                    shouldAutoScroll = true
                    messages = if (editing != null) messages.map { if (it.id == msg.id) msg else it }
                    else if (messages.none { it.id == msg.id }) messages + msg else messages
                    if (text.trim() == payload) text = ""
                    editingMessage = null
                    replyToMessage = null
                },
                onFailure = {
                    error = it.userMessage()
                    if (text.isBlank()) text = payload
                },
            )
            sending = false
        }
    }

    Scaffold(
        topBar = {
            BlackgramTopBar(
                title = if (chatPartner?.isOnline == true) "$title · в сети" else title,
                onBack = onBack,
                avatarName = chatPartner?.displayName?.ifBlank { chatPartner?.username ?: title } ?: title,
                avatarUrl = chatPartner?.avatarUrl,
                avatarPremium = chatPartner?.premiumUntil != null,
                onAvatarClick = {
                    val partnerId = chatPartner?.id
                    if (partnerId != null && !loadingPartnerProfile) {
                        loadingPartnerProfile = true
                        scope.launch {
                            ApiClient.getPublicUser(partnerId).fold(
                                onSuccess = { partnerProfile = it },
                                onFailure = { error = it.userMessage() },
                            )
                            loadingPartnerProfile = false
                        }
                    }
                },
                trailing = {
                    IconButton(
                        enabled = !inventoryLoading && !sending,
                        onClick = {
                            if (!inventoryLoading && !sending) {
                                inventoryLoading = true
                                error = null
                                scope.launch {
                                    ApiClient.inventory().fold(
                                        onSuccess = {
                                            myInventory = it
                                            showGiftDialog = true
                                        },
                                        onFailure = { error = it.userMessage() },
                                    )
                                    inventoryLoading = false
                                }
                            }
                        },
                    ) {
                        if (inventoryLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.CardGiftcard, contentDescription = "Отправить подарок", tint = Color.White)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().background(Color(0xFFE6EBF0)).padding(padding).imePadding()) {
            if (partnerTyping) {
                Text(
                    "печатает…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 3.dp, bottom = 5.dp),
                )
            }
            StatusBanner(error, isError = true)
            if (loadingMessages && messages.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (error != null && messages.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Не удалось загрузить сообщения", style = MaterialTheme.typography.titleSmall)
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { scope.launch { loadMessages() } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Повторить")
                    }
                }
            } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (messages.isEmpty() && !loadingMessages && error == null) {
                    item(key = "empty_chat") {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 72.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("✉", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Пока нет сообщений", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Напишите первое сообщение, чтобы начать общение",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                if (hasOlderMessages) {
                    item(key = "load_older_messages") {
                        TextButton(
                            onClick = { loadOlderMessages() },
                            enabled = !loadingOlderMessages,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (loadingOlderMessages) "Загрузка…" else "Загрузить предыдущие сообщения")
                        }
                    }
                }
                itemsIndexed(messages, key = { _, message -> message.id }) { index, m ->
                    val messageDate = m.createdAt.take(10)
                    val previousDate = messages.getOrNull(index - 1)?.createdAt?.take(10)
                    if (index == 0 || messageDate != previousDate) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = formatChatDate(messageDate),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                    val isMine = m.senderId == currentUser.id
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(
                                    if (isMine) RoundedCornerShape(
                                        topStart = 12.dp,
                                        topEnd = 12.dp,
                                        bottomEnd = 4.dp,
                                        bottomStart = 12.dp,
                                    ) else RoundedCornerShape(
                                        topStart = 12.dp,
                                        topEnd = 12.dp,
                                        bottomEnd = 12.dp,
                                        bottomStart = 4.dp,
                                    )
                                )
                                .background(if (isMine) Color(0xFFE2FFC7) else Color.White)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (m.isDeleted) {
                                Text("Сообщение удалено", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            } else if (m.attachmentType == "PHOTO" && !m.attachmentUrl.isNullOrBlank()) {
                                var photoBytes by remember(m.attachmentUrl) { mutableStateOf<ByteArray?>(null) }
                                var photoFailed by remember(m.attachmentUrl) { mutableStateOf(false) }
                                var photoAttempt by remember(m.attachmentUrl) { mutableStateOf(0) }
                                LaunchedEffect(m.attachmentUrl, photoAttempt) {
                                    photoFailed = false
                                    photoBytes = null
                                    ApiClient.downloadChatMedia(m.attachmentUrl).fold(
                                        onSuccess = { photoBytes = it },
                                        onFailure = { photoFailed = true },
                                    )
                                }
                                Box(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        photoBytes != null -> AsyncImage(
                                            model = photoBytes,
                                            contentDescription = m.attachmentName ?: "Фото",
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { expandedPhoto = photoBytes },
                                            contentScale = ContentScale.FillWidth,
                                        )
                                        photoFailed -> Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(12.dp),
                                        ) {
                                            Text("Не удалось загрузить фото", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            TextButton(onClick = { photoAttempt++ }) { Text("Повторить") }
                                        }
                                        else -> CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                                    }
                                }
                            } else if (m.attachmentType != "NONE" && !m.attachmentUrl.isNullOrBlank()) {
                                var downloadingAttachment by remember(m.id) { mutableStateOf(false) }
                                Text(
                                    text = if (downloadingAttachment) "Загрузка файла…" else "${m.attachmentType}: ${m.attachmentName ?: "файл"} (${formatBytes(m.attachmentSize ?: 0)}) · Открыть",
                                    color = GoldPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.clickable(enabled = !downloadingAttachment) {
                                        downloadingAttachment = true
                                        scope.launch {
                                            ApiClient.downloadChatMedia(m.attachmentUrl).fold(
                                                onSuccess = { bytes ->
                                                    runCatching {
                                                        val safeName = (m.attachmentName ?: "attachment").substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "attachment" }
                                                        val directory = File(context.cacheDir, "chat-attachments").apply { mkdirs() }
                                                        val file = File.createTempFile("ng_", "_$safeName", directory)
                                                        file.writeBytes(bytes)
                                                        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                                                        val extension = safeName.substringAfterLast('.', "").lowercase()
                                                        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
                                                        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        context.startActivity(Intent.createChooser(intent, "Открыть вложение"))
                                                    }.onFailure {
                                                        Toast.makeText(context, "Не удалось открыть файл: ${it.userMessage()}", Toast.LENGTH_LONG).show()
                                                    }
                                                },
                                                onFailure = { Toast.makeText(context, "Не удалось скачать файл: ${it.userMessage()}", Toast.LENGTH_LONG).show() },
                                            )
                                            downloadingAttachment = false
                                        }
                                    },
                                )
                            }
                            if (m.giftItemId != null) {
                                Text("🎁 Подарок #${m.giftItemId}", color = GoldPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            if (m.replyToMessageId != null && !m.isDeleted) {
                                Text("↳ Ответ на сообщение #${m.replyToMessageId}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                            if (m.body.isNotBlank() && !m.isDeleted) {
                                Text(
                                    m.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { selectedMessage = m }),
                                )
                            }
                            Row(
                                Modifier.align(Alignment.End),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    m.createdAt.drop(11).take(5),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (isMine) {
                                    val icon = if (m.status == "SENT") Icons.Filled.Done else Icons.Filled.DoneAll
                                    val tint = if (m.status == "READ") GoldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    Icon(icon, contentDescription = m.status, tint = tint, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
            }

            if (replyToMessage != null || editingMessage != null) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFF0F4F8)).padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (editingMessage != null) "Редактирование сообщения" else "Ответ на сообщение #${replyToMessage?.id}", color = GoldPrimary, style = MaterialTheme.typography.labelMedium)
                        Text(if (editingMessage != null) editingMessage?.body.orEmpty() else replyToMessage?.body.orEmpty(), maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { editingMessage = null; replyToMessage = null; text = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Отменить")
                    }
                }
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().background(Color(0xFFF5F5F5)).padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(enabled = !uploading && !sending, onClick = { if (!uploading && !sending) mediaLauncher.launch("*/*") }) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "Вложение")
                }
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    enabled = !uploading && !sending,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (uploading) "Отправка: " + (uploadingFileName ?: "файл…") else if (sending) "Отправка…" else "Сообщение…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        disabledContainerColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendText() }),
                )
                IconButton(
                    enabled = !uploading && !sending && text.isNotBlank(),
                    onClick = { sendText() },
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    selectedMessage?.let { selected ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            title = { Text("Действия с сообщением") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(selected.body))
                        selectedMessage = null
                    }, enabled = selected.body.isNotBlank()) { Text("Копировать") }
                    TextButton(onClick = {
                        replyToMessage = selected
                        editingMessage = null
                        text = ""
                        selectedMessage = null
                    }, enabled = !selected.isDeleted) { Text("Ответить") }
                    if (selected.senderId == currentUser.id && !selected.isDeleted && selected.attachmentType == "NONE" && selected.giftItemId == null) {
                        TextButton(onClick = {
                            editingMessage = selected
                            replyToMessage = null
                            text = selected.body
                            selectedMessage = null
                        }) { Text("Изменить") }
                    }
                    if (selected.senderId == currentUser.id && !selected.isDeleted) {
                        TextButton(onClick = {
                            selectedMessage = null
                            scope.launch {
                                ApiClient.deleteMessage(chatId, selected.id).fold(
                                    onSuccess = { updated -> messages = messages.map { if (it.id == updated.id) updated else it } },
                                    onFailure = { error = it.userMessage() },
                                )
                            }
                        }) { Text("Удалить у всех") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMessage = null }) { Text("Закрыть") } },
        )
    }

    expandedPhoto?.let { photo ->
        Dialog(onDismissRequest = { expandedPhoto = null }) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black).clickable { expandedPhoto = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = photo,
                    contentDescription = "Фото на весь экран",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit,
                )
                Text(
                    text = "Нажмите, чтобы закрыть",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
                )
            }
        }
    }

    partnerProfile?.let { profile ->
        AlertDialog(
            onDismissRequest = { partnerProfile = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UserAvatar(profile.displayName.ifBlank { profile.username }, profile.avatarUrl, profile.premiumUntil != null, size = 44.dp)
                    Column {
                        Text(profile.displayName.ifBlank { profile.username }, fontWeight = FontWeight.SemiBold)
                        Text("@${profile.username}", color = GoldPrimary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (profile.bio.isNotBlank()) Text(profile.bio)
                    if (profile.numbers.isNotEmpty()) Text("Номера: ${profile.numbers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    Text("Подарков: ${profile.giftsCount} · В системе с ${profile.createdAt.take(10)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { partnerProfile = null }) { Text("Закрыть") } },
        )
    }

    if (showGiftDialog) {
        AlertDialog(
            onDismissRequest = { showGiftDialog = false },
            title = { Text("Отправить подарок из инвентаря") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (myInventory.isEmpty()) {
                        Text("В инвентаре пока нет предметов.")
                    } else {
                        myInventory.take(10).forEach { item ->
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !sending,
                                onClick = {
                                    if (!sending) {
                                        sending = true
                                        error = null
                                        scope.launch {
                                            ApiClient.sendMessage(
                                                chatId,
                                                SendMessageRequest(
                                                    body = "Отправлен подарок ${item.model.name} #${item.serial}",
                                                    attachmentType = "GIFT",
                                                    giftItemId = item.id,
                                                    clientMsgId = UUID.randomUUID().toString(),
                                                ),
                                            ).fold(
                                                onSuccess = { msg ->
                                                    shouldAutoScroll = true
                                                    if (messages.none { it.id == msg.id }) messages = messages + msg
                                                    showGiftDialog = false
                                                },
                                                onFailure = { error = it.userMessage() },
                                            )
                                            sending = false
                                        }
                                    }
                                },
                            ) {
                                Text(if (sending) "Отправка…" else "${item.model.name} #${item.serial} (${item.model.rarity})")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGiftDialog = false }) { Text("Закрыть") } },
        )
    }
}

/** Экран 8: Поиск пользователей NEROGRAM и просмотр публичного профиля. */
@Composable
fun UserSearchScreen(
    onBack: () -> Unit,
    onOpenChat: (Long, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<PublicUserDto>>(emptyList()) }
    var selectedUser by remember { mutableStateOf<PublicUserDto?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }

    fun runSearch() {
        val term = query.trim()
        if (term.length !in 2..64 || isSearching) {
            if (term.length !in 2..64) error = "Для поиска введи от 2 до 64 символов"
            return
        }
        isSearching = true
        error = null
        scope.launch {
            ApiClient.searchUsers(term).fold(
                onSuccess = { users = it; error = null; searched = true },
                onFailure = { error = it.userMessage(); searched = true },
            )
            isSearching = false
        }
    }

    Scaffold(topBar = { BlackgramTopBar("Поиск пользователей", onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Username, имя или номер +…") },
                )
                Button(onClick = { runSearch() }, enabled = query.trim().length in 2..64 && !isSearching) { Text(if (isSearching) "Ищем…" else "Найти") }
            }
            StatusBanner(error, isError = true)
            if (isSearching) {
                Text("Поиск пользователей…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!searched && error == null && !isSearching) {
                Text("Введи минимум 2 символа: username, имя или номер.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (searched && users.isEmpty() && error == null) {
                Text("Пользователи не найдены. Проверь username или номер.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(users, key = { it.id }) { u ->
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            UserAvatar(u.displayName.ifBlank { u.username }, u.avatarUrl, u.premiumUntil != null)
                            Column(Modifier.weight(1f)) {
                                Text(u.displayName.ifBlank { u.username }, fontWeight = FontWeight.SemiBold)
                                Text("@${u.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (u.numbers.isNotEmpty()) {
                                    Text(u.numbers.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = GoldPrimary)
                                }
                            }
                            OutlinedButton(onClick = { selectedUser = u }) { Text("Профиль") }
                        }
                    }
                }
            }
        }
    }

    selectedUser?.let { u ->
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text(u.displayName.ifBlank { u.username }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("@${u.username}", color = GoldPrimary)
                    if (u.bio.isNotBlank()) Text(u.bio)
                    if (u.numbers.isNotEmpty()) Text("Номера: ${u.numbers.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    Text("Подарков: ${u.giftsCount} · В системе с ${u.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = u.username
                    selectedUser = null
                    scope.launch {
                        ApiClient.openChat(target).fold(
                            onSuccess = { c -> onOpenChat(c.id, c.partner.displayName.ifBlank { c.partner.username }) },
                            onFailure = { error = it.userMessage() },
                        )
                    }
                }) { Text("Написать сообщение") }
            },
            dismissButton = { TextButton(onClick = { selectedUser = null }) { Text("Закрыть") } },
        )
    }
}


private fun formatChatDate(value: String): String =
    runCatching {
        LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))
    }.getOrDefault(value)
