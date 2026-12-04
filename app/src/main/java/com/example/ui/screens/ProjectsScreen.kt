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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.StudioProject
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
fun ProjectsScreen(
    strings: StudioStrings,
    projects: List<StudioProject>,
    activeProjectId: String,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, String, String, Long) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modProjectsTitle,
                subtitle = "Cloud-synced film productions",
                icon = Icons.Filled.FolderCopy,
                trailing = {
                    OutlinedButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("new_project_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }

        if (projects.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.FolderCopy,
                    title = "No Film Projects Yet",
                    description = "Create your first AI movie project to start writing, casting characters, and rendering scenes.",
                    actionLabel = strings.createFirstProject,
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(projects, key = { it.id }) { project ->
                val isActive = project.id == activeProjectId
                StudioGlassCard(
                    onClick = { onSelectProject(project.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(
                                text = "${project.sceneCount} scenes • ${project.aspectRatio} • ${project.language.uppercase()} • Target ${project.targetDurationSec}s",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        if (isActive) {
                            StudioStatusBadge(label = "ACTIVE", color = EmeraldSuccess)
                        } else {
                            StudioStatusBadge(label = project.workflowStage.uppercase(), color = RoyalPurple)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onDeleteProject(project.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete project", tint = CoralError)
                        }
                        if (!isActive) {
                            StudioGradientButton(
                                text = "Open in Studio",
                                onClick = { onSelectProject(project.id) },
                                icon = Icons.Filled.CheckCircle,
                                modifier = Modifier.width(170.dp)
                            )
                        } else {
                            Text("Currently Selected", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var language by remember { mutableStateOf("en") }
        var aspect by remember { mutableStateOf("16:9") }
        var duration by remember { mutableStateOf("60") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(strings.createFirstProject) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Movie Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("en" to "English", "ur" to "Urdu", "hi" to "Hindi").forEach { (c, lbl) ->
                            FilterChip(selected = language == c, onClick = { language = c }, label = { Text(lbl) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("16:9", "9:16", "1:1").forEach { r ->
                            FilterChip(selected = aspect == r, onClick = { aspect = r }, label = { Text(r) })
                        }
                    }
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter(Char::isDigit) },
                        label = { Text("Target Duration (sec)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateProject(title.ifBlank { "New AI Film" }, language, aspect, duration.toLongOrNull() ?: 60L)
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
