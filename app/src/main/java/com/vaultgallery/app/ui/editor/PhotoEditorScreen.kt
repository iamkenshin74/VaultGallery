package com.vaultgallery.app.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vaultgallery.app.data.db.MediaEntity
import com.vaultgallery.app.data.preferences.ThumbnailQuality
import com.vaultgallery.app.data.repository.GalleryRepository
import com.vaultgallery.app.data.storage.PrivateStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EditorFilter(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    BW("B&W"),
    SEPIA("Sepia"),
    COOL("Cool"),
    WARM("Warm"),
    VINTAGE("Vintage")
}

enum class CropPreset(val label: String, val ratio: Float?) {
    FULL("Full", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    THREE_FOUR("3:4", 3f / 4f)
}

data class EditState(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.5..1.5
    val saturation: Float = 1f,     // 0..2
    val filter: EditorFilter = EditorFilter.ORIGINAL,
    val cropPreset: CropPreset = CropPreset.FULL
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(
    mediaId: Long,
    quality: ThumbnailQuality,
    repository: GalleryRepository,
    storage: PrivateStorageManager,
    onDone: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var mediaItem by remember { mutableStateOf<MediaEntity?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val undoStack = remember { mutableStateListOf(EditState()) }
    var stackIndex by remember { mutableIntStateOf(0) }
    val currentEdit = undoStack[stackIndex]

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    fun pushEdit(newState: EditState) {
        if (newState == currentEdit) return
        while (undoStack.size > stackIndex + 1) {
            undoStack.removeAt(undoStack.lastIndex)
        }
        undoStack.add(newState)
        stackIndex = undoStack.lastIndex
    }

    LaunchedEffect(mediaId) {
        val item = repository.getMediaById(mediaId)
        mediaItem = item
        if (item != null) {
            sourceBitmap = storage.loadBitmapForEditing(item)
        }
    }

    LaunchedEffect(sourceBitmap, currentEdit) {
        val src = sourceBitmap ?: return@LaunchedEffect
        previewBitmap = withContext(Dispatchers.Default) {
            renderEditedBitmap(src, currentEdit, maxPreviewDim = 1280)
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text("Edit Photo", color = Color.White) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0A0D12),
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel editing")
                    }
                },
                actions = {
                    IconButton(
                        enabled = stackIndex > 0,
                        onClick = { if (stackIndex > 0) stackIndex-- }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        enabled = stackIndex < undoStack.lastIndex,
                        onClick = { if (stackIndex < undoStack.lastIndex) stackIndex++ }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { pushEdit(EditState()) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset edits")
                    }
                    IconButton(
                        enabled = sourceBitmap != null && !isSaving,
                        onClick = { showSaveDialog = true }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Save", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edit preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            Surface(color = Color(0xFF11161F)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color(0xFF11161F),
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Transform") })
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Adjust") })
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Filters") })
                    }

                    when (selectedTab) {
                        0 -> {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    EditorActionTile("Rotate L", Icons.AutoMirrored.Filled.RotateLeft) {
                                        pushEdit(currentEdit.copy(rotationDegrees = (currentEdit.rotationDegrees - 90) % 360))
                                    }
                                    EditorActionTile("Rotate R", Icons.AutoMirrored.Filled.RotateRight) {
                                        pushEdit(currentEdit.copy(rotationDegrees = (currentEdit.rotationDegrees + 90) % 360))
                                    }
                                    EditorActionTile("Flip H", Icons.Default.Flip) {
                                        pushEdit(currentEdit.copy(flipHorizontal = !currentEdit.flipHorizontal))
                                    }
                                    EditorActionTile("Flip V", Icons.Default.Crop) {
                                        pushEdit(currentEdit.copy(flipVertical = !currentEdit.flipVertical))
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text("Crop Aspect", color = Color.White, style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CropPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = currentEdit.cropPreset == preset,
                                            onClick = { pushEdit(currentEdit.copy(cropPreset = preset)) },
                                            label = { Text(preset.label) }
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                AdjustmentSlider(
                                    label = "Brightness",
                                    value = currentEdit.brightness,
                                    range = -100f..100f,
                                    onValueChange = { pushEdit(currentEdit.copy(brightness = it)) }
                                )
                                AdjustmentSlider(
                                    label = "Contrast",
                                    value = currentEdit.contrast,
                                    range = 0.5f..1.5f,
                                    onValueChange = { pushEdit(currentEdit.copy(contrast = it)) }
                                )
                                AdjustmentSlider(
                                    label = "Saturation",
                                    value = currentEdit.saturation,
                                    range = 0f..2f,
                                    onValueChange = { pushEdit(currentEdit.copy(saturation = it)) }
                                )
                            }
                        }

                        2 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EditorFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = currentEdit.filter == filter,
                                        onClick = { pushEdit(currentEdit.copy(filter = filter)) },
                                        label = { Text(filter.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog && mediaItem != null && sourceBitmap != null) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Edited Photo") },
            text = { Text("Would you like to save as a new private copy (keeping the imported original untouched) or replace the existing private copy?") },
            confirmButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    isSaving = true
                    scope.launch {
                        val fullEdited = withContext(Dispatchers.Default) {
                            renderEditedBitmap(sourceBitmap!!, currentEdit, maxPreviewDim = null)
                        }
                        repository.saveEditedPhoto(mediaItem!!, fullEdited, replaceExisting = false, quality = quality)
                        fullEdited.recycle()
                        isSaving = false
                        onShowMessage("Saved as new private copy")
                        onDone()
                    }
                }) {
                    Text("Save as New Copy")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showSaveDialog = false }) {
                        Text("Cancel")
                    }
                    TextButton(onClick = {
                        showSaveDialog = false
                        isSaving = true
                        scope.launch {
                            val fullEdited = withContext(Dispatchers.Default) {
                                renderEditedBitmap(sourceBitmap!!, currentEdit, maxPreviewDim = null)
                            }
                            repository.saveEditedPhoto(mediaItem!!, fullEdited, replaceExisting = true, quality = quality)
                            fullEdited.recycle()
                            isSaving = false
                            onShowMessage("Replaced existing private copy")
                            onDone()
                        }
                    }) {
                        Text("Replace Copy")
                    }
                }
            }
        )
    }
}

@Composable
private fun EditorActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(Color(0xFF1A212E), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AdjustmentSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.28f))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(0.72f)
        )
    }
}

private fun renderEditedBitmap(
    source: Bitmap,
    edit: EditState,
    maxPreviewDim: Int?
): Bitmap {
    var working = if (maxPreviewDim != null && maxOf(source.width, source.height) > maxPreviewDim) {
        val ratio = maxPreviewDim.toFloat() / maxOf(source.width, source.height).toFloat()
        Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    } else {
        source
    }

    // 1. Rotate & Flip
    val matrix = Matrix()
    if (edit.rotationDegrees != 0) matrix.postRotate(edit.rotationDegrees.toFloat())
    if (edit.flipHorizontal || edit.flipVertical) {
        matrix.postScale(
            if (edit.flipHorizontal) -1f else 1f,
            if (edit.flipVertical) -1f else 1f
        )
    }
    val transformed = if (!matrix.isIdentity) {
        Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
    } else {
        working
    }
    if (working !== source && working !== transformed) working.recycle()

    // 2. Center Crop if aspect preset chosen
    val targetRatio = edit.cropPreset.ratio
    val cropped = if (targetRatio != null) {
        val currentRatio = transformed.width.toFloat() / transformed.height.toFloat()
        val (cw, ch) = if (currentRatio > targetRatio) {
            (transformed.height * targetRatio).toInt() to transformed.height
        } else {
            transformed.width to (transformed.width / targetRatio).toInt()
        }
        val x = ((transformed.width - cw) / 2).coerceAtLeast(0)
        val y = ((transformed.height - ch) / 2).coerceAtLeast(0)
        Bitmap.createBitmap(transformed, x, y, cw.coerceAtLeast(1), ch.coerceAtLeast(1))
    } else {
        transformed
    }
    if (transformed !== source && transformed !== cropped) transformed.recycle()

    // 3. ColorMatrix (Saturation, Contrast, Brightness, Filter)
    val output = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val combined = ColorMatrix()

    // Saturation
    val satMatrix = ColorMatrix().apply { setSaturation(edit.saturation) }
    combined.postConcat(satMatrix)

    // Contrast & Brightness
    val c = edit.contrast
    val b = edit.brightness
    val t = 128f * (1f - c) + b
    val cbMatrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    )
    combined.postConcat(cbMatrix)

    // Filter preset
    when (edit.filter) {
        EditorFilter.ORIGINAL -> Unit
        EditorFilter.VIVID -> combined.postConcat(ColorMatrix().apply { setSaturation(1.45f) })
        EditorFilter.BW -> combined.postConcat(ColorMatrix().apply { setSaturation(0f) })
        EditorFilter.SEPIA -> combined.postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        EditorFilter.COOL -> combined.postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 0f,
                    0f, 0.98f, 0f, 0f, 5f,
                    0f, 0f, 1.12f, 0f, 15f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        EditorFilter.WARM -> combined.postConcat(
            ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 12f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        EditorFilter.VINTAGE -> combined.postConcat(
            ColorMatrix(
                floatArrayOf(
                    0.9f, 0.2f, 0.1f, 0f, 10f,
                    0.1f, 0.85f, 0.1f, 0f, 5f,
                    0.1f, 0.1f, 0.65f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    paint.colorFilter = ColorMatrixColorFilter(combined)
    canvas.drawBitmap(cropped, 0f, 0f, paint)
    if (cropped !== source) cropped.recycle()

    return output
}
