package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.PromptItemEntity
import com.example.data.repository.PromptRepository
import com.example.domain.model.FluxModelConfig
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.PromptsUiState
import com.example.ui.viewmodel.PromptsViewModel

@Composable
fun PromptsScreen(
    uiState: PromptsUiState,
    viewModel: PromptsViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var showBulkPasteDialog by remember { mutableStateOf(false) }
    var showAddSingleDialog by remember { mutableStateOf(false) }
    var editingPrompt by remember { mutableStateOf<PromptItemEntity?>(null) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var showRenameListDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showListsDropdown by remember { mutableStateOf(false) }
    var replaceOnTxtImport by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            onShowMessage(msg)
        }
    }

    val txtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromTxtFile(context, uri, replaceExisting = replaceOnTxtImport)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SavedListSelectorCard(
                    uiState = uiState,
                    showDropdown = showListsDropdown,
                    onToggleDropdown = { showListsDropdown = it },
                    onSelectList = {
                        viewModel.selectList(it)
                        showListsDropdown = false
                    },
                    onCreateListClick = { showCreateListDialog = true },
                    onRenameListClick = { showRenameListDialog = true },
                    onDeleteListClick = { viewModel.deleteActiveList() }
                )
            }

            item {
                PromptActionsCard(
                    promptCount = uiState.prompts.size,
                    onPasteBulkClick = { showBulkPasteDialog = true },
                    onImportTxtClick = {
                        replaceOnTxtImport = false
                        txtPickerLauncher.launch(arrayOf("text/plain", "text/*"))
                    },
                    onAddSingleClick = { showAddSingleDialog = true },
                    onClearAllClick = { showClearConfirmDialog = true }
                )
            }

            if (uiState.prompts.isEmpty()) {
                item {
                    EmptyPromptsCard(
                        onPasteBulkClick = { showBulkPasteDialog = true },
                        onImportTxtClick = {
                            replaceOnTxtImport = false
                            txtPickerLauncher.launch(arrayOf("text/plain", "text/*"))
                        }
                    )
                }
            } else {
                items(
                    items = uiState.prompts,
                    key = { it.id }
                ) { item ->
                    PromptItemRow(
                        item = item,
                        onEditClick = { editingPrompt = item },
                        onDeleteClick = { viewModel.deletePrompt(item.id) }
                    )
                }
            }
        }
    }

    if (showBulkPasteDialog) {
        BulkPasteDialog(
            currentCount = uiState.prompts.size,
            onDismiss = { showBulkPasteDialog = false },
            onConfirm = { rawText, replace ->
                viewModel.importBulkText(rawText, replace)
                showBulkPasteDialog = false
            }
        )
    }

    if (showAddSingleDialog) {
        SinglePromptDialog(
            title = "Add Prompt",
            initialText = "",
            confirmLabel = "Add",
            onDismiss = { showAddSingleDialog = false },
            onConfirm = { text ->
                viewModel.addSinglePrompt(text)
                showAddSingleDialog = false
            }
        )
    }

    editingPrompt?.let { target ->
        SinglePromptDialog(
            title = "Edit Prompt #${target.promptNumber}",
            initialText = target.text,
            confirmLabel = "Save",
            onDismiss = { editingPrompt = null },
            onConfirm = { newText ->
                viewModel.updatePrompt(target.id, newText)
                editingPrompt = null
            }
        )
    }

    if (showCreateListDialog) {
        ListNameDialog(
            title = "New Prompt List",
            initialName = "Batch List #${uiState.lists.size + 1}",
            confirmLabel = "Create",
            onDismiss = { showCreateListDialog = false },
            onConfirm = { name ->
                viewModel.createList(name)
                showCreateListDialog = false
            }
        )
    }

    if (showRenameListDialog) {
        ListNameDialog(
            title = "Rename Prompt List",
            initialName = uiState.activeList?.name.orEmpty(),
            confirmLabel = "Save",
            onDismiss = { showRenameListDialog = false },
            onConfirm = { name ->
                viewModel.renameActiveList(name)
                showRenameListDialog = false
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear all prompts?") },
            text = {
                Text("This removes all ${uiState.prompts.size} prompt(s) from \"${uiState.activeList?.name ?: "this list"}\". Already generated images in Gallery are preserved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllPrompts()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SavedListSelectorCard(
    uiState: PromptsUiState,
    showDropdown: Boolean,
    onToggleDropdown: (Boolean) -> Unit,
    onSelectList: (Long) -> Unit,
    onCreateListClick: () -> Unit,
    onRenameListClick: () -> Unit,
    onDeleteListClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                            .clickable { onToggleDropdown(true) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("prompt_list_selector"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SAVED PROMPT LIST",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = uiState.activeList?.name ?: "Loading...",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = "Switch prompt list",
                            tint = CyanPrimary
                        )
                    }

                    DropdownMenu(
                        expanded = showDropdown,
                        onDismissRequest = { onToggleDropdown(false) }
                    ) {
                        uiState.lists.forEach { list ->
                            DropdownMenuItem(
                                text = { Text(list.name) },
                                onClick = { onSelectList(list.id) }
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = onCreateListClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("new_list_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create new prompt list",
                        tint = CyanPrimary
                    )
                }

                IconButton(
                    onClick = onRenameListClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rename_list_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DriveFileRenameOutline,
                        contentDescription = "Rename prompt list",
                        tint = TextSecondary
                    )
                }

                IconButton(
                    onClick = onDeleteListClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_list_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete prompt list",
                        tint = CoralOnContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun PromptActionsCard(
    promptCount: Int,
    onPasteBulkClick: () -> Unit,
    onImportTxtClick: () -> Unit,
    onAddSingleClick: () -> Unit,
    onClearAllClick: () -> Unit
) {
    val ratio = (promptCount.toFloat() / FluxModelConfig.MAX_PROMPTS_PER_BATCH.toFloat()).coerceIn(0f, 1f)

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Batch Capacity",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = "$promptCount / ${FluxModelConfig.MAX_PROMPTS_PER_BATCH} prompts",
                    style = MonoBadgeStyle,
                    color = if (promptCount >= FluxModelConfig.MAX_PROMPTS_PER_BATCH) {
                        CoralOnContainer
                    } else {
                        CyanPrimary
                    },
                    modifier = Modifier.testTag("prompt_count_badge")
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = CyanPrimary,
                trackColor = ObsidianSurfaceElevated,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPasteBulkClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("paste_bulk_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = Color(0xFF042229)
                    )
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste bulk prompts")
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Bulk")
                }

                FilledTonalButton(
                    onClick = onImportTxtClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_txt_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Import TXT file")
                    Spacer(Modifier.width(6.dp))
                    Text("Import TXT")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddSingleClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_single_prompt_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add prompt")
                    Spacer(Modifier.width(6.dp))
                    Text("Add One")
                }

                OutlinedButton(
                    onClick = onClearAllClick,
                    enabled = promptCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clear_prompts_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralOnContainer)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear all")
                    Spacer(Modifier.width(6.dp))
                    Text("Clear All")
                }
            }
        }
    }
}

@Composable
private fun EmptyPromptsCard(
    onPasteBulkClick: () -> Unit,
    onImportTxtClick: () -> Unit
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
            Icon(
                imageVector = Icons.Default.FormatListNumbered,
                contentDescription = "Empty prompts",
                tint = CyanPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "No prompts in this list yet",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = "Paste up to 200 image prompts (one prompt per line) or import a .txt file.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Button(onClick = onPasteBulkClick) {
                    Text("Paste Prompts")
                }
                OutlinedButton(onClick = onImportTxtClick) {
                    Text("Select TXT")
                }
            }
        }
    }
}

@Composable
private fun PromptItemRow(
    item: PromptItemEntity,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prompt_item_${item.promptNumber}"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyanContainer)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = item.promptNumber.toString().padStart(3, '0'),
                    style = MonoBadgeStyle,
                    color = CyanPrimary
                )
            }

            Text(
                text = item.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onEditClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("edit_prompt_${item.promptNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit prompt ${item.promptNumber}",
                    tint = TextSecondary
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_prompt_${item.promptNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete prompt ${item.promptNumber}",
                    tint = CoralOnContainer
                )
            }
        }
    }
}

@Composable
private fun BulkPasteDialog(
    currentCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (rawText: String, replaceExisting: Boolean) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(currentCount == 0) }
    val detectedCount = remember(text) { PromptRepository.parsePromptLines(text).size }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste Bulk Prompts") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter one prompt per line (max ${FluxModelConfig.MAX_PROMPTS_PER_BATCH} per batch). Detected: $detectedCount line(s).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .testTag("bulk_paste_input"),
                    placeholder = {
                        Text(
                            "A cyberpunk neon street in Tokyo at night\n" +
                                "Isometric cozy mountain cabin at sunrise\n" +
                                "Studio product shot of matte black headphones"
                        )
                    }
                )
                if (currentCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Replace existing ($currentCount)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Switch(
                            checked = replaceExisting,
                            onCheckedChange = { replaceExisting = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text, replaceExisting) },
                enabled = detectedCount > 0,
                modifier = Modifier.testTag("confirm_bulk_paste_button")
            ) {
                Text("Import ($detectedCount)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SinglePromptDialog(
    title: String,
    initialText: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("single_prompt_input"),
                minLines = 3,
                maxLines = 6,
                label = { Text("Image prompt") }
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("confirm_single_prompt_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ListNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("List name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
