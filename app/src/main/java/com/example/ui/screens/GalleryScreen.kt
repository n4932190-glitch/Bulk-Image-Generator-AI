package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.GeneratedImageEntity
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.GalleryUiState
import com.example.ui.viewmodel.GalleryViewModel
import java.io.File

@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    viewModel: GalleryViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var previewImage by remember { mutableStateOf<GeneratedImageEntity?>(null) }
    var pendingLegacySaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var safZipSelectedOnly by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            onShowMessage(msg)
        }
    }

    // Keep preview synced if image gets upscaled or deleted
    LaunchedEffect(uiState.images) {
        val current = previewImage ?: return@LaunchedEffect
        val refreshed = uiState.images.firstOrNull { it.id == current.id }
        previewImage = refreshed
    }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingLegacySaveAction?.invoke()
        } else {
            onShowMessage("Storage permission is required on Android 9 and below to save to Pictures.")
        }
        pendingLegacySaveAction = null
    }

    val createZipDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.writeZipToSafUri(uri, safZipSelectedOnly)
        }
    }

    fun saveWithLegacyPermissionCheck(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            action()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                action()
            } else {
                pendingLegacySaveAction = action
                legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    fun triggerZipExport(selectedOnly: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (selectedOnly) viewModel.downloadSelectedAsZip() else viewModel.downloadAllAsZip()
        } else {
            safZipSelectedOnly = selectedOnly
            createZipDocumentLauncher.launch("bulk_images_${System.currentTimeMillis()}.zip")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp)
        ) {
            GalleryTopBar(
                uiState = uiState,
                onToggleSelectMode = { viewModel.toggleSelectionMode() },
                onDownloadAllZip = { triggerZipExport(selectedOnly = false) },
                onShareLastZip = {
                    val lastZip = uiState.lastExportedZip ?: return@GalleryTopBar
                    context.startActivity(
                        Intent.createChooser(
                            viewModel.createShareZipIntent(lastZip.uri),
                            "Share ZIP archive"
                        )
                    )
                }
            )

            if (uiState.isSelectionMode) {
                SelectionActionBar(
                    selectedCount = uiState.selectedIds.size,
                    onSelectAll = { viewModel.selectAll() },
                    onSaveSelected = {
                        saveWithLegacyPermissionCheck { viewModel.downloadSelectedImages() }
                    },
                    onZipSelected = { triggerZipExport(selectedOnly = true) },
                    onDeleteSelected = { viewModel.deleteSelectedImages() }
                )
            }

            if (uiState.images.isEmpty()) {
                EmptyGalleryView(modifier = Modifier.fillMaxSize())
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = uiState.images,
                        key = { it.id }
                    ) { image ->
                        GalleryGridTile(
                            image = image,
                            isSelectionMode = uiState.isSelectionMode,
                            isSelected = image.id in uiState.selectedIds,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleImageSelection(image.id)
                                } else {
                                    previewImage = image
                                }
                            },
                            onLongClick = {
                                viewModel.toggleImageSelection(image.id)
                            }
                        )
                    }
                }
            }
        }
    }

    previewImage?.let { image ->
        ImagePreviewDialog(
            image = image,
            isUpscaleConfigured = uiState.isUpscaleConfigured,
            isUpscaling = uiState.isUpscalingImageId == image.id,
            onDismiss = { previewImage = null },
            onDownload = {
                saveWithLegacyPermissionCheck { viewModel.downloadSingleImage(image) }
            },
            onShare = {
                context.startActivity(
                    Intent.createChooser(
                        viewModel.createShareImageIntent(image),
                        "Share generated image"
                    )
                )
            },
            onUpscale = { viewModel.upscaleImage(image) },
            onDelete = {
                viewModel.deleteSingleImage(image)
                previewImage = null
            }
        )
    }
}

@Composable
private fun GalleryTopBar(
    uiState: GalleryUiState,
    onToggleSelectMode: () -> Unit,
    onDownloadAllZip: () -> Unit,
    onShareLastZip: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Generated Gallery",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "${uiState.images.size} image(s) stored locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.images.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onToggleSelectMode,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gallery_select_mode_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isSelectionMode) {
                                    Icons.Default.Close
                                } else {
                                    Icons.Default.Checklist
                                },
                                contentDescription = "Toggle multi-select"
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (uiState.isSelectionMode) "Done" else "Select")
                        }
                    }
                }
            }

            if (uiState.images.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDownloadAllZip,
                        enabled = !uiState.isExportingZip,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_all_zip_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF042229)
                        )
                    ) {
                        if (uiState.isExportingZip) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color(0xFF042229),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Creating ZIP...")
                        } else {
                            Icon(Icons.Default.Archive, contentDescription = "Download all as ZIP")
                            Spacer(Modifier.width(8.dp))
                            Text("Download All as ZIP (${uiState.images.size})")
                        }
                    }

                    if (uiState.lastExportedZip != null) {
                        FilledTonalButton(
                            onClick = onShareLastZip,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("share_last_zip_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share exported ZIP")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onSaveSelected: () -> Unit,
    onZipSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    Surface(
        color = ObsidianSurfaceVariant,
        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$selectedCount selected",
                style = MonoBadgeStyle,
                color = CyanPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onSelectAll,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("select_all_images_button")
                ) {
                    Icon(
                        Icons.Default.SelectAll,
                        contentDescription = "Select all images",
                        tint = TextPrimary
                    )
                }
                IconButton(
                    onClick = onSaveSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_selected_images_button")
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "Save selected to Pictures",
                        tint = CyanPrimary
                    )
                }
                IconButton(
                    onClick = onZipSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("zip_selected_images_button")
                ) {
                    Icon(
                        Icons.Default.Archive,
                        contentDescription = "Export selected as ZIP",
                        tint = CyanOnContainer
                    )
                }
                IconButton(
                    onClick = onDeleteSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_selected_images_button")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete selected images",
                        tint = CoralOnContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryGridTile(
    image: GeneratedImageEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("gallery_image_${image.promptNumber}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) CyanPrimary else ObsidianBorder
        ),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceElevated)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = File(image.filePath),
                contentDescription = "Prompt #${image.promptNumber}: ${image.promptText}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CyanContainer.copy(alpha = 0.9f)
                    ) {
                        Text(
                            text = "#${image.promptNumber.toString().padStart(3, '0')}",
                            style = MonoBadgeStyle,
                            color = CyanOnContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${image.width}×${image.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }

            if (image.isSavedToDeviceGallery && !isSelectionMode) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DoneAll,
                        contentDescription = "Saved to device gallery",
                        tint = EmeraldSuccess,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(14.dp)
                    )
                }
            }

            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) CyanPrimary else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(26.dp)
                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun EmptyGalleryView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, ObsidianBorder),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "Empty gallery illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "No images",
                        tint = CyanPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "No generated images yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Generated images appear here automatically as your batch runs, numbered by prompt and ready for individual save or ZIP export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ImagePreviewDialog(
    image: GeneratedImageEntity,
    isUpscaleConfigured: Boolean,
    isUpscaling: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onUpscale: () -> Unit,
    onDelete: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 640.dp),
            shape = RoundedCornerShape(22.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(8.dp), color = CyanContainer) {
                            Text(
                                text = "Prompt #${image.promptNumber}",
                                style = MonoBadgeStyle,
                                color = CyanOnContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (image.isUpscaled) {
                            Surface(shape = RoundedCornerShape(8.dp), color = EmeraldContainer) {
                                Text(
                                    text = "UPSCALED",
                                    style = MonoBadgeStyle,
                                    color = EmeraldOnContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close preview",
                            tint = TextPrimary
                        )
                    }
                }

                AsyncImage(
                    model = File(image.filePath),
                    contentDescription = image.promptText,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianBackground)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                )

                Text(
                    text = image.promptText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                Text(
                    text = "Actual Resolution: ${image.width} × ${image.height} px • Aspect ${image.aspectRatioLabel} • ${image.modelId} • ${image.generationDurationMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("preview_download_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF042229)
                        )
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Save to device")
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }

                    FilledTonalButton(
                        onClick = onShare,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("preview_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .background(CoralContainer, RoundedCornerShape(12.dp))
                            .testTag("preview_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete image",
                            tint = CoralOnContainer
                        )
                    }
                }

                // Upscale button only appears when a real upscaling endpoint is configured
                if (isUpscaleConfigured) {
                    OutlinedButton(
                        onClick = onUpscale,
                        enabled = !isUpscaling,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_upscale_button")
                    ) {
                        if (isUpscaling) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Upscaling...")
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = "Upscale image")
                            Spacer(Modifier.width(8.dp))
                            Text("Upscale via Configured Service")
                        }
                    }
                }
            }
        }
    }
}
