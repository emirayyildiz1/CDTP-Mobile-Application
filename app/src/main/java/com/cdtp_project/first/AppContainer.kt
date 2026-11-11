package com.cdtp_project.first

import android.app.Application
import com.cdtp_project.first.devtools.DeveloperMode

/** Elle bağımlılık enjeksiyonu: uygulama ömrü boyunca yaşayan nesneler burada kurulur. */
class AppContainer {
    val developerMode = DeveloperMode(requiredTaps = AppConfig.DEV_UNLOCK_TAPS)
}

class CdtpApp : Application() {
    val container: AppContainer by lazy { AppContainer() }
}
