package app.blackgram.session

import android.content.Context
import android.content.SharedPreferences
import app.blackgram.net.ApiClient

/** Хранит токен входа в приватной области приложения (allowBackup=false, другие приложения доступа не имеют). */
object Session {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences("blackgram_session", Context.MODE_PRIVATE)
        prefs = p
        ApiClient.token = p.getString("token", null)
    }

    fun save(token: String) {
        prefs?.edit()?.putString("token", token)?.apply()
        ApiClient.token = token
    }

    fun clear() {
        prefs?.edit()?.remove("token")?.apply()
        ApiClient.token = null
    }
}
