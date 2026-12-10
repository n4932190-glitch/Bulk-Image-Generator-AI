package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.entity.GenerationTaskEntity
import com.example.domain.model.BatchStatus
import com.example.domain.model.FluxModelConfig
import com.example.domain.model.TaskStatus
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCounterLarge
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    onNavigateToPrompts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            onShowMessage(message)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startNewBatch()
    }

    fun launchStartWithOptionalNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.startNewBatch()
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
            item {
                StudioHeroCard(
                    isBackendConfigured = uiState.settings.isBackendConfigured,
                    backendUrl = uiState.settings.backendUrl,
                    onConfigureClick = onNavigateToSettings
                )
            }

            item {
                BatchOverviewAndControlsCard(
                    uiState = uiState,
                    onStartClick = { launchStartWithOptionalNotificationPermission() },
                    onPauseClick = { viewModel.pauseBatch() },
                    onResumeClick = { viewModel.resumeBatch() },
                    onCancelClick = { viewModel.cancelBatch() },
                    onRetryFailedClick = { viewModel.retryFailed() },
                    onEditPromptsClick = onNavigateToPrompts
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Generation Queue",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (uiState.tasks.isNotEmpty()) {
                        Text(
                            text = "${uiState.completedCount}/${uiState.totalCount} done",
                            style = MonoBadgeStyle,
                            color = CyanPrimary
                        )
                    }
                }
            }

            if (uiState.tasks.isEmpty()) {
                item {
                    EmptyQueueCard(
                        promptCount = uiState.activePromptCount,
                        onNavigateToPrompts = onNavigateToPrompts
                    )
                }
            } else {
                items(
                    items = uiState.tasks,
                    key = { it.id }
                ) { task ->
                    QueueTaskRow(
                        task = task,
                        onRetryTask = { viewModel.retrySingleTask(task.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioHeroCard(
    isBackendConfigured: Boolean,
    backendUrl: String,
    onConfigureClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onConfigureClick)
            .testTag("backend_status_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBackendConfigured) ObsidianBorder else AmberSecondary.copy(alpha = 0.5f)
        ),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero),
                contentDescription = "Studio abstract background",
                contentScale = ContentScale.Crop,
                alpha = 0.35f,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ObsidianBackground.copy(alpha = 0.55f),
                                ObsidianSurface.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bulk Image Generator AI",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = FluxModelConfig.MODEL_ID,
                            style = MonoBadgeStyle,
                            color = CyanPrimary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isBackendConfigured) EmeraldContainer else AmberContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isBackendConfigured) {
                                    Icons.Default.CloudDone
                                } else {
                                    Icons.Default.CloudOff
                                },
                                contentDescription = if (isBackendConfigured) {
                                    "Worker configured"
                                } else {
                                    "Worker URL required"
                                },
                                tint = if (isBackendConfigured) EmeraldSuccess else AmberSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isBackendConfigured) "Worker Ready" else "Setup URL",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isBackendConfigured) EmeraldOnContainer else AmberOnContainer
                            )
                        }
                    }
                }

                Text(
                    text = if (isBackendConfigured) {
                        "Endpoint: $backendUrl"
                    } else {
                        "Cloudflare Worker HTTPS URL is not set. Tap to configure your deployed Worker in Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BatchOverviewAndControlsCard(
    uiState: HomeUiState,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onCancelClick: () -> Unit,
    onRetryFailedClick: () -> Unit,
    onEditPromptsClick: () -> Unit
) {
    val total = uiState.totalCount
    val completed = uiState.completedCount
    val progressFraction = if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        label = "batch_progress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.activeList?.name ?: "Active Prompt List",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.activePromptCount} prompt(s) • ${uiState.settings.aspectRatio.label} (${uiState.settings.aspectRatio.dimensionText}) • ${uiState.settings.steps} steps • ${uiState.settings.concurrency}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                BatchStatusBadge(status = uiState.batchStatus)
            }

            // Progress Counter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$completed",
                        style = MonoCounterLarge,
                        color = CyanPrimary,
                        modifier = Modifier.testTag("progress_completed_count")
                    )
                    Text(
                        text = " / $total",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoCounterLarge.fontFamily),
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                Text(
                    text = "${(progressFraction * 100).toInt()}%",
                    style = MonoBadgeStyle,
                    color = TextSecondary
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = when (uiState.batchStatus) {
                    BatchStatus.PAUSED -> AmberSecondary
                    BatchStatus.CANCELLED -> CoralError
                    BatchStatus.COMPLETED -> EmeraldSuccess
                    else -> CyanPrimary
                },
                trackColor = ObsidianSurfaceElevated,
                strokeCap = StrokeCap.Round
            )

            // Status Counts Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatPill(
                    label = "Completed",
                    count = uiState.completedCount,
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldOnContainer,
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    label = "Pending",
                    count = uiState.pendingCount,
                    containerColor = AmberContainer,
                    contentColor = AmberOnContainer,
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    label = "Failed",
                    count = uiState.failedCount,
                    containerColor = CoralContainer,
                    contentColor = CoralOnContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            // Control Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (uiState.batchStatus) {
                    BatchStatus.RUNNING -> {
                        Button(
                            onClick = onPauseClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_batch_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberSecondary,
                                contentColor = Color(0xFF1E1400)
                            )
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause")
                            Spacer(Modifier.width(6.dp))
                            Text("Pause")
                        }
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_batch_button"),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralOnContainer)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = "Cancel")
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }

                    BatchStatus.PAUSED -> {
                        Button(
                            onClick = onResumeClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("resume_batch_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = Color(0xFF03232A)
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume")
                            Spacer(Modifier.width(6.dp))
                            Text("Resume")
                        }
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_batch_button"),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralOnContainer)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = "Cancel")
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }

                    BatchStatus.IDLE, BatchStatus.COMPLETED, BatchStatus.CANCELLED -> {
                        Button(
                            onClick = {
                                if (uiState.activePromptCount == 0) {
                                    onEditPromptsClick()
                                } else {
                                    onStartClick()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("start_batch_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = Color(0xFF03232A)
                            )
                        ) {
                            Icon(
                                imageVector = if (uiState.activePromptCount == 0) {
                                    Icons.AutoMirrored.Filled.ArrowForward
                                } else {
                                    Icons.Default.PlayArrow
                                },
                                contentDescription = "Start batch"
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.activePromptCount == 0) {
                                    "Add Prompts"
                                } else {
                                    "Start Bulk Generation (${uiState.activePromptCount})"
                                }
                            )
                        }
                    }
                }
            }

            if (uiState.failedCount > 0 && uiState.batchStatus != BatchStatus.RUNNING) {
                FilledTonalButton(
                    onClick = onRetryFailedClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_failed_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CoralContainer,
                        contentColor = CoralOnContainer
                    )
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry failed")
                    Spacer(Modifier.width(8.dp))
                    Text("Retry ${uiState.failedCount} Failed Prompt(s)")
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoBadgeStyle.fontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun BatchStatusBadge(status: BatchStatus) {
    val (bg, fg, label) = when (status) {
        BatchStatus.IDLE -> Triple(ObsidianSurfaceElevated, TextSecondary, "IDLE")
        BatchStatus.RUNNING -> Triple(CyanContainer, CyanOnContainer, "RUNNING")
        BatchStatus.PAUSED -> Triple(AmberContainer, AmberOnContainer, "PAUSED")
        BatchStatus.COMPLETED -> Triple(EmeraldContainer, EmeraldOnContainer, "DONE")
        BatchStatus.CANCELLED -> Triple(CoralContainer, CoralOnContainer, "CANCELLED")
    }
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(
            text = label,
            style = MonoBadgeStyle,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyQueueCard(
    promptCount: Int,
    onNavigateToPrompts: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(CyanContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = "Queue ready",
                    tint = CyanPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = if (promptCount > 0) {
                    "Ready to generate $promptCount image(s)"
                } else {
                    "No batch queued yet"
                },
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = if (promptCount > 0) {
                    "Tap Start Bulk Generation above to process your prompts with FLUX.1 Schnell."
                } else {
                    "Paste up to 200 prompts or import a TXT file in the Prompts tab."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            if (promptCount == 0) {
                OutlinedButton(
                    onClick = onNavigateToPrompts,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(48.dp)
                        .testTag("empty_queue_go_prompts")
                ) {
                    Text("Open Prompt Manager")
                }
            }
        }
    }
}

@Composable
private fun QueueTaskRow(
    task: GenerationTaskEntity,
    onRetryTask: () -> Unit
) {
    val taskStatus = runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.PENDING)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (taskStatus == TaskStatus.FAILED) CoralError.copy(alpha = 0.45f) else ObsidianBorder
        ),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianSurfaceElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "#${task.promptNumber.toString().padStart(3, '0')}",
                    style = MonoBadgeStyle,
                    color = CyanPrimary
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.promptText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                when (taskStatus) {
                    TaskStatus.COMPLETED -> {
                        Text(
                            text = "Generated ${task.width}×${task.height} • ${task.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                    }
                    TaskStatus.GENERATING -> {
                        Text(
                            text = task.errorMessage ?: "Generating via Cloudflare Workers AI...",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPrimary
                        )
                    }
                    TaskStatus.FAILED -> {
                        Text(
                            text = task.errorMessage ?: "Generation failed",
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralOnContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TaskStatus.PENDING -> {
                        Text(
                            text = "Pending in queue",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    TaskStatus.CANCELLED -> {
                        Text(
                            text = "Cancelled",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            when (taskStatus) {
                TaskStatus.GENERATING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = CyanPrimary,
                        strokeWidth = 2.5.dp
                    )
                }
                TaskStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                }
                TaskStatus.FAILED -> {
                    IconButton(
                        onClick = onRetryTask,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("retry_task_${task.promptNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry prompt ${task.promptNumber}",
                            tint = CoralOnContainer
                        )
                    }
                }
                TaskStatus.PENDING -> {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = "Pending",
                        tint = AmberSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                TaskStatus.CANCELLED -> {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Cancelled",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
