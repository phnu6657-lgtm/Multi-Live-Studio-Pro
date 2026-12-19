package com.multilivestudiopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilivestudiopro.app.data.preset.BroadcastPreset
import com.multilivestudiopro.app.data.preset.PresetRepository
import kotlinx.coroutines.launch

@Composable
fun PresetsScreen(repository: PresetRepository) {
    val scope = rememberCoroutineScope()
    val presets by repository.presets.collectAsState(initial = emptyList())
    var newName by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Broadcast Presets", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New Preset Name") },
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
                            platforms = listOf("FACEBOOK", "YOUTUBE"),
                            defaultCamera = "CAM1",
                            resolution = "720p",
                            fps = 30
                        )
                        scope.launch {
                            repository.savePresets(listOf(added) + presets)
                            newName = ""
                            statusText = "Saved preset: $trimmed"
                        }
                    }
                },
                modifier = Modifier.height(52.dp)
            ) {
                Text("Save")
            }
        }

        statusText?.let {
            Text(it, color = Color(0xFF4ADE80), fontSize = 12.sp)
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(presets, key = { it.id }) { preset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF13171D), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF272E38), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${preset.defaultCamera} · ${preset.resolution}@${preset.fps}fps · ${preset.platforms.joinToString(" + ")}",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                repository.savePresets(presets.filterNot { it.id == preset.id })
                            }
                        }
                    ) {
                        Text("Delete", color = Color(0xFFF87171), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
