package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.graphics.toArgb
import com.example.data.FaceDatabase
import com.example.data.FaceRepository
import com.example.data.ScannerSettingsRepository
import com.example.ui.MainScreen
import com.example.ui.theme.AppBackground
import com.example.ui.theme.VeroFaceTheme
import com.example.viewmodel.ScannerViewModel

class MainActivity : ComponentActivity() {

    private val scannerViewModel: ScannerViewModel by viewModels {
        val database = FaceDatabase.getInstance(applicationContext)
        ScannerViewModel.Factory(
            context = applicationContext,
            faceRepository = FaceRepository(database.faceDao()),
            settingsRepository = ScannerSettingsRepository(applicationContext)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                scrim = android.graphics.Color.TRANSPARENT,
                darkScrim = android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                scrim = AppBackground.toArgb(),
                darkScrim = AppBackground.toArgb()
            )
        )
        setContent {
            VeroFaceTheme {
                MainScreen(viewModel = scannerViewModel)
            }
        }
    }
}
