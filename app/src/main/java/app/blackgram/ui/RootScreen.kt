package app.blackgram.ui

import android.app.Activity

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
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

    fun navigate(route: AppRoute) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }
    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    BackHandler(enabled = backStack.size > 1) { pop() }
    val menuItems = buildList {
        add("Чаты" to AppRoute.Chats)
        add("Контакты и поиск" to AppRoute.UserSearch)
        add("Главная" to AppRoute.Home)
        add("Мой профиль" to AppRoute.Profile)
        add("Уведомления${if (vm.unreadNotifications > 0) " (${vm.unreadNotifications})" else ""}" to AppRoute.Notifications)
        add("Настройки" to AppRoute.Settings)
        add("Подарки" to AppRoute.Gifts)
        add("Коллекции" to AppRoute.Collections)
        add("Инвентарь" to AppRoute.Inventory)
        add("Marketplace" to AppRoute.Marketplace)
        add("Боты" to AppRoute.BotCatalog)
        add("Stars" to AppRoute.Stars)
        add("Premium" to AppRoute.Premium)
        add("Виртуальные номера" to AppRoute.NumberPicker)
        add("О приложении" to AppRoute.About)
        if (user.role == "OWNER") add("OWNER" to AppRoute.Owner)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            backStack.clear()
                            backStack.add(AppRoute.Profile)
                            scope.launch { drawerState.close() }
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        UserAvatar(user.displayName.ifBlank { user.username }, user.avatarUrl, user.premiumUntil != null, size = 52.dp)
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(user.displayName.ifBlank { "NEROGRAM" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = GoldPrimary)
                        }
                    }
                    Text("NEROGRAM", color = GoldPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                }
                menuItems.forEach { (label, route) ->
                    NavigationDrawerItem(
                        label = { Text(label) },
                        selected = current == route,
                        onClick = {
                            backStack.clear()
                            backStack.add(route)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
                NavigationDrawerItem(
                    label = { Text("Выйти из аккаунта") },
                    selected = false,
                    onClick = { scope.launch { drawerState.close() }; vm.logout() },
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        },
    ) {
        Scaffold(
            bottomBar = {
                val primaryRoutes = setOf<AppRoute>(AppRoute.Chats, AppRoute.UserSearch, AppRoute.Profile, AppRoute.Settings)
                if (current in primaryRoutes) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationBarItem(
                            selected = current == AppRoute.Chats,
                            onClick = { backStack.clear(); backStack.add(AppRoute.Chats) },
                            icon = { Icon(Icons.Filled.Chat, contentDescription = null) },
                            label = { Text("Чаты") },
                        )
                        NavigationBarItem(
                            selected = current == AppRoute.UserSearch,
                            onClick = { backStack.clear(); backStack.add(AppRoute.UserSearch) },
                            icon = { Icon(Icons.Filled.PersonSearch, contentDescription = null) },
                            label = { Text("Контакты") },
                        )
                        NavigationBarItem(
                            selected = current == AppRoute.Profile,
                            onClick = { backStack.clear(); backStack.add(AppRoute.Profile) },
                            icon = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                            label = { Text("Профиль") },
                        )
                        NavigationBarItem(
                            selected = current == AppRoute.Settings,
                            onClick = { backStack.clear(); backStack.add(AppRoute.Settings) },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            label = { Text("Настройки") },
                        )
                    }
                }
            },
        ) { padding ->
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
                        onOpenChat = { id, title ->
                            pop()
                            navigate(AppRoute.ChatDetail(id, title))
                        },
                    )
                    AppRoute.NumberPicker -> NumberPickerScreen(vm, user, ::pop)
                    AppRoute.Stars -> StarsScreen(vm, user, ::pop)
                    AppRoute.Premium -> PremiumScreen(vm, user, ::pop)
                    AppRoute.Gifts -> GiftsScreen(vm, ::pop)
                    AppRoute.Collections -> CollectionsScreen(::pop)
                    AppRoute.Inventory -> InventoryScreen(::pop)
                    AppRoute.Marketplace -> MarketplaceScreen(vm, user)
                    AppRoute.BotCatalog -> BotCatalogScreen(::pop)
                    AppRoute.Notifications -> NotificationsScreen(vm, ::pop)
                    AppRoute.Settings -> SettingsScreen(vm, ::pop, ::navigate)
                    AppRoute.About -> AboutScreen(::pop)
                    AppRoute.Profile -> ProfileScreen(vm, user, ::navigate)
                    AppRoute.Owner -> if (user.role == "OWNER") OwnerScreen() else ProfileScreen(vm, user, ::navigate)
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
