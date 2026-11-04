package com.cdtp_project.first

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cdtp_project.first.ui.AppRoot
import com.cdtp_project.first.ui.MainViewModel
import com.cdtp_project.first.ui.theme.CDTPTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CDTPTheme {
                val vm: MainViewModel = viewModel()
                AppRoot(vm.controller)
            }
        }
    }
}
