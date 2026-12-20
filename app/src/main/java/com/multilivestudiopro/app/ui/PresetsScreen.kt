package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.data.preset.BroadcastPreset
import com.multilivestudiopro.app.ui.theme.StudioColors
import kotlinx.coroutines.launch

@Composable
fun PresetsScreen(vm: StudioViewModel, onPresetLoaded: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val repository = vm.presetRepository
    val presets by repository.presets.collectAsState(initial = emptyList())
    val quality by vm.quality.collectAsState()
    val activeCam by vm.activeCamera.collectAsState()
    val platforms by vm.platforms.collectAsState()

    var newName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Presets", color = StudioColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("บันทึกและโหลดการตั้งค่าการไลฟ์ในแตะเดียว", color = StudioColors.TextSecondary, fontSize = 11.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("ชื่อ Preset ใหม่") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotEmpty()) {
                        val added = BroadcastPreset(
                            id = "p_${System.currentTimeMillis()}",
                            name = trimmed,
                            platforms = platforms.filter { it.selected }.map { it.platform.name }.ifEmpty { listOf("YOUTUBE") },
                            defaultCamera = activeCam.name,
                            resolution = quality.resolution,
                            fps = quality.fps
                        )
                        scope.launch {
                            repository.savePresets(listOf(added) + presets)
                            newName = ""
                            message = "Saved: $trimmed"
                        }
                    }
                },
                modifier = Modifier.height(54.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save")
            }
        }

        message?.let {
            Text(it, color = StudioColors.OnAirGreenBright, fontSize = 11.sp)
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(presets, key = { it.id }) { preset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioColors.Surface)
                        .border(1.dp, StudioColors.Hairline, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            "${preset.defaultCamera} · ${preset.resolution}@${preset.fps}fps · ${preset.platforms.joinToString(" + ")}",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                vm.applyPreset(preset)
                                message = "Loaded: ${preset.name}"
                                onPresetLoaded()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("Load", fontSize = 11.sp)
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    repository.savePresets(presets.filterNot { it.id == preset.id })
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = StudioColors.LiveRedBright, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
