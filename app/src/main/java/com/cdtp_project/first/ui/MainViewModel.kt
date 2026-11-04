package com.cdtp_project.first.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cdtp_project.first.telemetry.SystemMonotonicClock

/** Ekran döndürmede bağlantı ve test sayacı korunsun diye denetleyici ViewModel'de yaşar. */
class MainViewModel : ViewModel() {
    val controller = AppController(viewModelScope, SystemMonotonicClock)
}
