package com.truno.copyid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.PinSaveResult
import com.truno.copyid.R
import com.truno.copyid.data.ImageUtils
import kotlinx.coroutines.launch
import kotlin.math.ceil

private enum class SaveDialogMode { CREATE, VERIFY }

@Composable
fun ResultScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()

    var saveDialog by remember { mutableStateOf<SaveDialogMode?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var saveBusy by remember { mutableStateOf(false) }
    var shareBusy by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val shareSubject = stringResource(R.string.result_share_subject)
    val printJob = stringResource(R.string.vault_print_job)
    val savedSnackbar = stringResource(R.string.result_saved_snackbar)

    // ---------------------------------------------------------------- save-to-vault dialog
    val dialogMode = saveDialog
    if (dialogMode != null) {
        val createMode = dialogMode == SaveDialogMode.CREATE
        PinDialog(
            title = stringResource(if (createMode) R.string.save_dialog_create_title else R.string.save_dialog_verify_title),
            description = stringResource(if (createMode) R.string.save_dialog_create_text else R.string.save_dialog_verify_text),
            confirmLabel = stringResource(if (createMode) R.string.save_dialog_create_action else R.string.save_dialog_verify_action),
            createMode = createMode,
            busy = saveBusy,
            errorText = saveError,
            onInputChanged = { saveError = null },
            onDismiss = {
                if (!saveBusy) {
                    saveDialog = null
                    saveError = null
                }
            },
            onSubmit = { pin ->
                if (!saveBusy) {
                    scope.launch {
                        saveBusy = true
                        saveError = null
                        val result = vm.saveCurrentWithPin(pin, createNew = createMode)
                        saveBusy = false
                        when (result) {
                            is PinSaveResult.Success -> {
                                saveDialog = null
                                vm.showMessage(savedSnackbar)
                            }
                            is PinSaveResult.WrongPin -> {
                                saveError = app.getString(R.string.pin_error_wrong, result.attemptsLeft)
                            }
                            is PinSaveResult.Locked -> {
                                saveError = app.getString(
                                    R.string.pin_error_locked,
                                    ceil(result.remainingMs / 1000.0).toInt().coerceAtLeast(1),
                                )
                            }
                            is PinSaveResult.Failed -> {
                                saveError = app.getString(R.string.result_save_failed)
                            }
                        }
                    }
                }
            },
        )
    }

    // ---------------------------------------------------------------- leave dialog
    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = Color.White,
            title = { Text(stringResource(R.string.result_leave_title)) },
            text = { Text(stringResource(R.string.result_leave_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveDialog = false
                    vm.startNewCopy()
                }) {
                    Text(stringResource(R.string.result_leave_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.result_leave_cancel))
                }
            },
        )
    }

    ScreenScaffold(
        title = stringResource(R.string.result_title),
        stepLabel = stringResource(R.string.result_step),
        onBack = vm::handleBack,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            StepProgress(current = 3)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.result_ready_note),
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
            Spacer(Modifier.height(12.dp))

            // ------------------------------------------------------------ final preview
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = PreviewBackdrop,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(290.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = vm.finalBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.vault_thumb_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.result_preparing),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // ------------------------------------------------------------ summary
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.dp, CardBorder),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    MetaRow(stringResource(R.string.vault_detail_for), vm.recipient.trim())
                    MetaDivider()
                    MetaRow(stringResource(R.string.vault_detail_purpose), vm.purpose.trim())
                    MetaDivider()
                    MetaRow(stringResource(R.string.vault_detail_date), vm.copyDate)
                    MetaDivider()
                    MetaRow(
                        stringResource(R.string.vault_detail_redactions),
                        vm.redactions.size.toString(),
                    )
                }
            }
            if (vm.redactions.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                TipCard(
                    title = stringResource(R.string.result_warning_title),
                    text = stringResource(R.string.result_no_redactions),
                )
            }
            Spacer(Modifier.height(10.dp))

            // ------------------------------------------------------------ warning
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFFFF1E6),
                border = BorderStroke(1.dp, Color(0xFFF3CDAA)),
            ) {
                Row(Modifier.padding(14.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = Color(0xFF9A4A00),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.result_warning_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFF6B3200),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.result_warning_text),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7A4410),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            // ------------------------------------------------------------ actions
            PrimaryButton(
                text = stringResource(R.string.result_share),
                icon = Icons.Rounded.Share,
                enabled = vm.finalBitmap != null && !shareBusy,
                loading = shareBusy,
                onClick = {
                    if (vm.finalBitmap != null && !shareBusy) {
                        scope.launch {
                            shareBusy = true
                            vm.allowExternalActivity()
                            val uri = vm.exportCurrentForShare()
                            shareBusy = false
                            if (uri == null) {
                                vm.showMessage(app.getString(R.string.result_share_failed))
                            } else if (!ImageUtils.share(context, uri, shareSubject)) {
                                vm.showMessage(app.getString(R.string.result_share_unavailable))
                            }
                        }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.result_print),
                    icon = Icons.Rounded.Print,
                    enabled = vm.finalBitmap != null,
                    onClick = {
                        val bmp = vm.finalBitmap
                        if (bmp != null) {
                            vm.allowExternalActivity()
                            ImageUtils.printBitmap(context, bmp, printJob)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.result_save),
                    icon = Icons.Rounded.Lock,
                    enabled = vm.finalBitmap != null,
                    onClick = {
                        if (vm.finalBitmap != null) {
                            saveError = null
                            saveDialog = if (vm.hasVaultPin) SaveDialogMode.VERIFY else SaveDialogMode.CREATE
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { showLeaveDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.result_new))
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            modifier = Modifier.weight(0.42f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f),
        )
    }
}

@Composable
fun MetaDivider() {
    HorizontalDivider(color = Color(0xFFEDF1F7), thickness = 1.dp)
}
