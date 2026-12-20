package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.multilivestudiopro.app.ui.theme.StudioColors
import kotlin.math.roundToInt

/**
 * Renders interactive overlays directly over the live Program monitor:
 * - Logo Overlay: 1-finger drag to move, 2-finger pinch to enlarge/shrink, 2-finger twist to rotate!
 * - Thai/English Text Overlays: 1-finger drag to move.
 * - Optional Comment Overlay Layout Preview guide (never fakes live comments).
 */
@Composable
fun StudioOverlayLayer(
    logo: StudioLogoState,
    textItems: List<StudioTextItem>,
    commentConfig: StudioCommentOverlayConfig,
    onTransformLogo: (dxFraction: Float, dyFraction: Float, zoomFactor: Float, rotationDelta: Float) -> Unit,
    onDragText: (id: String, dxFraction: Float, dyFraction: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
    ) {
        // Pinch-to-resize, 2-finger rotate, & 1-finger drag Logo Overlay (PNG/JPG/WebP)
        if (logo.enabled && logo.uri != null) {
            val offsetX = (logo.xFraction * boxSize.width).roundToInt()
            val offsetY = (logo.yFraction * boxSize.height).roundToInt()
            AsyncImage(
                model = logo.uri,
                contentDescription = "Logo Overlay (pinch to resize)",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .size(logo.sizeDp.dp)
                    .graphicsLayer(
                        alpha = logo.opacity,
                        rotationZ = logo.rotationDeg
                    )
                    .pointerInput(boxSize) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            val dx = pan.x / boxSize.width.coerceAtLeast(1)
                            val dy = pan.y / boxSize.height.coerceAtLeast(1)
                            onTransformLogo(dx, dy, zoom, rotation)
                        }
                    }
            )
        }

        // Draggable Multi-layer Thai & English Text Overlays
        textItems.filter { it.enabled && it.text.isNotBlank() }.forEach { item ->
            key(item.id) {
                val offsetX = (item.xFraction * boxSize.width).roundToInt()
                val offsetY = (item.yFraction * boxSize.height).roundToInt()
                val bgColor = Color(item.bgColorHex).copy(alpha = item.bgOpacity)
                val fontFamily = when (item.fontStyleName) {
                    "Mono" -> FontFamily.Monospace
                    "Serif" -> FontFamily.Serif
                    else -> FontFamily.SansSerif
                }
                val weight = if (item.fontStyleName.contains("Bold")) FontWeight.Bold else FontWeight.Medium

                Text(
                    text = item.text,
                    color = Color(item.textColorHex),
                    fontSize = item.textSizeSp.sp,
                    fontFamily = fontFamily,
                    fontWeight = weight,
                    modifier = Modifier
                        .offset { IntOffset(offsetX, offsetY) }
                        .alpha(item.opacity)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bgColor)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .pointerInput(boxSize, item.id) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / boxSize.width.coerceAtLeast(1)
                                val dy = dragAmount.y / boxSize.height.coerceAtLeast(1)
                                onDragText(item.id, dx, dy)
                            }
                        }
                )
            }
        }

        // Comment Overlay area (only shown as an honest layout guide until real API connected)
        if (commentConfig.visibleOnAir && commentConfig.previewGuide) {
            val alignment = when (commentConfig.position) {
                "Bottom Right" -> Alignment.BottomEnd
                "Top Left" -> Alignment.TopStart
                "Top Right" -> Alignment.TopEnd
                else -> Alignment.BottomStart
            }
            Column(
                modifier = Modifier
                    .align(alignment)
                    .padding(12.dp)
                    .alpha(commentConfig.opacity)
                    .widthIn(max = 220.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC07090D))
                    .border(1.dp, StudioColors.WarnAmber.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Comment Area · ${commentConfig.filterPlatform}",
                    color = Color(commentConfig.textColorHex),
                    fontSize = commentConfig.fontSizeSp.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Layout preview only — รอเชื่อม API คอมเมนต์จริง",
                    color = StudioColors.WarnAmberBright,
                    fontSize = 10.sp
                )
            }
        }
    }
}
