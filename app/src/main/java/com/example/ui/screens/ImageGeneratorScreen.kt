package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AiModelProvider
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
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun ImageGeneratorScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    imageProviders: List<AiModelProvider>,
    imageGenState: UiState<String>,
    onGenerateSceneFrame: (StudioProject, StoryScene, StoryScene?, String, String, String?, android.graphics.Bitmap?) -> Unit,
    onRunSequentialContinuity: (StudioProject, List<StoryScene>, String, String) -> Unit,
    onApproveScene: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    var aspectRatio by remember(activeProject?.id) { mutableStateOf(activeProject?.aspectRatio ?: "16:9") }
    var quality by remember { mutableStateOf("1K") }
    var customPrompt by remember { mutableStateOf("") }
    var img2imgBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val refPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            img2imgBitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    }

    val activeProvider = imageProviders.firstOrNull { it.enabled && it.preferred } ?: imageProviders.firstOrNull { it.enabled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modImageTitle,
                subtitle = "Provider-based keyframe synthesis & Scene Continuity Engine",
                icon = Icons.Filled.Brush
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
                        Text("Active Image Provider", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        Text(activeProvider?.providerName ?: "None configured", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(activeProvider?.modelName ?: "", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    StudioStatusBadge(
                        label = activeProvider?.pricingTier?.uppercase() ?: "NONE",
                        color = if (activeProvider?.pricingTier == "paid") AmberWarning else EmeraldSuccess
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("16:9", "9:16", "1:1").forEach { r ->
                        FilterChip(selected = aspectRatio == r, onClick = { aspectRatio = r }, label = { Text(r) })
                    }
                    Spacer(Modifier.width(6.dp))
                    listOf("1K", "2K").forEach { q ->
                        FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text(q) })
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = { Text("Optional Prompt Override / Img2Img Instruction") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        refPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (img2imgBitmap != null) "Img2Img Ref Loaded" else "Load Img2Img Ref")
                    }
                    if (img2imgBitmap != null) {
                        OutlinedButton(onClick = { img2imgBitmap = null }) {
                            Text("Clear Ref")
                        }
                    }
                }

                if (activeProject != null && scenes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    StudioGradientButton(
                        text = strings.continuitySequenceBtn,
                        onClick = { onRunSequentialContinuity(activeProject, scenes, aspectRatio, quality) },
                        icon = Icons.Filled.Link,
                        enabled = imageGenState !is UiState.Loading && imageGenState !is UiState.Streaming,
                        testTag = "run_continuity_sequence_button"
                    )
                }

                when (imageGenState) {
                    is UiState.Loading -> {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Generating image (30-60s)...", color = ElectricBlue)
                        }
                    }
                    is UiState.Streaming -> {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(imageGenState.text, color = ElectricBlue)
                        }
                    }
                    is UiState.Error -> {
                        Spacer(Modifier.height(10.dp))
                        Text("Error: ${imageGenState.message}", color = CoralError, style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> Unit
                }
            }
        }

        if (activeProject == null || scenes.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.Brush,
                    title = "No Scenes Available",
                    description = "Analyze a story in Full Story Creator first so the Continuity Engine can generate sequential scene frames."
                )
            }
        } else {
            itemsIndexed(scenes, key = { _, s -> s.id }) { index, scene ->
                val prevScene = scenes.getOrNull(index - 1)
                val hasImage = scene.approvedImagePath.isNotBlank() && File(scene.approvedImagePath).exists()
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scene ${scene.sceneNumber} • ${scene.location}", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                        StudioStatusBadge(
                            label = scene.approvalStatus.uppercase(),
                            color = when (scene.approvalStatus) {
                                "approved" -> EmeraldSuccess
                                "generated" -> ElectricBlue
                                "rejected" -> CoralError
                                else -> AmberWarning
                            }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasImage) {
                            AsyncImage(
                                model = File(scene.approvedImagePath),
                                contentDescription = "Scene ${scene.sceneNumber} keyframe",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("No generated frame yet (no mock placeholder)", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }

                    if (scene.continuitySummary.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Continuity Lock: ${scene.continuitySummary}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Prompt: ${scene.imagePrompt}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioGradientButton(
                            text = strings.generateImageBtn,
                            onClick = {
                                onGenerateSceneFrame(
                                    activeProject,
                                    scene,
                                    prevScene,
                                    aspectRatio,
                                    quality,
                                    customPrompt.ifBlank { null },
                                    img2imgBitmap
                                )
                            },
                            icon = Icons.Filled.AutoAwesome,
                            enabled = imageGenState !is UiState.Loading && imageGenState !is UiState.Streaming,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedButton(
                            onClick = { onApproveScene(activeProject.id, scene.id, "approved") },
                            enabled = hasImage,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve")
                        }
                        if (hasImage) {
                            OutlinedButton(
                                onClick = { onApproveScene(activeProject.id, scene.id, "rejected") }
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Reject", tint = CoralError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
