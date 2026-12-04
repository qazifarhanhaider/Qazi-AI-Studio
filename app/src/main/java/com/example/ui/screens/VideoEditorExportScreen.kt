package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.media.MediaFileManager
import com.example.data.model.ExportConfig
import com.example.data.model.StoryScene
import com.example.data.model.StudioProject
import com.example.data.model.TimelineClip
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
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun VideoEditorExportScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    timelineClips: List<TimelineClip>,
    exportState: UiState<String>,
    exportProgress: Pair<Int, String>,
    onSyncFromScenes: (List<StoryScene>) -> Unit,
    onUpdateClip: (Int, (TimelineClip) -> TimelineClip) -> Unit,
    onMoveClip: (Int, Int) -> Unit,
    onSplitClip: (Int) -> Unit,
    onMergeClip: (Int) -> Unit,
    onRenderMp4: (StudioProject, ExportConfig) -> Unit,
    onSaveToGallery: (String, String) -> Unit
) {
    val context = LocalContext.current
    val mediaManager = remember { MediaFileManager(context) }

    var selectedClipIdx by remember { mutableStateOf(0) }
    var aspectRatio by remember(activeProject?.id) { mutableStateOf(activeProject?.aspectRatio ?: "16:9") }
    var resolution by remember { mutableStateOf("1080p") }
    var includeSubtitles by remember { mutableStateOf(true) }
    var includeNarration by remember { mutableStateOf(true) }
    var voiceVolume by remember { mutableFloatStateOf(1.0f) }
    var musicVolume by remember { mutableFloatStateOf(0.25f) }
    var bgMusicLabel by remember { mutableStateOf("None") }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            bgMusicLabel = uri.lastPathSegment ?: "Music Track Selected"
        }
    }

    LaunchedEffect(activeProject?.id, scenes.size) {
        if (timelineClips.isEmpty() && scenes.isNotEmpty()) {
            onSyncFromScenes(scenes)
        }
    }

    val exportedPath = when (exportState) {
        is UiState.Success -> exportState.data
        else -> activeProject?.exportedVideoPath.orEmpty()
    }
    val hasExportedVideo = exportedPath.isNotBlank() && File(exportedPath).exists()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modEditorTitle,
                subtitle = "Multi-track timeline, subtitles, transitions & MP4 export",
                icon = Icons.Filled.MovieFilter,
                trailing = {
                    if (scenes.isNotEmpty()) {
                        OutlinedButton(onClick = { onSyncFromScenes(scenes) }) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }
                }
            )
        }

        if (activeProject == null) {
            item {
                StudioEmptyState(
                    icon = Icons.Filled.MovieFilter,
                    title = strings.noActiveProject,
                    description = "Select or create a project first to edit its timeline and render MP4."
                )
            }
        } else {
            // Playback Preview Window
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Playback Preview", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasExportedVideo) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                                        setVideoPath(exportedPath)
                                        start()
                                    }
                                },
                                update = { view ->
                                    if (view.tag != exportedPath) {
                                        view.tag = exportedPath
                                        view.setVideoPath(exportedPath)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val activeClip = timelineClips.getOrNull(selectedClipIdx)
                            if (activeClip != null && activeClip.imagePath.isNotBlank() && File(activeClip.imagePath).exists()) {
                                AsyncImage(
                                    model = File(activeClip.imagePath),
                                    contentDescription = "Preview frame",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("Select a clip or render MP4 to preview", color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Multi-Track Timeline Strip
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multi-Track Timeline (${timelineClips.size} clips)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        StudioStatusBadge(
                            label = "${timelineClips.sumOf { (it.trimEndSec - it.trimStartSec).toInt().coerceAtLeast(1) }}s",
                            color = ElectricBlue
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    if (timelineClips.isEmpty()) {
                        Text("No timeline clips yet. Analyze a story or sync scenes.", color = TextSecondary)
                    } else {
                        // Video Track
                        Text("TRACK 1 • VIDEO / FRAMES", style = MaterialTheme.typography.labelSmall, color = RoyalPurple)
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(timelineClips) { idx, clip ->
                                val isSel = idx == selectedClipIdx
                                StudioGlassCard(
                                    onClick = { selectedClipIdx = idx },
                                    modifier = Modifier.width(140.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${clip.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSel) ElectricBlue else Color.White,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${"%.1f".format(clip.trimEndSec - clip.trimStartSec)}s • ${clip.transitionType}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "TRACK 2 • VOICEOVER (${timelineClips.count { it.audioPath.isNotBlank() }} clips) | TRACK 3 • MUSIC ($bgMusicLabel)",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Background Music Track")
                        }
                    }
                }
            }

            // Selected Clip Controls (Trim, Split, Merge, Reorder, Subtitle, Transition)
            val selClip = timelineClips.getOrNull(selectedClipIdx)
            if (selClip != null) {
                item {
                    StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Edit Clip #${selectedClipIdx + 1}: ${selClip.title}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = "Trim Range: ${"%.1f".format(selClip.trimStartSec)}s - ${"%.1f".format(selClip.trimEndSec)}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Slider(
                            value = selClip.trimEndSec,
                            onValueChange = { endVal ->
                                onUpdateClip(selectedClipIdx) { it.copy(trimEndSec = endVal.coerceAtLeast(it.trimStartSec + 1f)) }
                            },
                            valueRange = 1f..selClip.durationSec.toFloat().coerceAtLeast(2f)
                        )

                        OutlinedTextField(
                            value = selClip.subtitleText,
                            onValueChange = { txt -> onUpdateClip(selectedClipIdx) { it.copy(subtitleText = txt) } },
                            label = { Text("Subtitle / Text Overlay") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Crossfade", "Dissolve", "Cut").forEach { tr ->
                                FilterChip(
                                    selected = selClip.transitionType == tr,
                                    onClick = { onUpdateClip(selectedClipIdx) { it.copy(transitionType = tr) } },
                                    label = { Text(tr) }
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (selectedClipIdx > 0) {
                                        onMoveClip(selectedClipIdx, selectedClipIdx - 1)
                                        selectedClipIdx--
                                    }
                                },
                                enabled = selectedClipIdx > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move clip left", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    if (selectedClipIdx < timelineClips.lastIndex) {
                                        onMoveClip(selectedClipIdx, selectedClipIdx + 1)
                                        selectedClipIdx++
                                    }
                                },
                                enabled = selectedClipIdx < timelineClips.lastIndex
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move clip right", tint = Color.White)
                            }
                            OutlinedButton(onClick = { onSplitClip(selectedClipIdx) }) {
                                Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Split")
                            }
                            OutlinedButton(
                                onClick = { onMergeClip(selectedClipIdx) },
                                enabled = selectedClipIdx < timelineClips.lastIndex
                            ) {
                                Icon(Icons.AutoMirrored.Filled.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Merge")
                            }
                        }
                    }
                }
            }

            // Final MP4 Export Pipeline
            item {
                StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Final MP4 Export Pipeline", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("9:16", "16:9", "1:1").forEach { ar ->
                            FilterChip(selected = aspectRatio == ar, onClick = { aspectRatio = ar }, label = { Text(ar) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("720p", "1080p", "4K").forEach { res ->
                            FilterChip(selected = resolution == res, onClick = { resolution = res }, label = { Text(res) })
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Burn-in Subtitles", color = Color.White)
                        Switch(checked = includeSubtitles, onCheckedChange = { includeSubtitles = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Include Voice Tracks", color = Color.White)
                        Switch(checked = includeNarration, onCheckedChange = { includeNarration = it })
                    }

                    Text("Voice Volume: ${(voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Slider(value = voiceVolume, onValueChange = { voiceVolume = it }, valueRange = 0f..1f)
                    Text("Music Volume: ${(musicVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Slider(value = musicVolume, onValueChange = { musicVolume = it }, valueRange = 0f..1f)

                    Spacer(Modifier.height(10.dp))
                    StudioGradientButton(
                        text = if (exportState is UiState.Loading) "Rendering MP4..." else strings.exportMp4Btn,
                        onClick = {
                            onRenderMp4(
                                activeProject,
                                ExportConfig(
                                    aspectRatio = aspectRatio,
                                    resolution = resolution,
                                    includeNarration = includeNarration,
                                    includeSubtitles = includeSubtitles,
                                    voiceVolume = voiceVolume,
                                    musicVolume = musicVolume
                                )
                            )
                        },
                        icon = Icons.Filled.Movie,
                        enabled = exportState !is UiState.Loading && timelineClips.isNotEmpty(),
                        testTag = "export_mp4_button"
                    )

                    if (exportState is UiState.Loading) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (exportProgress.first / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = ElectricBlue
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("${exportProgress.first}% • ${exportProgress.second}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                    } else if (exportState is UiState.Error) {
                        Spacer(Modifier.height(8.dp))
                        Text(exportState.message, color = CoralError)
                    }

                    if (hasExportedVideo) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onSaveToGallery(exportedPath, activeProject.title) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = mediaManager.buildShareVideoIntent(File(exportedPath))
                                    context.startActivity(android.content.Intent.createChooser(shareIntent, "Share Movie"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.shareLabel)
                            }
                        }
                    }
                }
            }
        }
    }
}
