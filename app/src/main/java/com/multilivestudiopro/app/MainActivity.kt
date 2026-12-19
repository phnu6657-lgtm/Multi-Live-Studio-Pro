package com.multilivestudiopro.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import com.multilivestudiopro.app.ui.MainNavigationHost

private val BroadcastDarkColors = darkColorScheme(
    background = Color(0xFF0B0D10),
    surface = Color(0xFF13171D),
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    onBackground = Color(0xFFE6E9EE),
    onSurface = Color(0xFFE6E9EE)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MultiLiveApp
        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { /* Handled reactively in UI */ }

            LaunchedEffect(Unit) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.CAMERA,
                        Manifest.permission.RECORD_AUDIO
                    )
                )
            }

            MaterialTheme(colorScheme = BroadcastDarkColors) {
                MainNavigationHost(app = app)
            }
        }
    }
}
