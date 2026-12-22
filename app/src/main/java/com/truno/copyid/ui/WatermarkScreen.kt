package com.truno.copyid.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.R
import com.truno.copyid.data.NormRect
import com.truno.copyid.data.Watermark
import com.truno.copyid.data.WatermarkParams
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun WatermarkScreen(vm: AppViewModel) {
    val bitmap = vm.sourceBitmap
    if (bitmap == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    var showErrors by remember { mutableStateOf(false) }
    val recipientError = showErrors && vm.recipient.isBlank()
    val purposeError = showErrors && vm.purpose.isBlank()
    val params = vm.watermarkParams()

    ScreenScaffold(
        title = stringResource(R.string.watermark_title),
        stepLabel = stringResource(R.string.watermark_step),
        onBack = vm::handleBack,
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 10.dp, border = BorderStroke(1.dp, CardBorder)) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.watermark_next),
                        icon = Icons.Rounded.ArrowForward,
                        onClick = {
                            if (vm.recipient.isBlank() || vm.purpose.isBlank()) {
                                showErrors = true
                            } else {
                                showErrors = false
                                vm.proceedToResult()
                            }
                        },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            StepProgress(current = 2)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.watermark_instruction),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Spacer(Modifier.height(12.dp))

            // ------------------------------------------------------------ live preview
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = PreviewBackdrop,
            ) {
                Box(Modifier.fillMaxWidth().height(270.dp)) {
                    WatermarkPreview(
                        bitmap = bitmap,
                        redactions = vm.redactions,
                        params = params,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = vm.recipient,
                onValueChange = vm::updateRecipient,
                label = { Text(stringResource(R.string.watermark_recipient_label)) },
                placeholder = { Text(stringResource(R.string.watermark_recipient_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = recipientError,
                supportingText = if (recipientError) {
                    { Text(stringResource(R.string.watermark_recipient_required)) }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = vm.purpose,
                onValueChange = vm::updatePurpose,
                label = { Text(stringResource(R.string.watermark_purpose_label)) },
                placeholder = { Text(stringResource(R.string.watermark_purpose_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = purposeError,
                supportingText = if (purposeError) {
                    { Text(stringResource(R.string.watermark_purpose_required)) }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
            )
            Spacer(Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, CardBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.watermark_date_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(text = vm.copyDate, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = stringResource(R.string.watermark_date_note, vm.copyDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.watermark_note),
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Draws the photo with redaction boxes and the live watermark, scaled to fit the composable. */
@Composable
fun WatermarkPreview(
    bitmap: Bitmap,
    redactions: List<NormRect>,
    params: WatermarkParams,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(modifier) {
        val scale = min(size.width / bitmap.width, size.height / bitmap.height)
        val dw = bitmap.width * scale
        val dh = bitmap.height * scale
        val ox = (size.width - dw) / 2f
        val oy = (size.height - dh) / 2f
        drawImage(
            image = imageBitmap,
            dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
            dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
        )
        if (dw < 2f || dh < 2f) return@Canvas
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val checkpoint = native.save()
            native.translate(ox, oy)
            native.clipRect(0f, 0f, dw, dh)
            val black = android.graphics.Paint().apply {
                color = android.graphics.Color.BLACK
                style = android.graphics.Paint.Style.FILL
            }
            for (r in redactions) {
                native.drawRect(r.left * dw, r.top * dh, r.right * dw, r.bottom * dh, black)
            }
            Watermark.draw(native, 0f, 0f, dw, dh, params)
            native.restoreToCount(checkpoint)
        }
    }
}
