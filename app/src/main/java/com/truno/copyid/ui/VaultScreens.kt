package com.truno.copyid.ui

import android.app.KeyguardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truno.copyid.AppViewModel
import com.truno.copyid.R
import com.truno.copyid.data.ImageUtils
import com.truno.copyid.data.UnlockResult
import com.truno.copyid.data.VaultItem
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ============================================================================================
// Vault gate (create access code or unlock)
// ============================================================================================

@Composable
fun VaultGateScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val hasPin = vm.hasVaultPin
    val deviceSecure = remember {
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true
    }

    var pin by remember { mutableStateOf("") }
    var pinRepeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showForgot by remember { mutableStateOf(false) }

    LaunchedEffect(hasPin) {
        pin = ""
        pinRepeat = ""
        error = null
    }

    val lengthErrorText = stringResource(R.string.pin_error_length)
    val mismatchErrorText = stringResource(R.string.pin_error_mismatch)
    val genericErrorText = stringResource(R.string.pin_error_generic)

    val submit: () -> Unit = submit@{
        if (vm.vaultBusy) return@submit
        if (pin.length != 6) {
            error = lengthErrorText
            return@submit
        }
        if (hasPin) {
            scope.launch {
                when (val result = vm.unlockVault(pin)) {
                    is UnlockResult.Success -> {
                        pin = ""
                        error = null
                    }
                    is UnlockResult.WrongPin -> {
                        pin = ""
                        error = app.getString(R.string.pin_error_wrong, result.attemptsLeft)
                    }
                    is UnlockResult.Locked -> {
                        pin = ""
                        error = app.getString(
                            R.string.pin_error_locked,
                            ((result.remainingMs + 999) / 1000).toInt().coerceAtLeast(1),
                        )
                    }
                }
            }
        } else {
            if (pin != pinRepeat) {
                error = mismatchErrorText
                return@submit
            }
            scope.launch {
                val ok = vm.createVaultAndOpen(pin)
                if (!ok) {
                    error = genericErrorText
                } else {
                    pin = ""
                    pinRepeat = ""
                    error = null
                }
            }
        }
    }

    if (showForgot) {
        AlertDialog(
            onDismissRequest = { showForgot = false },
            containerColor = Color.White,
            title = { Text(stringResource(R.string.vault_forgot_title)) },
            text = { Text(stringResource(R.string.vault_forgot_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showForgot = false
                    vm.wipeVault()
                }) {
                    Text(stringResource(R.string.vault_forgot_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgot = false }) {
                    Text(stringResource(R.string.vault_forgot_cancel))
                }
            },
        )
    }

    ScreenScaffold(
        title = stringResource(R.string.vault_title),
        onBack = vm::handleBack,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SoftBlue),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasPin) Icons.Rounded.Lock else Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = Navy,
                    modifier = Modifier.size(38.dp),
                )
            }
            Spacer(Modifier.height(16.dp))

            if (!hasPin) {
                Text(
                    text = stringResource(R.string.vault_gate_create_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.vault_gate_create_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
                Spacer(Modifier.height(16.dp))
                if (!deviceSecure) {
                    TipCard(
                        title = stringResource(R.string.vault_no_device_lock_title),
                        text = stringResource(R.string.vault_no_device_lock_text),
                    )
                    Spacer(Modifier.height(14.dp))
                }
                PinField(
                    value = pin,
                    onValueChange = { pin = it; error = null },
                    label = stringResource(R.string.pin_label),
                    enabled = !vm.vaultBusy,
                )
                Spacer(Modifier.height(10.dp))
                PinField(
                    value = pinRepeat,
                    onValueChange = { pinRepeat = it; error = null },
                    label = stringResource(R.string.pin_repeat_label),
                    enabled = !vm.vaultBusy,
                    imeAction = ImeAction.Done,
                    onImeAction = submit,
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    text = stringResource(R.string.vault_gate_create_action),
                    loading = vm.vaultBusy,
                    enabled = !vm.vaultBusy,
                    onClick = submit,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.vault_gate_create_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            } else {
                Text(
                    text = stringResource(R.string.vault_gate_unlock_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.vault_gate_unlock_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
                Spacer(Modifier.height(18.dp))
                PinField(
                    value = pin,
                    onValueChange = { pin = it; error = null },
                    label = stringResource(R.string.pin_label),
                    enabled = !vm.vaultBusy,
                    imeAction = ImeAction.Done,
                    onImeAction = submit,
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    text = stringResource(R.string.vault_gate_unlock_action),
                    loading = vm.vaultBusy,
                    enabled = !vm.vaultBusy,
                    onClick = submit,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { showForgot = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.vault_gate_forgot))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ============================================================================================
// Vault list
// ============================================================================================

@Composable
fun VaultListScreen(vm: AppViewModel) {
    ScreenScaffold(
        title = stringResource(R.string.vault_list_title),
        onBack = vm::lockVaultAndGoHome,
        actions = {
            IconButton(onClick = vm::lockVaultAndGoHome) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.vault_list_lock_cd),
                    tint = Color.White,
                )
            }
        },
    ) { padding ->
        if (vm.vaultItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(64.dp))
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(SoftBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Navy,
                        modifier = Modifier.size(42.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.vault_list_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.vault_list_empty_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                PrimaryButton(
                    text = stringResource(R.string.vault_list_empty_action),
                    icon = Icons.Rounded.CameraAlt,
                    onClick = vm::lockVaultAndGoHome,
                )
                Spacer(Modifier.height(24.dp))
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(vm.vaultItems, key = { it.meta.id }) { item ->
                    VaultCard(item = item, onClick = { vm.openVaultDetail(item.meta.id) })
                }
            }
        }
    }
}

@Composable
private fun VaultCard(item: VaultItem, onClick: () -> Unit) {
    val meta = item.meta
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = Color.White,
        border = BorderStroke(1.dp, CardBorder),
        shadowElevation = 1.dp,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 66.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PreviewBackdrop),
                contentAlignment = Alignment.Center,
            ) {
                val thumb = item.thumbnail
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = stringResource(R.string.vault_thumb_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = meta.recipient.ifBlank { "—" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.vault_item_purpose, meta.purpose.ifBlank { "—" }),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.vault_item_saved_at, formatDateTime(meta.createdAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = TextMuted,
            )
        }
    }
}

// ============================================================================================
// Vault detail
// ============================================================================================

@Composable
fun VaultDetailScreen(vm: AppViewModel, id: String) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val item = vm.vaultItems.firstOrNull { it.meta.id == id }
    var showDelete by remember { mutableStateOf(false) }
    var shareBusy by remember { mutableStateOf(false) }

    val shareSubject = stringResource(R.string.result_share_subject)
    val printJob = stringResource(R.string.vault_print_job)

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            containerColor = Color.White,
            title = { Text(stringResource(R.string.vault_delete_title)) },
            text = { Text(stringResource(R.string.vault_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    vm.deleteVaultItem(id)
                }) {
                    Text(stringResource(R.string.vault_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(stringResource(R.string.vault_forgot_cancel))
                }
            },
        )
    }

    ScreenScaffold(
        title = item?.meta?.recipient?.takeIf { it.isNotBlank() } ?: stringResource(R.string.vault_detail_title),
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
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = PreviewBackdrop,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(290.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = vm.vaultDetailBitmap
                    when {
                        vm.vaultDetailLoading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.vault_detail_loading),
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        bmp != null -> Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.vault_thumb_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                        )
                        else -> Text(
                            text = stringResource(R.string.vault_detail_missing),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            if (item != null) {
                val meta = item.meta
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, CardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        MetaRow(stringResource(R.string.vault_detail_for), meta.recipient)
                        MetaDivider()
                        MetaRow(stringResource(R.string.vault_detail_purpose), meta.purpose)
                        MetaDivider()
                        MetaRow(stringResource(R.string.vault_detail_date), meta.date)
                        MetaDivider()
                        MetaRow(stringResource(R.string.vault_detail_saved), formatDateTime(meta.createdAt))
                        MetaDivider()
                        MetaRow(stringResource(R.string.vault_detail_redactions), meta.redactionCount.toString())
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            val bmp = vm.vaultDetailBitmap
            PrimaryButton(
                text = stringResource(R.string.vault_detail_share),
                icon = Icons.Rounded.Share,
                enabled = bmp != null && !shareBusy,
                loading = shareBusy,
                onClick = {
                    if (bmp != null && !shareBusy) {
                        scope.launch {
                            shareBusy = true
                            vm.allowExternalActivity()
                            val uri = vm.prepareVaultShareUri()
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
                    text = stringResource(R.string.vault_detail_print),
                    icon = Icons.Rounded.Print,
                    enabled = bmp != null,
                    onClick = {
                        val printable = vm.vaultDetailBitmap
                        if (printable != null) {
                            vm.allowExternalActivity()
                            ImageUtils.printBitmap(context, printable, printJob)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.vault_detail_delete),
                    icon = Icons.Rounded.Delete,
                    onClick = { showDelete = true },
                    contentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ============================================================================================
// Helpers
// ============================================================================================

private fun formatDateTime(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}
