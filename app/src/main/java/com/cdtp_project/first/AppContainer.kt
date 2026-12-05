package com.cdtp_project.first

import android.app.Application
import android.content.Context
import com.cdtp_project.first.devtools.DeveloperMode
import com.cdtp_project.first.session.SessionManager
import com.cdtp_project.first.vision.camera.VisionController

/** Elle bağımlılık enjeksiyonu: uygulama ömrü boyunca yaşayan nesneler burada kurulur. */
class AppContainer(context: Context) {
    val developerMode = DeveloperMode(requiredTaps = AppConfig.DEV_UNLOCK_TAPS)

    /** Görüntü işleme modülü (kamera + OpenCV). Kamera yalnız ilgili ekran açıkken çalışır. */
    val vision: VisionController by lazy { VisionController(context.applicationContext, AppConfig.vision) }

    /** Test oturumları: görev akışı, değerlendirme, değiştirilemez kayıt ve PDF rapor (adım 6–9). */
    val sessions: SessionManager by lazy { SessionManager(context.applicationContext, vision, AppConfig.evaluation) }
}

class CdtpApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
