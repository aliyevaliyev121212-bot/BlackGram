package app.blackgram

import android.app.Application
import app.blackgram.session.Session

class BlackgramApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
    }
}
