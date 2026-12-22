package com.truno.copyid.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.OcrStatus
import com.truno.copyid.R
import com.truno.copyid.data.NormRect
import com.truno.copyid.data.SensitiveCategory
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedactScreen(vm: AppViewModel) {
    val bitmap = vm.sourceBitmap
    if (bitmap == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    if (vm.showDiscardDialog) {
        AlertDialog(
            onDismissRequest = vm::dismissDiscard,
            containerColor = Color.White,
            title = { Text(stringResource(R.string.redact_discard_title)) },
            text = { Text(stringResource(R.string.redact_discard_text)) },
            confirmButton = {
                TextButton(onClick = vm::confirmDiscardWorkingCopy) {
                    Text(stringResource(R.string.redact_discard_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDiscard) {
                    Text(stringResource(R.string.redact_discard_cancel))
                }
            },
        )
    }

    if (vm.showSuggestions && vm.suggestions.isNotEmpty()) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = vm::dismissSuggestions,
            sheetState = sheetState,
            containerColor = Color.White,
        ) {
            SuggestionsSheetContent(vm)
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.redact_title),
        stepLabel = stringResource(R.string.redact_step),
        onBack = vm::handleBack,
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 10.dp, border = BorderStroke(1.dp, CardBorder)) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.redact_next),
                        icon = Icons.Rounded.ArrowForward,
                        onClick = vm::goToWatermark,
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            StepProgress(current = 1)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.redact_instruction),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Spacer(Modifier.height(8.dp))
            OcrBanner(vm)
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                RedactionCanvas(
                    bitmap = bitmap,
                    redactions = vm.redactions,
                    onAdd = vm::addRedaction,
                    onRemoveAt = vm::removeRedactionAt,
                    modifier = Modifier.fillMaxSize(),
                )
                if (vm.redactions.isEmpty()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.62f),
                        contentColor = Color.White,
                    ) {
                        Text(
                            text = stringResource(R.string.redact_hint_overlay),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolButton(
                    icon = Icons.Rounded.Undo,
                    label = stringResource(R.string.redact_undo),
                    enabled = vm.redactions.isNotEmpty(),
                    onClick = vm::undoRedaction,
                    modifier = Modifier.weight(1f),
                )
                ToolButton(
                    icon = Icons.Rounded.Delete,
                    label = stringResource(R.string.redact_clear),
                    enabled = vm.redactions.isNotEmpty(),
                    onClick = vm::clearRedactions,
                    modifier = Modifier.weight(1f),
                )
                ToolButton(
                    icon = Icons.Rounded.RotateRight,
                    label = stringResource(R.string.redact_rotate),
                    onClick = vm::rotateSource,
                    modifier = Modifier.weight(1f),
                )
                ToolButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = stringResource(R.string.redact_auto),
                    enabled = vm.ocrStatus != OcrStatus.RUNNING,
                    onClick = {
                        if (vm.ocrStatus == OcrStatus.DONE) vm.openSuggestions() else vm.runAutoDetect()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.redact_helper),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun OcrBanner(vm: AppViewModel) {
    when (vm.ocrStatus) {
        OcrStatus.IDLE -> Unit
        OcrStatus.RUNNING -> BannerRow(
            text = stringResource(R.string.redact_auto_running),
            showProgress = true,
        )
        OcrStatus.DONE -> BannerRow(
            icon = Icons.Rounded.CheckCircle,
            text = stringResource(R.string.redact_auto_found, vm.suggestions.size),
            tint = SuccessGreen,
            actionText = stringResource(R.string.redact_auto_review),
            onAction = vm::openSuggestions,
        )
        OcrStatus.EMPTY -> BannerRow(
            icon = Icons.Rounded.Info,
            text = stringResource(R.string.redact_auto_empty),
            tint = TextMuted,
        )
        OcrStatus.FAILED -> BannerRow(
            icon = Icons.Rounded.Warning,
            text = stringResource(R.string.redact_auto_failed),
            tint = Color(0xFF8A5A00),
        )
    }
}

@Composable
private fun BannerRow(
    text: String,
    icon: ImageVector? = null,
    tint: Color = Navy,
    showProgress: Boolean = false,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CardBorder),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showProgress) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Navy)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (actionText != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) {
                    Text(actionText, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SuggestionsSheetContent(vm: AppViewModel) {
    val selectedCount = vm.suggestions.count { it.selected }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(stringResource(R.string.redact_sheet_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.redact_sheet_text),
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
            itemsIndexed(
                items = vm.suggestions,
                key = { index, item -> "$index-${item.suggestion.category}-${item.suggestion.value}" },
            ) { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { vm.toggleSuggestion(index) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = item.selected, onCheckedChange = { vm.toggleSuggestion(index) })
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = categoryLabel(item.suggestion.category),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = item.suggestion.value,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = stringResource(R.string.redact_sheet_apply, selectedCount),
            icon = Icons.Rounded.Check,
            enabled = selectedCount > 0,
            onClick = vm::applySuggestions,
        )
        TextButton(onClick = vm::dismissSuggestions, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.redact_sheet_skip))
        }
    }
}

@Composable
fun categoryLabel(category: SensitiveCategory): String = stringResource(
    when (category) {
        SensitiveCategory.PERSONAL_NUMBER -> R.string.cat_personal_number
        SensitiveCategory.DOCUMENT_NUMBER -> R.string.cat_document_number
        SensitiveCategory.DATE_OF_BIRTH -> R.string.cat_date_of_birth
        SensitiveCategory.PLACE_OF_BIRTH -> R.string.cat_place_of_birth
        SensitiveCategory.NATIONALITY -> R.string.cat_nationality
        SensitiveCategory.MRZ -> R.string.cat_mrz
    }
)

private fun fitRect(container: IntSize, bmp: Bitmap): Rect {
    if (container.width <= 0 || container.height <= 0) return Rect.Zero
    val scale = minOf(container.width.toFloat() / bmp.width, container.height.toFloat() / bmp.height)
    val dw = bmp.width * scale
    val dh = bmp.height * scale
    val left = (container.width - dw) / 2f
    val top = (container.height - dh) / 2f
    return Rect(left, top, left + dw, top + dh)
}

/**
 * Interactive editor: drag to draw a black box, tap an existing box to remove it.
 * Boxes are reported as [NormRect] in normalized bitmap coordinates (0..1).
 */
@Composable
fun RedactionCanvas(
    bitmap: Bitmap,
    redactions: List<NormRect>,
    onAdd: (NormRect) -> Unit,
    onRemoveAt: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var dragStart by remember(bitmap) { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember(bitmap) { mutableStateOf<Offset?>(null) }
    val addState = rememberUpdatedState(onAdd)
    val removeState = rememberUpdatedState(onRemoveAt)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(PreviewBackdrop)
            .pointerInput(bitmap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val rect = fitRect(size, bitmap)
                    if (!rect.contains(down.position)) return@awaitEachGesture
                    val start = down.position
                    var current = start
                    var dragged = false
                    drag(down.id) { change ->
                        current = change.position
                        if (!dragged && (current - start).getDistance() > viewConfiguration.touchSlop) {
                            dragged = true
                        }
                        if (dragged) {
                            dragStart = start
                            dragCurrent = current
                        }
                        change.consume()
                    }
                    if (dragged) {
                        val a = Offset(start.x.coerceIn(rect.left, rect.right), start.y.coerceIn(rect.top, rect.bottom))
                        val b = Offset(current.x.coerceIn(rect.left, rect.right), current.y.coerceIn(rect.top, rect.bottom))
                        val l = min(a.x, b.x)
                        val r = max(a.x, b.x)
                        val t = min(a.y, b.y)
                        val bottom = max(a.y, b.y)
                        val normalized = NormRect(
                            (l - rect.left) / rect.width,
                            (t - rect.top) / rect.height,
                            (r - rect.left) / rect.width,
                            (bottom - rect.top) / rect.height,
                        ).normalized()
                        addState.value(normalized)
                    } else {
                        val fx = (start.x - rect.left) / rect.width
                        val fy = (start.y - rect.top) / rect.height
                        removeState.value(fx, fy)
                    }
                    dragStart = null
                    dragCurrent = null
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val rect = fitRect(IntSize(size.width.roundToInt(), size.height.roundToInt()), bitmap)
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                dstSize = IntSize(
                    rect.width.roundToInt().coerceAtLeast(1),
                    rect.height.roundToInt().coerceAtLeast(1),
                ),
            )
            val border = Stroke(width = 1.5.dp.toPx())
            for (r in redactions) {
                val topLeft = Offset(rect.left + r.left * rect.width, rect.top + r.top * rect.height)
                val boxSize = Size(r.width * rect.width, r.height * rect.height)
                drawRect(Color.Black, topLeft = topLeft, size = boxSize)
                drawRect(Color.White.copy(alpha = 0.7f), topLeft = topLeft, size = boxSize, style = border)
            }
            val s = dragStart
            val c = dragCurrent
            if (s != null && c != null) {
                val a = Offset(s.x.coerceIn(rect.left, rect.right), s.y.coerceIn(rect.top, rect.bottom))
                val b = Offset(c.x.coerceIn(rect.left, rect.right), c.y.coerceIn(rect.top, rect.bottom))
                val topLeft = Offset(min(a.x, b.x), min(a.y, b.y))
                val boxSize = Size(abs(b.x - a.x), abs(b.y - a.y))
                drawRect(Color.Black.copy(alpha = 0.72f), topLeft = topLeft, size = boxSize)
                drawRect(Gold, topLeft = topLeft, size = boxSize, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}
