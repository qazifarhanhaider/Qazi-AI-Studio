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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AiModelProvider
import com.example.localization.StudioStrings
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
fun ModelManagerScreen(
    strings: StudioStrings,
    models: List<AiModelProvider>,
    allowPaidProviders: Boolean,
    getLocalApiKey: (String) -> String,
    onSaveProvider: (AiModelProvider, String) -> Unit,
    onTestConnection: (AiModelProvider) -> Unit,
    onDeleteProvider: (String) -> Unit
) {
    var editingProvider by remember { mutableStateOf<AiModelProvider?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioSectionHeader(
                title = strings.modModelsTitle,
                subtitle = "Dynamic model registry (free-first; secrets stay local)",
                icon = Icons.Filled.Hub,
                trailing = {
                    OutlinedButton(
                        onClick = { editingProvider = AiModelProvider() },
                        modifier = Modifier.testTag("add_provider_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            )
        }

        item {
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (allowPaidProviders) {
                        "Paid providers are permitted by user preference. Free providers remain prioritized."
                    } else {
                        "Free-first safeguard active: Paid providers will never run without your permission in Settings."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (allowPaidProviders) AmberWarning else EmeraldSuccess
                )
            }
        }

        items(models, key = { it.id }) { model ->
            val hasKey = model.id.isNotBlank() && getLocalApiKey(model.id).isNotBlank()
            StudioGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(model.providerName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(model.modelName, style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioStatusBadge(
                            label = model.capability.uppercase(),
                            color = RoyalPurple
                        )
                        StudioStatusBadge(
                            label = model.pricingTier.uppercase(),
                            color = if (model.pricingTier == "paid") AmberWarning else EmeraldSuccess
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Endpoint: ${model.endpointUrl.ifBlank { "Not configured" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (model.usageLimitNote.isNotBlank()) {
                    Text(
                        text = "Limits: ${model.usageLimitNote}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = "Status: ${model.providerStatus.uppercase()} • Local API Key: ${if (hasKey) "Stored" else "None"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = when (model.providerStatus) {
                        "ready" -> EmeraldSuccess
                        "error" -> CoralError
                        else -> AmberWarning
                    }
                )
                if (model.lastError.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Error: ${model.lastError}", color = CoralError, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        IconButton(onClick = { editingProvider = model }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Configure provider", tint = Color.White)
                        }
                        IconButton(onClick = { onDeleteProvider(model.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete provider", tint = CoralError)
                        }
                    }
                    StudioGradientButton(
                        text = "Test Connection",
                        onClick = { onTestConnection(model) },
                        icon = Icons.Filled.NetworkCheck,
                        modifier = Modifier.width(175.dp)
                    )
                }
            }
        }
    }

    editingProvider?.let { current ->
        ProviderEditDialog(
            provider = current,
            existingKey = if (current.id.isNotBlank()) getLocalApiKey(current.id) else "",
            onDismiss = { editingProvider = null },
            onSave = { updated, key ->
                onSaveProvider(updated, key)
                editingProvider = null
            }
        )
    }
}

@Composable
private fun ProviderEditDialog(
    provider: AiModelProvider,
    existingKey: String,
    onDismiss: () -> Unit,
    onSave: (AiModelProvider, String) -> Unit
) {
    var name by remember { mutableStateOf(provider.providerName) }
    var modelName by remember { mutableStateOf(provider.modelName) }
    var capability by remember { mutableStateOf(provider.capability) }
    var endpoint by remember { mutableStateOf(provider.endpointUrl) }
    var pricing by remember { mutableStateOf(provider.pricingTier) }
    var limits by remember { mutableStateOf(provider.usageLimitNote) }
    var enabled by remember { mutableStateOf(provider.enabled) }
    var preferred by remember { mutableStateOf(provider.preferred) }
    var apiKey by remember { mutableStateOf(existingKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (provider.id.isBlank()) "Add AI Provider" else "Configure Provider") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Provider Name") }, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model Name") }, modifier = Modifier.fillMaxWidth()) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("story", "image", "voice", "video").forEach { cap ->
                            FilterChip(selected = capability == cap, onClick = { capability = cap }, label = { Text(cap) })
                        }
                    }
                }
                item { OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("API Endpoint URL") }, modifier = Modifier.fillMaxWidth()) }
                item {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (Local-Only Secure Store)") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("free", "freemium", "paid").forEach { tier ->
                            FilterChip(selected = pricing == tier, onClick = { pricing = tier }, label = { Text(tier) })
                        }
                    }
                }
                item { OutlinedTextField(value = limits, onValueChange = { limits = it }, label = { Text("Usage Limits / Notes") }, modifier = Modifier.fillMaxWidth()) }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enabled")
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Preferred for Capability")
                        Switch(checked = preferred, onCheckedChange = { preferred = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    provider.copy(
                        providerName = name,
                        modelName = modelName,
                        capability = capability,
                        endpointUrl = endpoint,
                        pricingTier = pricing,
                        usageLimitNote = limits,
                        enabled = enabled,
                        preferred = preferred
                    ),
                    apiKey
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
