package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.remote.ConnectionTestResult
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.FluxModelConfig
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SettingsUiState
import com.example.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var backendUrlInput by remember(uiState.settings.backendUrl) {
        mutableStateOf(uiState.settings.backendUrl)
    }
    var upscaleUrlInput by remember(uiState.settings.upscaleEndpointUrl) {
        mutableStateOf(uiState.settings.upscaleEndpointUrl)
    }
    var showWorkerSnippet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            onShowMessage(msg)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Cloudflare Worker Backend Configuration
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cloudflare Worker Backend",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (uiState.settings.isBackendConfigured) {
                                    EmeraldContainer
                                } else {
                                    AmberContainer
                                }
                            ) {
                                Text(
                                    text = if (uiState.settings.isBackendConfigured) {
                                        "CONFIGURED"
                                    } else {
                                        "PLACEHOLDER"
                                    },
                                    style = MonoBadgeStyle,
                                    color = if (uiState.settings.isBackendConfigured) {
                                        EmeraldOnContainer
                                    } else {
                                        AmberOnContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceElevated
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Zero client secrets",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "No Cloudflare API tokens or secrets are stored in this app. Your deployed Cloudflare Worker holds your AI binding securely at the edge.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = backendUrlInput,
                            onValueChange = { backendUrlInput = it },
                            label = { Text("Worker HTTPS URL") },
                            placeholder = { Text(FluxModelConfig.DEFAULT_BACKEND_PLACEHOLDER) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backend_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { viewModel.saveBackendUrl(backendUrlInput) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_backend_url_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF042229)
                                )
                            ) {
                                Icon(Icons.Default.Save, contentDescription = "Save URL")
                                Spacer(Modifier.width(6.dp))
                                Text("Save URL")
                            }

                            OutlinedButton(
                                onClick = { viewModel.testConnection(backendUrlInput) },
                                enabled = !uiState.isTestingConnection,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_connection_button")
                            ) {
                                if (uiState.isTestingConnection) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testing...")
                                } else {
                                    Icon(
                                        Icons.Default.NetworkCheck,
                                        contentDescription = "Test Worker connection"
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Test HTTPS")
                                }
                            }
                        }

                        uiState.connectionTestResult?.let { result ->
                            val isOk = result is ConnectionTestResult.Reachable
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isOk) EmeraldContainer else CoralContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isOk) {
                                            Icons.Default.CheckCircle
                                        } else {
                                            Icons.Default.WarningAmber
                                        },
                                        contentDescription = "Connection test status",
                                        tint = if (isOk) EmeraldSuccess else CoralOnContainer
                                    )
                                    Text(
                                        text = when (result) {
                                            is ConnectionTestResult.Reachable ->
                                                "${result.detail} (${result.latencyMs}ms)"
                                            is ConnectionTestResult.Unreachable ->
                                                result.reason
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isOk) EmeraldOnContainer else CoralOnContainer
                                    )
                                }
                            }
                        }

                        // Expandable Worker Reference Snippet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showWorkerSnippet = !showWorkerSnippet }
                                .padding(vertical = 4.dp)
                                .testTag("toggle_worker_guide"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = "Worker code guide",
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Cloudflare Worker Script Reference",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CyanPrimary
                                )
                            }
                            Icon(
                                imageVector = if (showWorkerSnippet) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = "Expand guide",
                                tint = CyanPrimary
                            )
                        }

                        AnimatedVisibility(visible = showWorkerSnippet) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ObsidianBackground,
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "worker.js (Cloudflare AI Binding)",
                                            style = MonoBadgeStyle,
                                            color = TextSecondary
                                        )
                                        IconButton(
                                            onClick = {
                                                clipboardManager.setText(
                                                    AnnotatedString(WORKER_REFERENCE_SCRIPT)
                                                )
                                                onShowMessage("Copied Worker script to clipboard")
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy Worker script",
                                                tint = CyanPrimary
                                            )
                                        }
                                    }
                                    Text(
                                        text = WORKER_REFERENCE_SCRIPT,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. FLUX.1 Schnell Image Settings
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "FLUX.1 Schnell Settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CyanContainer
                        ) {
                            Text(
                                text = "Model: ${FluxModelConfig.MODEL_ID}",
                                style = MonoBadgeStyle,
                                color = CyanOnContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Text(
                            text = "Aspect Ratio",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AspectRatioOption.entries.forEach { option ->
                                val selected = uiState.settings.aspectRatio == option
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectAspectRatio(option) },
                                    label = {
                                        Text("${option.label} (${option.dimensionText})")
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanContainer,
                                        selectedLabelColor = CyanOnContainer
                                    ),
                                    modifier = Modifier.testTag("aspect_ratio_${option.label}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Inference Steps (FLUX.1 Schnell: 1–8)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${uiState.settings.steps}",
                                style = MonoBadgeStyle,
                                color = CyanPrimary
                            )
                        }

                        Slider(
                            value = uiState.settings.steps.toFloat(),
                            onValueChange = { viewModel.setSteps(it.roundToInt()) },
                            valueRange = FluxModelConfig.MIN_STEPS.toFloat()..FluxModelConfig.MAX_STEPS.toFloat(),
                            steps = (FluxModelConfig.MAX_STEPS - FluxModelConfig.MIN_STEPS) - 1,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanPrimary,
                                activeTrackColor = CyanPrimary
                            ),
                            modifier = Modifier.testTag("steps_slider")
                        )

                        Text(
                            text = "Actual generated dimensions are verified from decoded image headers (no synthetic 2K/4K labels).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }

            // 3. Queue & Storage Preferences
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Queue & Storage",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )

                        Text(
                            text = "Concurrent Requests",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                1 to "1 (Sequential)",
                                2 to "2 (Parallel)",
                                3 to "3 (Fast)"
                            ).forEach { (value, label) ->
                                FilterChip(
                                    selected = uiState.settings.concurrency == value,
                                    onClick = { viewModel.setConcurrency(value) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanContainer,
                                        selectedLabelColor = CyanOnContainer
                                    ),
                                    modifier = Modifier.testTag("concurrency_$value")
                                )
                            }
                        }

                        Text(
                            text = "Request Timeout",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60, 90, 120).forEach { seconds ->
                                FilterChip(
                                    selected = uiState.settings.timeoutSeconds == seconds,
                                    onClick = { viewModel.setTimeoutSeconds(seconds) },
                                    label = { Text("${seconds}s") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanContainer,
                                        selectedLabelColor = CyanOnContainer
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-save to Device Pictures",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Also export each completed image to Pictures/BulkImageGeneratorAI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = uiState.settings.autoSaveToGallery,
                                onCheckedChange = { viewModel.setAutoSaveToGallery(it) },
                                modifier = Modifier.testTag("auto_save_switch")
                            )
                        }
                    }
                }
            }

            // 4. Optional Upscaling Service (only active when configured)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Optional Upscaling Service",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (uiState.settings.isUpscaleConfigured) "ENABLED" else "OFF",
                                style = MonoBadgeStyle,
                                color = if (uiState.settings.isUpscaleConfigured) {
                                    EmeraldSuccess
                                } else {
                                    TextMuted
                                }
                            )
                        }
                        Text(
                            text = "Leave blank if you do not have an upscaling backend. The Upscale button only appears in the Gallery when a real HTTPS upscaling endpoint is configured.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = upscaleUrlInput,
                            onValueChange = { upscaleUrlInput = it },
                            label = { Text("Upscale HTTPS Endpoint (Optional)") },
                            placeholder = { Text("https://your-upscaler.example.com/upscale") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upscale_url_input")
                        )
                        OutlinedButton(
                            onClick = { viewModel.saveUpscaleEndpoint(upscaleUrlInput) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_upscale_url_button")
                        ) {
                            Text(
                                if (upscaleUrlInput.isBlank()) "Clear Upscaling Service" else "Save Upscale Endpoint"
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val WORKER_REFERENCE_SCRIPT = """export default {
  async fetch(request, env) {
    if (request.method === "GET") {
      return Response.json({ ok: true, model: "@cf/black-forest-labs/flux-1-schnell" });
    }
    if (request.method !== "POST") {
      return new Response("Method Not Allowed", { status: 405 });
    }
    const body = await request.json();
    const response = await env.AI.run("@cf/black-forest-labs/flux-1-schnell", {
      prompt: body.prompt,
      steps: Math.min(Math.max(Number(body.steps || 4), 1), 8)
    });
    return Response.json(response);
  }
};"""
