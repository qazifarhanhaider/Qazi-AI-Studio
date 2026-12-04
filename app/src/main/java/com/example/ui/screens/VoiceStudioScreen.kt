package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.StoryScene
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioProject
import com.example.data.model.UiState
import com.example.localization.StudioStrings
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioGlassCard
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStatusBadge
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.TextSecondary

@Composable
fun VoiceStudioScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    characters: List<StudioCharacter>,
    voiceGenState: UiState<String>,
    onSynthesizeVoice: (String, StoryScene, Boolean, String, String, String, String, Float, Int) -> Unit,
    onPlayPreview: (String) -> Unit
) {
    var isNarratorMode by remember { mutableStateOf(true) }
    var voiceLanguage by remember { mutableStateOf(activeProject?.language ?: "ur") }
    var voiceGender by remember { mutableStateOf("female") }
    var emotion by remember { mutableStateOf("Cinematic") }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var pauseMs by remember { mutableIntStateOf(250) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modVoiceTitle,
                subtitle = "Narrator & Character Dialogue Synthesis (Urdu, Hindi, English)",
                icon = Icons.Filled.RecordVoiceOver
            )
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Voice Mode", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isNarratorMode,
                        onClick = { isNarratorMode = true },
                        label = { Text("Mode A: Story Narrator") }
                    )
                    FilterChip(
                        selected = !isNarratorMode,
                        onClick = { isNarratorMode = false },
                        label = { Text("Mode B: Character Dialogues") }
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ur" to "Urdu", "hi" to "Hindi", "en" to "English").forEach { (code, lbl) ->
                        FilterChip(selected = voiceLanguage == code, onClick = { voiceLanguage = code }, label = { Text(lbl) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("female" to "Female", "male" to "Male").forEach { (g, lbl) ->
                        FilterChip(selected = voiceGender == g, onClick = { voiceGender = g }, label = { Text(lbl) })
                    }
                    listOf("Cinematic", "Calm", "Dramatic").forEach { emo ->
                        FilterChip(selected = emotion == emo, onClick = { emotion = emo }, label = { Text(emo) })
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Speech Speed: ${"%.2f".format(speed)}x", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.6f..1.6f)

                Text("Pause Control: ${pauseMs}ms", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Slider(value = pauseMs.toFloat(), onValueChange = { pauseMs = it.toInt() }, valueRange = 0f..1000f)

                if (voiceGenState is UiState.Loading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Synthesizing audio clip...", color = ElectricBlue)
                    }
                } else if (voiceGenState is UiState.Error) {
                    Text(voiceGenState.message, color = CoralError, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (activeProject == null || scenes.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.RecordVoiceOver,
                    title = "No Scenes for Voiceover",
                    description = "Analyze a story in Full Story Creator first to generate per-scene narration and character dialogue audio clips."
                )
            }
        } else {
            items(scenes, key = { it.id }) { scene ->
                val defaultText = if (isNarratorMode) scene.narration.ifBlank { scene.sceneDescription } else scene.dialogue
                var lineText by remember(scene.id, isNarratorMode) { mutableStateOf(defaultText) }

                val matchedChar = characters.firstOrNull { char ->
                    scene.characters.any { it.equals(char.name, ignoreCase = true) }
                }
                val effectiveLang = if (!isNarratorMode && matchedChar != null) matchedChar.voiceLanguage else voiceLanguage
                val effectiveGender = if (!isNarratorMode && matchedChar != null) matchedChar.voiceGender else voiceGender
                val audioPath = if (isNarratorMode) scene.narrationAudioPath else scene.dialogueAudioPath

                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scene ${scene.sceneNumber}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (matchedChar != null && !isNarratorMode) {
                                StudioStatusBadge(label = matchedChar.name, color = RoyalPurple)
                            }
                            if (audioPath.isNotBlank()) {
                                StudioStatusBadge(label = "AUDIO READY", color = EmeraldSuccess)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lineText,
                        onValueChange = { lineText = it },
                        label = { Text(if (isNarratorMode) "Narration Script" else "Character Dialogue") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioGradientButton(
                            text = if (audioPath.isNotBlank()) "Regenerate" else strings.synthesizeVoiceBtn,
                            onClick = {
                                onSynthesizeVoice(
                                    activeProject.id,
                                    scene,
                                    isNarratorMode,
                                    lineText,
                                    effectiveLang,
                                    effectiveGender,
                                    emotion,
                                    speed,
                                    pauseMs
                                )
                            },
                            icon = Icons.Filled.GraphicEq,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedButton(
                            onClick = { onPlayPreview(audioPath) },
                            enabled = audioPath.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview")
                        }
                    }
                }
            }
        }
    }
}
