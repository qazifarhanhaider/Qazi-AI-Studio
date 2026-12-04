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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.StoryScene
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
fun StoryCreatorScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    analysisState: UiState<String>,
    onCreateProject: (String, String, String, Long, String) -> Unit,
    onSaveDraft: (String, String, String, String, Long) -> Unit,
    onAnalyzeStory: (String, String, String, String, Int) -> Unit,
    onUpdateScene: (String, StoryScene) -> Unit,
    onAddScene: (String, Long) -> Unit,
    onDeleteScene: (String, String) -> Unit,
    onExportJson: (List<StoryScene>) -> String
) {
    var title by remember(activeProject?.id) { mutableStateOf(activeProject?.title ?: "Untitled Film") }
    var storyText by remember(activeProject?.id) { mutableStateOf(activeProject?.storyText ?: "") }
    var storyLang by remember(activeProject?.id) { mutableStateOf(activeProject?.language ?: "en") }
    var targetDuration by remember(activeProject?.id) { mutableStateOf((activeProject?.targetDurationSec ?: 60L).toString()) }
    var editingScene by remember { mutableStateOf<StoryScene?>(null) }
    var showJsonDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeProject?.storyText) {
        if (activeProject != null && storyText.isBlank() && activeProject.storyText.isNotBlank()) {
            storyText = activeProject.storyText
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modStoryTitle,
                subtitle = strings.modStoryDesc,
                icon = Icons.Filled.AutoStories,
                trailing = {
                    if (scenes.isNotEmpty()) {
                        IconButton(onClick = { showJsonDialog = true }) {
                            Icon(Icons.Filled.Code, contentDescription = "View Scene JSON", tint = ElectricBlue)
                        }
                    }
                }
            )
        }

        if (activeProject == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.AutoStories,
                    title = strings.noActiveProject,
                    description = "Create a project to paste unlimited story text and generate structured scenes.",
                    actionLabel = strings.createFirstProject,
                    onAction = { onCreateProject("New AI Movie", storyLang, "16:9", 60L, "") }
                )
            }
        } else {
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Project Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_project_title_input")
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("en" to "English", "ur" to "Urdu", "hi" to "Hindi").forEach { (code, label) ->
                            FilterChip(
                                selected = storyLang == code,
                                onClick = { storyLang = code },
                                label = { Text(label) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedTextField(
                            value = targetDuration,
                            onValueChange = { targetDuration = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Sec") },
                            singleLine = true,
                            modifier = Modifier.width(86.dp)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = storyText,
                        onValueChange = { storyText = it },
                        label = { Text("Original Story Script (Unlimited Length)") },
                        placeholder = { Text(strings.pasteStoryHint) },
                        minLines = 6,
                        maxLines = 14,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_text_input")
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${storyText.length} chars • Original text is preserved independently of scenes",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onSaveDraft(
                                    activeProject.id,
                                    title,
                                    storyText,
                                    storyLang,
                                    targetDuration.toLongOrNull() ?: 60L
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.saveLabel)
                        }
                        StudioGradientButton(
                            text = if (analysisState is UiState.Loading || analysisState is UiState.Streaming) "Analyzing..." else strings.analyzeStoryBtn,
                            onClick = {
                                onAnalyzeStory(
                                    activeProject.id,
                                    title,
                                    storyText,
                                    storyLang,
                                    targetDuration.toIntOrNull() ?: 60
                                )
                            },
                            icon = Icons.Filled.AutoAwesome,
                            enabled = analysisState !is UiState.Loading && analysisState !is UiState.Streaming,
                            modifier = Modifier.weight(1.4f),
                            testTag = "analyze_story_button"
                        )
                    }

                    when (analysisState) {
                        is UiState.Loading -> {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(strings.analyzingStory, style = MaterialTheme.typography.bodyMedium, color = ElectricBlue)
                            }
                        }
                        is UiState.Streaming -> {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(analysisState.text, style = MaterialTheme.typography.bodyMedium, color = ElectricBlue)
                            }
                        }
                        is UiState.Error -> {
                            Spacer(Modifier.height(10.dp))
                            Text(analysisState.message, style = MaterialTheme.typography.bodyMedium, color = CoralError)
                        }
                        else -> Unit
                    }
                }
            }

            item {
                StudioSectionHeader(
                    title = "${strings.scenePlanHeading} (${scenes.size})",
                    subtitle = "Edit any scene before generating frames",
                    trailing = {
                        OutlinedButton(onClick = {
                            onAddScene(activeProject.id, (scenes.maxOfOrNull { it.sceneNumber } ?: 0L) + 1L)
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scene")
                        }
                    }
                )
            }

            if (scenes.isEmpty()) {
                item {
                    StudioEmptyState(
                        icon = Icons.Filled.AutoAwesome,
                        title = "No scenes extracted yet",
                        description = "Paste your story above and tap '${strings.analyzeStoryBtn}' to generate structured scene JSON."
                    )
                }
            } else {
                items(scenes, key = { it.id }) { scene ->
                    StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                StudioStatusBadge(label = "Scene ${scene.sceneNumber}", color = RoyalPurple)
                                StudioStatusBadge(label = "${scene.durationSec}s", color = ElectricBlue)
                                if (scene.approvalStatus == "approved") {
                                    StudioStatusBadge(label = "Approved", color = EmeraldSuccess)
                                }
                            }
                            Row {
                                IconButton(onClick = { editingScene = scene }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit scene", tint = ElectricBlue)
                                }
                                IconButton(onClick = { onDeleteScene(activeProject.id, scene.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete scene", tint = CoralError)
                                }
                            }
                        }
                        Text(scene.location.ifBlank { "Location TBD" }, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        Text(scene.sceneDescription, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        if (scene.characters.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Cast: ${scene.characters.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        }
                        if (scene.dialogue.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Dialogue: ${scene.dialogue}", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        }
                        if (scene.narration.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Narration: ${scene.narration}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Camera: ${scene.camera} • Lighting: ${scene.lighting}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    editingScene?.let { current ->
        EditSceneDialog(
            scene = current,
            onDismiss = { editingScene = null },
            onSave = { updated ->
                if (activeProject != null) {
                    onUpdateScene(activeProject.id, updated)
                }
                editingScene = null
            }
        )
    }

    if (showJsonDialog) {
        val jsonPreview = remember(scenes) { onExportJson(scenes) }
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            title = { Text("Structured Scene JSON") },
            text = {
                OutlinedTextField(
                    value = jsonPreview,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 18,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { showJsonDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun EditSceneDialog(
    scene: StoryScene,
    onDismiss: () -> Unit,
    onSave: (StoryScene) -> Unit
) {
    var desc by remember { mutableStateOf(scene.sceneDescription) }
    var location by remember { mutableStateOf(scene.location) }
    var chars by remember { mutableStateOf(scene.characters.joinToString(", ")) }
    var action by remember { mutableStateOf(scene.action) }
    var dialogue by remember { mutableStateOf(scene.dialogue) }
    var narration by remember { mutableStateOf(scene.narration) }
    var camera by remember { mutableStateOf(scene.camera) }
    var lighting by remember { mutableStateOf(scene.lighting) }
    var imagePrompt by remember { mutableStateOf(scene.imagePrompt) }
    var videoPrompt by remember { mutableStateOf(scene.videoPrompt) }
    var duration by remember { mutableStateOf(scene.durationSec.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Scene ${scene.sceneNumber}") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = chars, onValueChange = { chars = it }, label = { Text("Characters (comma separated)") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = action, onValueChange = { action = it }, label = { Text("Action") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = dialogue, onValueChange = { dialogue = it }, label = { Text("Dialogue") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = narration, onValueChange = { narration = it }, label = { Text("Narration") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = camera, onValueChange = { camera = it }, label = { Text("Camera") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = lighting, onValueChange = { lighting = it }, label = { Text("Lighting") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = imagePrompt, onValueChange = { imagePrompt = it }, label = { Text("Image Prompt") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = videoPrompt, onValueChange = { videoPrompt = it }, label = { Text("Video Prompt") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duration (sec)") }, modifier = Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    scene.copy(
                        sceneDescription = desc,
                        location = location,
                        characters = chars.split(",").map { it.trim() }.filter { it.isNotBlank() },
                        action = action,
                        dialogue = dialogue,
                        narration = narration,
                        camera = camera,
                        lighting = lighting,
                        imagePrompt = imagePrompt,
                        videoPrompt = videoPrompt,
                        durationSec = (duration.toLongOrNull() ?: 5L).coerceIn(1L, 600L)
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
