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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.data.model.UserStudioProfile
import com.example.localization.StudioLang
import com.example.localization.StudioStrings
import com.example.ui.components.StudioGlassCard
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    strings: StudioStrings,
    language: StudioLang,
    profile: UserStudioProfile?,
    userEmail: String,
    onLanguageChange: (StudioLang) -> Unit,
    onSaveSettings: (String, String, String, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "Studio Creator") }
    var backendUrl by remember(profile?.backendUrl) { mutableStateOf(profile?.backendUrl ?: "") }
    var allowPaid by remember(profile?.allowPaidProviders) { mutableStateOf(profile?.allowPaidProviders ?: false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modSettingsTitle,
                subtitle = "Language, backend integration & account security",
                icon = Icons.Filled.Settings
            )
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioLang.entries.forEach { entry ->
                        FilterChip(
                            selected = language == entry,
                            onClick = { onLanguageChange(entry) },
                            label = { Text(entry.label) },
                            leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("lang_chip_${entry.code}")
                        )
                    }
                }
            }
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Creator & Backend Configuration", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Creator Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("Cloud Run / Cloud Functions Backend URL") },
                    placeholder = { Text("https://qazi-studio-backend.run.app") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Paid AI Providers", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("Required before invoking paid models (e.g. Blaze image/video endpoints)", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = allowPaid, onCheckedChange = { allowPaid = it })
                }
                Spacer(Modifier.height(12.dp))
                StudioGradientButton(
                    text = strings.saveLabel,
                    onClick = { onSaveSettings(displayName, language.code, backendUrl, allowPaid) },
                    icon = Icons.Filled.Save,
                    testTag = "save_settings_button"
                )
            }
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Backend API Contract", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = """
                        • POST /api/story/analyze
                        • POST /api/characters/generate
                        • POST /api/images/generate
                        • POST /api/videos/generate
                        • GET  /api/jobs/{jobId}
                        • POST /api/voices/generate
                        • POST /api/projects/save
                        • POST /api/export/render
                    """.trimIndent(),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Signed in as: ${userEmail.ifBlank { "Google Account" }}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CoralError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOutLabel, color = CoralError)
                }
            }
        }
    }
}
