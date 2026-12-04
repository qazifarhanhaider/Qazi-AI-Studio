package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.StudioCharacter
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
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun CharacterCreatorScreen(
    strings: StudioStrings,
    characters: List<StudioCharacter>,
    imageGenState: UiState<String>,
    onSaveCharacter: (StudioCharacter) -> Unit,
    onApproveCharacter: (String, Boolean) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    onGenerateReference: (StudioCharacter, Boolean) -> Unit,
    onAttachPickerPhoto: (String, Uri, Boolean) -> Unit
) {
    var editingCharacter by remember { mutableStateOf<StudioCharacter?>(null) }
    var pickerTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pickerTarget
        if (uri != null && target != null) {
            onAttachPickerPhoto(target.first, uri, target.second)
        }
        pickerTarget = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modCharacterTitle,
                subtitle = "Persistent character bible for visual & voice continuity",
                icon = Icons.Filled.PersonPin,
                trailing = {
                    OutlinedButton(
                        onClick = { editingCharacter = StudioCharacter() },
                        modifier = Modifier.testTag("add_character_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }

        if (imageGenState is UiState.Loading) {
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Generating character reference image...", color = ElectricBlue)
                    }
                }
            }
        } else if (imageGenState is UiState.Error) {
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(imageGenState.message, color = CoralError, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (characters.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.PersonPin,
                    title = "No Characters Yet",
                    description = "Analyze a story in Full Story Creator or add a character manually to lock face, wardrobe, and voice.",
                    actionLabel = "Create Character",
                    onAction = { editingCharacter = StudioCharacter() }
                )
            }
        } else {
            items(characters, key = { it.id }) { char ->
                val isApproved = char.approvalStatus == "approved"
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(char.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(
                                text = "ID: ${char.id.take(8)} • ${char.voiceLanguage.uppercase()} • ${char.voiceGender}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        StudioStatusBadge(
                            label = if (isApproved) "APPROVED" else "DRAFT",
                            color = if (isApproved) EmeraldSuccess else AmberWarning
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReferenceImageSlot(
                            label = "Face Ref",
                            path = char.faceImagePath,
                            modifier = Modifier.weight(1f)
                        )
                        ReferenceImageSlot(
                            label = "Full Body",
                            path = char.fullBodyImagePath,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Appearance: ${char.appearanceDescription.ifBlank { "Not specified" }}", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text("Clothing: ${char.clothingDescription.ifBlank { "Not specified" }}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Text("Voice: ${char.voiceProfile.ifBlank { "Default" }}", style = MaterialTheme.typography.bodyMedium, color = ElectricBlue)
                    if (char.characterHistory.isNotBlank()) {
                        Text("History: ${char.characterHistory}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onGenerateReference(char, false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gen Face")
                        }
                        OutlinedButton(
                            onClick = { onGenerateReference(char, true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gen Body")
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row {
                            IconButton(onClick = {
                                pickerTarget = char.id to true
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = "Pick face photo", tint = ElectricBlue)
                            }
                            IconButton(onClick = { editingCharacter = char }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit character", tint = Color.White)
                            }
                            IconButton(onClick = { onDeleteCharacter(char.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete character", tint = CoralError)
                            }
                        }
                        StudioGradientButton(
                            text = if (isApproved) "Approved" else "Approve",
                            onClick = { onApproveCharacter(char.id, !isApproved) },
                            icon = Icons.Filled.CheckCircle,
                            modifier = Modifier.width(140.dp)
                        )
                    }
                }
            }
        }
    }

    editingCharacter?.let { current ->
        CharacterEditDialog(
            character = current,
            onDismiss = { editingCharacter = null },
            onSave = { updated ->
                onSaveCharacter(updated)
                editingCharacter = null
            }
        )
    }
}

@Composable
private fun ReferenceImageSlot(
    label: String,
    path: String,
    modifier: Modifier = Modifier
) {
    val exists = path.isNotBlank() && File(path).exists()
    Box(
        modifier = modifier
            .height(120.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface),
        contentAlignment = Alignment.Center
    ) {
        if (exists) {
            AsyncImage(
                model = File(path),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
    }
}

@Composable
private fun CharacterEditDialog(
    character: StudioCharacter,
    onDismiss: () -> Unit,
    onSave: (StudioCharacter) -> Unit
) {
    var name by remember { mutableStateOf(character.name) }
    var appearance by remember { mutableStateOf(character.appearanceDescription) }
    var clothing by remember { mutableStateOf(character.clothingDescription) }
    var voiceProfile by remember { mutableStateOf(character.voiceProfile) }
    var voiceLang by remember { mutableStateOf(character.voiceLanguage) }
    var voiceGender by remember { mutableStateOf(character.voiceGender) }
    var history by remember { mutableStateOf(character.characterHistory) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (character.id.isBlank()) "Create Character" else "Edit Character") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = appearance, onValueChange = { appearance = it }, label = { Text("Appearance Description") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = clothing, onValueChange = { clothing = it }, label = { Text("Clothing Description") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = voiceProfile, onValueChange = { voiceProfile = it }, label = { Text("Voice Profile") }, modifier = Modifier.fillMaxWidth()) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("en", "ur", "hi").forEach { code ->
                            FilterChip(selected = voiceLang == code, onClick = { voiceLang = code }, label = { Text(code.uppercase()) })
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("female", "male", "neutral").forEach { g ->
                            FilterChip(selected = voiceGender == g, onClick = { voiceGender = g }, label = { Text(g) })
                        }
                    }
                }
                item { OutlinedTextField(value = history, onValueChange = { history = it }, label = { Text("Character History") }, modifier = Modifier.fillMaxWidth()) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    character.copy(
                        name = name,
                        appearanceDescription = appearance,
                        clothingDescription = clothing,
                        voiceProfile = voiceProfile,
                        voiceLanguage = voiceLang,
                        voiceGender = voiceGender,
                        characterHistory = history
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
