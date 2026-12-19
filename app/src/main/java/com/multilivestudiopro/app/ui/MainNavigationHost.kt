package com.multilivestudiopro.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.multilivestudiopro.app.MultiLiveApp

private enum class StudioNavDestination(val label: String, val icon: ImageVector) {
    STUDIO("Studio", Icons.Filled.Videocam),
    PLATFORMS("Platforms", Icons.Filled.Public),
    COMMENTS("Comments", Icons.Filled.Comment),
    MONITOR("Monitor", Icons.Filled.Memory),
    PRESETS("Presets", Icons.Filled.Bookmark)
}

@Composable
fun MainNavigationHost(app: MultiLiveApp) {
    var current by remember { mutableStateOf(StudioNavDestination.STUDIO) }

    Scaffold(
        containerColor = Color(0xFF0B0D10),
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF13171D)) {
                StudioNavDestination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = current == dest,
                        onClick = { current = dest },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (current) {
                StudioNavDestination.STUDIO -> LiveStudioScreen(
                    usbManager = app.usbCaptureManager,
                    hardwareMonitor = app.hardwareMonitor
                )
                StudioNavDestination.PLATFORMS -> PlatformsScreen(
                    integrations = app.platformIntegrations,
                    keystore = app.keystoreManager
                )
                StudioNavDestination.COMMENTS -> CommentsScreen()
                StudioNavDestination.MONITOR -> MonitorScreen(
                    hardwareMonitor = app.hardwareMonitor,
                    usbManager = app.usbCaptureManager
                )
                StudioNavDestination.PRESETS -> PresetsScreen(
                    repository = app.presetRepository
                )
            }
        }
    }
}
