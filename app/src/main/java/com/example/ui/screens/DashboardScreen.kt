package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StoryScene
import com.example.data.model.StudioCharacter
import com.example.data.model.StudioModuleRoute
import com.example.data.model.StudioProject
import com.example.localization.StudioStrings
import com.example.ui.components.StudioGlassCard
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStatusBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.StudioHeroScrim
import com.example.ui.theme.StudioPurpleBlueGradient
import com.example.ui.theme.TextSecondary

private data class DashboardModuleCard(
    val route: StudioModuleRoute,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val badge: String? = null
)

@Composable
fun DashboardScreen(
    strings: StudioStrings,
    activeProject: StudioProject?,
    scenes: List<StoryScene>,
    characters: List<StudioCharacter>,
    onNavigate: (StudioModuleRoute) -> Unit,
    onQuickCreateProject: () -> Unit
) {
    val approvedScenes = scenes.count { it.approvalStatus == "approved" }
    val modules = listOf(
        DashboardModuleCard(
            route = StudioModuleRoute.STORY_CREATOR,
            title = strings.modStoryTitle,
            description = strings.modStoryDesc,
            icon = Icons.Filled.AutoStories,
            accent = RoyalPurple,
            badge = if (scenes.isNotEmpty()) "${scenes.size} scenes" else null
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.CHARACTER_CREATOR,
            title = strings.modCharacterTitle,
            description = strings.modCharacterDesc,
            icon = Icons.Filled.PersonPin,
            accent = ElectricBlue,
            badge = if (characters.isNotEmpty()) "${characters.size}" else null
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.IMAGE_GENERATOR,
            title = strings.modImageTitle,
            description = strings.modImageDesc,
            icon = Icons.Filled.Brush,
            accent = Color(0xFFA855F7),
            badge = if (scenes.isNotEmpty()) "$approvedScenes/${scenes.size}" else null
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.VIDEO_GENERATOR,
            title = strings.modVideoTitle,
            description = strings.modVideoDesc,
            icon = Icons.Filled.Videocam,
            accent = Color(0xFF06B6D4)
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.VOICE_STUDIO,
            title = strings.modVoiceTitle,
            description = strings.modVoiceDesc,
            icon = Icons.Filled.RecordVoiceOver,
            accent = EmeraldSuccess
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.VIDEO_EDITOR,
            title = strings.modEditorTitle,
            description = strings.modEditorDesc,
            icon = Icons.Filled.MovieFilter,
            accent = AmberWarning
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.MY_PROJECTS,
            title = strings.modProjectsTitle,
            description = strings.modProjectsDesc,
            icon = Icons.Filled.FolderCopy,
            accent = ElectricBlue
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.MODEL_MANAGER,
            title = strings.modModelsTitle,
            description = strings.modModelsDesc,
            icon = Icons.Filled.Hub,
            accent = RoyalPurple
        ),
        DashboardModuleCard(
            route = StudioModuleRoute.SETTINGS,
            title = strings.modSettingsTitle,
            description = strings.modSettingsDesc,
            icon = Icons.Filled.Settings,
            accent = TextSecondary
        )
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 165.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "Qazi AI Studio Hero",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioHeroScrim)
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    StudioStatusBadge(label = strings.studioSubtitle, color = ElectricBlue)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                if (activeProject != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.activeProjectLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                            Text(
                                text = activeProject.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StudioStatusBadge(
                            label = activeProject.workflowStage.uppercase(),
                            color = RoyalPurple
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val progress = if (scenes.isEmpty()) 0.1f else ((approvedScenes.toFloat() / scenes.size.toFloat()).coerceIn(0.15f, 1f))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = ElectricBlue,
                        trackColor = ObsidianSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${scenes.size} scenes • ${activeProject.aspectRatio} • ${activeProject.language.uppercase()} • ${activeProject.totalDurationSec}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                } else {
                    Text(
                        text = strings.noActiveProject,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(Modifier.height(10.dp))
                    StudioGradientButton(
                        text = strings.createFirstProject,
                        onClick = onQuickCreateProject,
                        icon = Icons.Filled.AutoStories,
                        testTag = "dashboard_create_project_button"
                    )
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            StudioSectionHeader(title = strings.studioModulesHeading)
        }

        items(modules, key = { it.route.route }) { mod ->
            StudioGlassCard(
                onClick = { onNavigate(mod.route) },
                testTag = "module_${mod.route.route}",
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(mod.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = mod.icon,
                            contentDescription = mod.title,
                            tint = mod.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (mod.badge != null) {
                        StudioStatusBadge(label = mod.badge, color = mod.accent)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = mod.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = mod.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
