package app.blackgram.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.blackgram.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.blackgram.net.UserDto
import app.blackgram.session.SessionState
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.BlackgramTheme
import app.blackgram.ui.theme.GoldPrimary
import kotlinx.coroutines.launch

sealed interface AppRoute {
    data object Home : AppRoute
    data object Chats : AppRoute
    data class ChatDetail(val chatId: Long, val title: String) : AppRoute
    data object UserSearch : AppRoute
    data object NumberPicker : AppRoute
    data object Stars : AppRoute
    data object NeroCoins : AppRoute
    data object Premium : AppRoute
    data object Gifts : AppRoute
    data object Collections : AppRoute
    data object Inventory : AppRoute
    data object Marketplace : AppRoute
    data object BotCatalog : AppRoute
    data object Notifications : AppRoute
    data object Settings : AppRoute
    data object About : AppRoute
    data object Profile : AppRoute
    data object Owner : AppRoute
}

@Composable
fun RootScreen(vm: SessionViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    BlackgramTheme(darkTheme = vm.darkTheme) {
        SideEffect {
            val activity = view.context as? Activity
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !vm.darkTheme
                    isAppearanceLightNavigationBars = !vm.darkTheme
                }
            }
        }
        when (val s = state) {
            SessionState.Loading -> SplashScreen()
            SessionState.LoggedOut -> AuthScreen(vm)
            is SessionState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                    Text(s.message)
                    Button(onClick = { vm.restore() }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                    Button(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
                }
            }
            is SessionState.LoggedIn -> AuthenticatedShell(vm, s.user)
        }
    }
}

@Composable
private fun AuthenticatedShell(vm: SessionViewModel, user: UserDto) {
    val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Chats) }
    val current = backStack.lastOrNull() ?: AppRoute.Chats
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    fun navigate(route: AppRoute) { if (backStack.lastOrNull() != route) backStack.add(route) }
    fun open(route: AppRoute) { backStack.clear(); backStack.add(route) }
    fun pop() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    BackHandler(enabled = backStack.size > 1) { pop() }

    val mainItems = listOf(
        Triple("Все чаты", "▤", AppRoute.Chats),
        Triple("Контакты", "♙", AppRoute.UserSearch),
        Triple("Мой профиль", "●", AppRoute.Profile),
        Triple("Уведомления" + if (vm.unreadNotifications > 0) "  " + vm.unreadNotifications else "", "♧", AppRoute.Notifications),
    )
    val extraItems = listOf(
        Triple("Виртуальные номера", "▦", AppRoute.NumberPicker),
        Triple("Подарки", "◇", AppRoute.Gifts),
        Triple("Коллекции", "▧", AppRoute.Collections),
        Triple("Инвентарь", "▣", AppRoute.Inventory),
        Triple("Торговая площадка", "⌑", AppRoute.Marketplace),
        Triple("Боты", "◈", AppRoute.BotCatalog),
        Triple("NeroGram Coins", "◉", AppRoute.NeroCoins),
        Triple("Stars", "★", AppRoute.Stars),
        Triple("Premium", "✦", AppRoute.Premium),
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = current !is AppRoute.ChatDetail,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().clickable { open(AppRoute.Profile); scope.launch { drawerState.close() } }.background(MaterialTheme.colorScheme.primary).padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            UserAvatar(user.displayName.ifBlank { user.username }, user.avatarUrl, user.premiumUntil != null, size = 58.dp)
                            Image(
                                painter = painterResource(R.drawable.nerogram_mascot),
                                contentDescription = "NeroGram",
                                modifier = Modifier.size(42.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        Text(user.displayName.ifBlank { "NeroGram" }, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("@" + user.username, color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (user.premiumUntil != null) "Premium" else "NeroGram", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
                            Text("⌄", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    mainItems.forEach { (label, glyph, route) ->
                        DrawerLine(glyph, label, current == route) {
                            open(route)
                            scope.launch { drawerState.close() }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    extraItems.forEach { (label, glyph, route) ->
                        DrawerLine(glyph, label, current == route) {
                            open(route)
                            scope.launch { drawerState.close() }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    DrawerLine("⚙", "Настройки", current == AppRoute.Settings) {
                        open(AppRoute.Settings)
                        scope.launch { drawerState.close() }
                    }
                    DrawerLine("ⓘ", "О NeroGram", current == AppRoute.About) {
                        open(AppRoute.About)
                        scope.launch { drawerState.close() }
                    }
                    if (user.role == "OWNER") {
                        DrawerLine("♛", "OWNER", current == AppRoute.Owner) {
                            open(AppRoute.Owner)
                            scope.launch { drawerState.close() }
                        }
                    }
                    DrawerLine("⇥", "Выйти из аккаунта", false) {
                        scope.launch { drawerState.close() }
                        vm.logout()
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        },
    ) {
        Scaffold { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (val r = current) {
                    AppRoute.Home -> HomeScreen(vm, user, ::navigate)
                    AppRoute.Chats -> ChatsScreen(
                        onOpenChat = { id, title -> navigate(AppRoute.ChatDetail(id, title)) },
                        onOpenSearch = { navigate(AppRoute.UserSearch) },
                        onOpenMenu = { scope.launch { drawerState.open() } },
                        compactMode = vm.compactChatMode,
                    )
                    is AppRoute.ChatDetail -> ChatDetailScreen(r.chatId, r.title, user, ::pop)
                    AppRoute.UserSearch -> UserSearchScreen(
                        onBack = ::pop,
                        onOpenChat = { id, title -> pop(); navigate(AppRoute.ChatDetail(id, title)) },
                    )
                    AppRoute.NumberPicker -> NumberPickerScreen(vm, user, ::pop)
                    AppRoute.Stars -> StarsScreen(vm, user, ::pop)
                    AppRoute.NeroCoins -> NeroCoinsScreen(::pop)
                    AppRoute.Premium -> PremiumScreen(vm, user, ::pop)
                    AppRoute.Gifts -> GiftsScreen(vm, ::pop)
                    AppRoute.Collections -> CollectionsScreen(::pop)
                    AppRoute.Inventory -> InventoryScreen(::pop)
                    AppRoute.Marketplace -> MarketplaceScreen(vm, user)
                    AppRoute.BotCatalog -> BotCatalogScreen(::pop)
                    AppRoute.Notifications -> NotificationsScreen(vm, ::pop)
                    AppRoute.Settings -> SettingsScreen(vm, ::pop, ::navigate)
                    AppRoute.About -> AboutScreen(::pop)
                    AppRoute.Profile -> ProfileScreen(vm, user, ::navigate) { open(AppRoute.Chats) }
                    AppRoute.Owner -> if (user.role == "OWNER") OwnerScreen() else ProfileScreen(vm, user, ::navigate) { open(AppRoute.Chats) }
                }
            }
        }
    }

    vm.welcomeBanner?.let { bannerText ->
        AlertDialog(
            onDismissRequest = { vm.dismissWelcomeBanner() },
            title = { Text("NEROGRAM", color = GoldPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(bannerText, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { Button(onClick = { vm.dismissWelcomeBanner() }) { Text("Отлично") } },
        )
    }
}

@Composable
private fun DrawerLine(glyph: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(glyph, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.width(28.dp))
        Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.bodyLarge)
    }
}
