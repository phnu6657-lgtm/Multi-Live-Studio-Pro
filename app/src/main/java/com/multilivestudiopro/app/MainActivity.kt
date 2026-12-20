package com.multilivestudiopro.app

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.multilivestudiopro.app.ui.MainNavigationHost
import com.multilivestudiopro.app.ui.theme.MultiLiveStudioTheme

data class OAuthDeepLinkEvent(
    val platform: String,
    val status: String,
    val session: String,
    val account: String,
    val liveCapable: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {

    private val oauthEventState = mutableStateOf<OAuthDeepLinkEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#07090D")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#10141B"))
        )
        // Prevent phone screen from sleeping during long live broadcasts
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        handleOAuthIntent(intent)

        val app = application as MultiLiveApp
        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { /* Handled reactively in Studio screens */ }

            LaunchedEffect(Unit) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.CAMERA,
                        Manifest.permission.RECORD_AUDIO
                    )
                )
            }

            MultiLiveStudioTheme {
                MainNavigationHost(
                    app = app,
                    oauthEvent = oauthEventState.value,
                    onOAuthEventConsumed = { oauthEventState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "multilivestudio" || data.host != "oauth") return
        val platform = data.getQueryParameter("platform") ?: return
        val status = data.getQueryParameter("status") ?: "error"
        val session = data.getQueryParameter("session") ?: ""
        val account = data.getQueryParameter("account") ?: ""
        val liveCapable = data.getQueryParameter("live") != "pending"

        oauthEventState.value = OAuthDeepLinkEvent(
            platform = platform,
            status = status,
            session = session,
            account = account,
            liveCapable = liveCapable
        )
    }
}
