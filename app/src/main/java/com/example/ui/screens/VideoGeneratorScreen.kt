package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelProvider
import com.example.data.model.GenerationJob
import com.example.data.model.StoryScene
import com.example.data.model.StudioProject
import com.example.data.model.UiState
import com.example.localization.StudioStrings
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioGlassCard
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStatusBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.TextSecondary

@Composable
fun VideoGeneratorScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    videoProviders: List<AiModelProvider>,
    jobs: List<GenerationJob>,
    videoGenState: UiState<String>,
    onSubmitVideoJob: (String, StoryScene, String, String, String) -> Unit
) {
    var cameraMovement by remember { mutableStateOf("Slow Dolly In") }
    var quality by remember { mutableStateOf("720p") }
    val activeProvider = videoProviders.firstOrNull { it.enabled && it.preferred } ?: videoProviders.firstOrNull { it.enabled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modVideoTitle,
                subtitle = "Provider-independent Image-to-Video & Text-to-Video jobs",
                icon = Icons.Filled.Videocam
            )
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Video Provider", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        Text(activeProvider?.providerName ?: "Unconfigured", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            text = if (activeProvider?.endpointUrl.isNullOrBlank()) "Configure Cloud Backend or Provider URL in AI Model Manager" else activeProvider!!.endpointUrl,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    StudioStatusBadge(
                        label = activeProvider?.providerStatus?.uppercase() ?: "NONE",
                        color = if (activeProvider?.providerStatus == "ready") EmeraldSuccess else AmberWarning
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Slow Dolly In", "Pan Left", "Orbit", "Static").forEach { cam ->
                        FilterChip(selected = cameraMovement == cam, onClick = { cameraMovement = cam }, label = { Text(cam) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("720p", "1080p").forEach { q ->
                        FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text(q) })
                    }
                }

                if (videoGenState is UiState.Loading) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Submitting & tracking video job...", color = ElectricBlue)
                    }
                } else if (videoGenState is UiState.Error) {
                    Spacer(Modifier.height(8.dp))
                    Text(videoGenState.message, color = CoralError, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (activeProject == null || scenes.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.Videocam,
                    title = "No Scenes to Animate",
                    description = "Create a story and generate scene keyframes first, then submit real video generation jobs."
                )
            }
        } else {
            items(scenes, key = { it.id }) { scene ->
                var motionPrompt by remember(scene.id) {
                    mutableStateOf(scene.videoPrompt.ifBlank { "${scene.action}, ${scene.camera}" })
                }
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scene ${scene.sceneNumber} (${scene.durationSec}s)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        StudioStatusBadge(
                            label = scene.videoJobStatus.uppercase(),
                            color = when (scene.videoJobStatus) {
                                "completed" -> EmeraldSuccess
                                "processing", "queued" -> ElectricBlue
                                "failed" -> CoralError
                                else -> RoyalPurple
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (scene.approvedImagePath.isNotBlank()) "Input Mode: Image-to-Video (Keyframe attached)" else "Input Mode: Text-to-Video",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = motionPrompt,
                        onValueChange = { motionPrompt = it },
                        label = { Text("Motion Prompt") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (scene.videoJobError.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Provider Error: ${scene.videoJobError}", color = CoralError, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (scene.generatedVideoPath.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Clip Saved: ${scene.generatedVideoPath.substringAfterLast('/')}", color = EmeraldSuccess, style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioGradientButton(
                            text = if (scene.videoJobStatus == "failed") strings.retryLabel else strings.generateVideoBtn,
                            onClick = { onSubmitVideoJob(activeProject.id, scene, motionPrompt, cameraMovement, quality) },
                            icon = if (scene.videoJobStatus == "failed") Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (jobs.isNotEmpty()) {
            item {
                StudioSectionHeader(title = "Recent Job Queue (${jobs.size})")
            }
            items(jobs.take(8), key = { it.id }) { job ->
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${job.jobType.uppercase()} • ${job.providerName}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("${job.progressPercent}% • ${job.jobStatus}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                    }
                    if (job.errorMessage.isNotBlank()) {
                        Text(job.errorMessage, color = CoralError, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
