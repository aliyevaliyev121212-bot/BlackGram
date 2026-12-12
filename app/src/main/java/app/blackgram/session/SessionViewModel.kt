package app.blackgram.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.blackgram.net.ApiClient
import app.blackgram.net.ApiException
import app.blackgram.net.AuthResponse
import app.blackgram.net.RegionDto
import app.blackgram.net.UserDto
import app.blackgram.net.VerifyCodeRequest
import app.blackgram.net.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val user: UserDto) : SessionState
    data class Failed(val message: String) : SessionState
}

class SessionViewModel : ViewModel() {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    var regions by mutableStateOf<List<RegionDto>>(emptyList())
        private set

    var welcomeBanner by mutableStateOf<String?>(null)
        private set

    var unreadNotifications by mutableIntStateOf(0)
        private set

    var pushAlertsEnabled by mutableStateOf(Session.getBoolean("push_alerts", true))
        private set
    var compactChatMode by mutableStateOf(Session.getBoolean("compact_chats", false))
        private set
    var darkTheme by mutableStateOf(Session.getBoolean("dark_theme", false))
        private set

    fun updatePushAlertsEnabled(enabled: Boolean) {
        pushAlertsEnabled = enabled
        Session.setBoolean("push_alerts", enabled)
    }

    fun updateCompactChatMode(enabled: Boolean) {
        compactChatMode = enabled
        Session.setBoolean("compact_chats", enabled)
    }
    fun updateDarkTheme(enabled: Boolean) {
        darkTheme = enabled
        Session.setBoolean("dark_theme", enabled)
    }

    init { restore() }

    fun restore() {
        _state.value = SessionState.Loading
        viewModelScope.launch {
            if (ApiClient.token == null) {
                _state.value = SessionState.LoggedOut
                return@launch
            }
            ApiClient.me().fold(
                onSuccess = {
                    _state.value = SessionState.LoggedIn(it)
                    ApiClient.connectWs(viewModelScope)
                    refreshNotificationsCount()
                },
                onFailure = { e ->
                    if (e is ApiException && (e.status == 401 || e.status == 403)) {
                        Session.clear()
                        ApiClient.disconnectWs()
                        _state.value = SessionState.LoggedOut
                    } else {
                        _state.value = SessionState.Failed(e.userMessage())
                    }
                },
            )
        }
    }

    suspend fun loadRegions() {
        ApiClient.regions().onSuccess { regions = it }
    }

    private fun onAuthSuccess(res: AuthResponse) {
        Session.save(res.token)
        _state.value = SessionState.LoggedIn(res.user)
        if (res.welcomeBonusAwarded) {
            welcomeBanner = res.welcomeMessage ?: "Добро пожаловать в NEROGRAM! Вам начислено 1000 STARS"
        }
        ApiClient.connectWs(viewModelScope)
        viewModelScope.launch { refreshNotificationsCount() }
    }

    suspend fun login(login: String, password: String): String? =
        ApiClient.login(login.trim(), password).fold(
            onSuccess = { onAuthSuccess(it); null },
            onFailure = { it.userMessage() },
        )

    suspend fun register(username: String, password: String, region: String?): String? =
        ApiClient.register(username.trim(), password, region).fold(
            onSuccess = { onAuthSuccess(it); null },
            onFailure = { it.userMessage() },
        )

    suspend fun verifyAuthCode(req: VerifyCodeRequest): String? =
        ApiClient.verifyAuthCode(req).fold(
            onSuccess = { onAuthSuccess(it); null },
            onFailure = { it.userMessage() },
        )

    fun dismissWelcomeBanner() {
        welcomeBanner = null
    }

    suspend fun refreshUser() {
        ApiClient.me().onSuccess { _state.value = SessionState.LoggedIn(it) }
        refreshNotificationsCount()
    }

    suspend fun refreshNotificationsCount() {
        ApiClient.notifications().onSuccess { list ->
            unreadNotifications = list.count { !it.isRead }
        }
    }

    fun logout() {
        viewModelScope.launch { ApiClient.logoutSession() }
        Session.clear()
        ApiClient.disconnectWs()
        welcomeBanner = null
        unreadNotifications = 0
        _state.value = SessionState.LoggedOut
    }

    fun logoutAll() {
        viewModelScope.launch {
            ApiClient.logoutAllSessions()
            Session.clear()
            ApiClient.disconnectWs()
            welcomeBanner = null
            unreadNotifications = 0
            _state.value = SessionState.LoggedOut
        }
    }
}
