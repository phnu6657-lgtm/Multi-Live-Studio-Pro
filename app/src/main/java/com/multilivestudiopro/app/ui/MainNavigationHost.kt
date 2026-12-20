package com.multilivestudiopro.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.multilivestudiopro.app.MultiLiveApp
import com.multilivestudiopro.app.OAuthDeepLinkEvent
import com.multilivestudiopro.app.ui.theme.StudioColors

private enum class StudioNavDestination(val label: String, val icon: ImageVector) {
    STUDIO("Studio", Icons.Rounded.Videocam),
    PLATFORMS("Platforms", Icons.Rounded.Public),
    COMMENTS("Comments", Icons.Rounded.ChatBubbleOutline),
    MONITOR("Monitor", Icons.Rounded.Memory),
    PRESETS("Presets", Icons.Rounded.Bookmarks)
}

/**
 * Adaptive navigation shell:
 * - Portrait: sleek bottom NavigationBar
 * - Landscape: compact left NavigationRail so the 16:9 Program Monitor stays tall and clear!
 * - Hides navigation chrome in Fullscreen camera preview so 100% of the screen shows the live feed.
 * - Automatically returns to Platforms tab after OAuth deep-link callback completes.
 */
@Composable
fun MainNavigationHost(
    @Suppress("UNUSED_PARAMETER") app: MultiLiveApp,
    oauthEvent: OAuthDeepLinkEvent? = null,
    onOAuthEventConsumed: () -> Unit = {}
) {
    val vm: StudioViewModel = viewModel()
    var current by remember { mutableStateOf(StudioNavDestination.STUDIO) }
    val fullScreenCam by vm.fullScreenCamera.collectAsState()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hideNav = current == StudioNavDestination.STUDIO && fullScreenCam != null

    LaunchedEffect(oauthEvent?.timestamp) {
        if (oauthEvent != null) {
            vm.handleOAuthCallback(
                platformSlug = oauthEvent.platform,
                status = oauthEvent.status,
                sessionToken = oauthEvent.session,
                accountName = oauthEvent.account,
                liveCapable = oauthEvent.liveCapable
            )
            current = StudioNavDestination.PLATFORMS
            onOAuthEventConsumed()
        }
    }

    val content: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.background(StudioColors.Canvas)) {
            when (current) {
                StudioNavDestination.STUDIO -> LiveStudioScreen(vm = vm)
                StudioNavDestination.PLATFORMS -> PlatformsScreen(vm = vm)
                StudioNavDestination.COMMENTS -> CommentsScreen(vm = vm)
                StudioNavDestination.MONITOR -> MonitorScreen(vm = vm)
                StudioNavDestination.PRESETS -> PresetsScreen(
                    vm = vm,
                    onPresetLoaded = { current = StudioNavDestination.STUDIO }
                )
            }
        }
    }

    if (hideNav) {
        content(Modifier.fillMaxSize())
    } else if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize().background(StudioColors.Canvas)) {
            NavigationRail(
                containerColor = StudioColors.Surface,
                contentColor = StudioColors.TextSecondary,
                modifier = Modifier.width(62.dp)
            ) {
                Spacer(Modifier.height(6.dp))
                StudioNavDestination.entries.forEach { dest ->
                    NavigationRailItem(
                        selected = current == dest,
                        onClick = { current = dest },
                        icon = { Icon(dest.icon, contentDescription = dest.label, modifier = Modifier.size(20.dp)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = Color.White,
                            indicatorColor = StudioColors.ActionBlue,
                            unselectedIconColor = StudioColors.TextSecondary
                        )
                    )
                }
            }
            content(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Scaffold(
            containerColor = StudioColors.Canvas,
            bottomBar = {
                NavigationBar(
                    containerColor = StudioColors.Surface,
                    tonalElevation = 0.dp
                ) {
                    StudioNavDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = current == dest,
                            onClick = { current = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label, modifier = Modifier.size(20.dp)) },
                            label = { Text(dest.label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = StudioColors.ActionBlue,
                                unselectedIconColor = StudioColors.TextSecondary,
                                unselectedTextColor = StudioColors.TextSecondary
                            )
                        )
                    }
                }
            }
        ) { padding ->
            content(Modifier.padding(padding).fillMaxSize())
        }
    }
}
