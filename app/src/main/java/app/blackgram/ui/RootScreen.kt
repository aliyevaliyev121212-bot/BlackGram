package app.blackgram.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.blackgram.net.UserDto
import app.blackgram.session.SessionState
import app.blackgram.session.SessionViewModel
import app.blackgram.ui.theme.GoldPrimary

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

private enum class MainTab(val title: String, val icon: ImageVector, val route: AppRoute) {
    Home("Главная", Icons.Filled.Home, AppRoute.Home),
    Chats("Чаты", Icons.Filled.Chat, AppRoute.Chats),
    Market("Маркет", Icons.Filled.Storefront, AppRoute.Marketplace),
    Gifts("Подарки", Icons.Filled.Apps, AppRoute.Gifts),
    Profile("Профиль", Icons.Filled.Person, AppRoute.Profile),
    Owner("OWNER", Icons.Filled.AdminPanelSettings, AppRoute.Owner),
}

@Composable
fun RootScreen(vm: SessionViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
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
                OutlinedButton(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
            }
        }
        is SessionState.LoggedIn -> AuthenticatedShell(vm, s.user)
    }
}

@Composable
private fun AuthenticatedShell(vm: SessionViewModel, user: UserDto) {
    val tabs = MainTab.entries.filter { it != MainTab.Owner || user.role == "OWNER" }
    val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Home) }
    val current = backStack.lastOrNull() ?: AppRoute.Home

    fun navigate(route: AppRoute) {
        val isRootTab = tabs.any { it.route == route }
        if (isRootTab) {
            backStack.clear()
            backStack.add(route)
        } else {
            backStack.add(route)
        }
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    val showBottomBar = tabs.any { it.route == current }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == current,
                            onClick = { navigate(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = { Text(tab.title, maxLines = 1) },
                        )
                    }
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
                AppRoute.Settings -> SettingsScreen(vm, ::pop)
                AppRoute.About -> AboutScreen(::pop)
                AppRoute.Profile -> ProfileScreen(vm, user, ::navigate)
                AppRoute.Owner -> if (user.role == "OWNER") OwnerScreen() else HomeScreen(vm, user, ::navigate)
            }
        }
    }

    vm.welcomeBanner?.let { bannerText ->
        AlertDialog(
            onDismissRequest = { vm.dismissWelcomeBanner() },
            title = { Text("BLACKGRAM", color = GoldPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(bannerText, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                Button(onClick = { vm.dismissWelcomeBanner() }) { Text("Отлично") }
            },
        )
    }
}
