package com.cdtp_project.first

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cdtp_project.first.ui.navigation.AppNavHost
import com.cdtp_project.first.ui.theme.CdtpTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CdtpApp).container
        setContent {
            CdtpTheme {
                AppNavHost(container)
            }
        }
    }

    override fun onDestroy() {
        // Ekran dönünce değil, yalnız uygulama gerçekten kapanırken.
        if (isFinishing) (application as CdtpApp).container.closeConnections()
        super.onDestroy()
    }
}
