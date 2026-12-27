package kenzo.xbt.masque

import android.app.Application
import kenzo.xbt.masque.data.ConfigRepository

class MasqueApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ConfigRepository.init(this)
    }
}
