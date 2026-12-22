package com.truno.copyid

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.truno.copyid.data.DocumentAnalyzer
import com.truno.copyid.data.ImageRenderer
import com.truno.copyid.data.ImageUtils
import com.truno.copyid.data.NormRect
import com.truno.copyid.data.RedactionSuggestion
import com.truno.copyid.data.SensitiveDataDetector
import com.truno.copyid.data.UnlockResult
import com.truno.copyid.data.VaultCrypto
import com.truno.copyid.data.VaultItem
import com.truno.copyid.data.VaultStore
import com.truno.copyid.data.WatermarkParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

sealed interface Screen {
    data object Home : Screen
    data object Redact : Screen
    data object Watermark : Screen
    data object Result : Screen
    data object VaultGate : Screen
    data object VaultList : Screen
    data class VaultDetail(val id: String) : Screen
    data object About : Screen
}

enum class OcrStatus { IDLE, RUNNING, DONE, EMPTY, FAILED }

data class SuggestionUi(val suggestion: RedactionSuggestion, val selected: Boolean)

sealed interface PinSaveResult {
    data object Success : PinSaveResult
    data class WrongPin(val attemptsLeft: Int) : PinSaveResult
    data class Locked(val remainingMs: Long) : PinSaveResult
    data object Failed : PinSaveResult
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext: Application get() = getApplication()
    private val vaultStore = VaultStore(app)
    private val analyzer = DocumentAnalyzer()

    // ------------------------------------------------------------------ navigation & global

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var loadingImage by mutableStateOf(false)
        private set
    var snackbarMessage by mutableStateOf<String?>(null)
        private set

    // ------------------------------------------------------------------ working copy

    var sourceBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var redactions by mutableStateOf<List<NormRect>>(emptyList())
        private set
    var ocrStatus by mutableStateOf(OcrStatus.IDLE)
        private set
    var suggestions by mutableStateOf<List<SuggestionUi>>(emptyList())
        private set
    var showSuggestions by mutableStateOf(false)
        private set
    var recipient by mutableStateOf("")
        private set
    var purpose by mutableStateOf("")
        private set
    var copyDate by mutableStateOf(todayFormatted())
        private set
    var finalBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var renderingResult by mutableStateOf(false)
        private set
    var showDiscardDialog by mutableStateOf(false)
        private set

    // ------------------------------------------------------------------ vault

    var hasVaultPin by mutableStateOf(vaultStore.hasPin())
        private set
    var vaultCount by mutableStateOf(vaultStore.savedCount())
        private set
    private var vaultKey: ByteArray? = null
    var vaultItems by mutableStateOf<List<VaultItem>>(emptyList())
        private set
    var vaultBusy by mutableStateOf(false)
        private set
    var vaultDetailBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var vaultDetailLoading by mutableStateOf(false)
        private set
    var vaultDetailMissing by mutableStateOf(false)
        private set
    private var keepVaultUnlockedUntil = 0L

    fun isVaultUnlocked(): Boolean = vaultKey != null

    // ------------------------------------------------------------------ messages

    fun showMessage(message: String) {
        snackbarMessage = message
    }

    fun clearSnackbar() {
        snackbarMessage = null
    }

    // ------------------------------------------------------------------ picking / loading an image

    fun onImagePicked(uri: Uri) {
        if (loadingImage) return
        loadingImage = true
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { ImageUtils.loadBitmap(appContext, uri) }
            cleanCameraCache()
            loadingImage = false
            if (bmp == null) {
                showMessage(appContext.getString(R.string.snackbar_image_failed))
                return@launch
            }
            startWorkingCopy(bmp)
        }
    }

    private fun cleanCameraCache() {
        viewModelScope.launch(Dispatchers.IO) {
            File(appContext.cacheDir, "camera").listFiles()?.forEach { it.delete() }
        }
    }

    private fun startWorkingCopy(bmp: Bitmap) {
        sourceBitmap = bmp
        redactions = emptyList()
        suggestions = emptyList()
        showSuggestions = false
        ocrStatus = OcrStatus.IDLE
        recipient = ""
        purpose = ""
        copyDate = todayFormatted()
        finalBitmap = null
        renderingResult = false
        showDiscardDialog = false
        screen = Screen.Redact
        runAutoDetect()
    }

    private fun todayFormatted(): String = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))

    // ------------------------------------------------------------------ auto detection

    fun runAutoDetect() {
        val bmp = sourceBitmap ?: return
        if (ocrStatus == OcrStatus.RUNNING) return
        ocrStatus = OcrStatus.RUNNING
        suggestions = emptyList()
        showSuggestions = false
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                try {
                    Result.success(analyzer.analyze(bmp))
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            if (sourceBitmap !== bmp) return@launch
            outcome.onSuccess { found ->
                val existing = redactions
                val filtered = found.filter { s -> existing.none { it.iou(s.rect) > 0.5f } }
                suggestions = filtered.map { SuggestionUi(it, true) }
                ocrStatus = if (filtered.isEmpty()) OcrStatus.EMPTY else OcrStatus.DONE
            }.onFailure {
                ocrStatus = OcrStatus.FAILED
            }
        }
    }

    fun openSuggestions() {
        if (suggestions.isNotEmpty()) showSuggestions = true
    }

    fun dismissSuggestions() {
        showSuggestions = false
    }

    fun toggleSuggestion(index: Int) {
        suggestions = suggestions.mapIndexed { i, item ->
            if (i == index) item.copy(selected = !item.selected) else item
        }
    }

    fun applySuggestions() {
        val existing = redactions
        val toAdd = suggestions
            .filter { it.selected }
            .map { it.suggestion.rect }
            .filter { rect -> existing.none { it.iou(rect) > 0.5f } }
        redactions = existing + toAdd
        suggestions = emptyList()
        showSuggestions = false
        ocrStatus = OcrStatus.IDLE
    }

    // ------------------------------------------------------------------ manual redaction

    fun addRedaction(rect: NormRect) {
        val r = rect.normalized()
        if (r.width < 0.012f || r.height < 0.012f) return
        redactions = redactions + r
    }

    fun undoRedaction() {
        if (redactions.isNotEmpty()) redactions = redactions.dropLast(1)
    }

    fun clearRedactions() {
        redactions = emptyList()
    }

    fun removeRedactionAt(x: Float, y: Float) {
        val index = redactions.indexOfLast { it.contains(x, y) }
        if (index >= 0) redactions = redactions.filterIndexed { i, _ -> i != index }
    }

    fun rotateSource() {
        val bmp = sourceBitmap ?: return
        sourceBitmap = ImageUtils.rotate90(bmp)
        redactions = redactions.map { SensitiveDataDetector.rotateRectCw(it).normalized() }
        suggestions = emptyList()
        showSuggestions = false
        ocrStatus = OcrStatus.IDLE
        finalBitmap = null
    }

    // ------------------------------------------------------------------ watermark & result

    fun updateRecipient(value: String) {
        recipient = value.take(60)
    }

    fun updatePurpose(value: String) {
        purpose = value.take(80)
    }

    fun watermarkParams(): WatermarkParams = WatermarkParams(
        recipient = recipient.trim(),
        purpose = purpose.trim(),
        date = copyDate,
        labelFor = appContext.getString(R.string.watermark_for_prefix),
        labelPurpose = appContext.getString(R.string.watermark_purpose_prefix),
        labelDate = appContext.getString(R.string.watermark_date_prefix),
    )

    fun goToWatermark() {
        if (sourceBitmap == null) return
        screen = Screen.Watermark
    }

    fun proceedToResult() {
        val bmp = sourceBitmap ?: return
        val params = watermarkParams()
        if (!params.isValid) return
        finalBitmap = null
        screen = Screen.Result
        renderingResult = true
        val reds = redactions
        viewModelScope.launch {
            val out = withContext(Dispatchers.Default) {
                try {
                    ImageRenderer.renderFinal(bmp, reds, params)
                } catch (_: Exception) {
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
            }
            renderingResult = false
            if (out == null) {
                showMessage(appContext.getString(R.string.result_render_failed))
                screen = Screen.Watermark
            } else {
                finalBitmap = out
            }
        }
    }

    suspend fun exportCurrentForShare(): Uri? {
        val bmp = finalBitmap ?: return null
        return withContext(Dispatchers.IO) { ImageUtils.exportToCache(appContext, bmp, "kopie") }
    }

    suspend fun prepareVaultShareUri(): Uri? {
        val bmp = vaultDetailBitmap ?: return null
        return withContext(Dispatchers.IO) { ImageUtils.exportToCache(appContext, bmp, "kluis") }
    }

    // ------------------------------------------------------------------ back / reset

    fun handleBack() {
        when (val current = screen) {
            Screen.Home -> Unit
            Screen.About -> screen = Screen.Home
            Screen.Redact -> showDiscardDialog = true
            Screen.Watermark -> screen = Screen.Redact
            Screen.Result -> {
                finalBitmap = null
                screen = Screen.Watermark
            }
            Screen.VaultGate -> {
                lockVaultInternal()
                screen = Screen.Home
            }
            Screen.VaultList -> lockVaultAndGoHome()
            is Screen.VaultDetail -> {
                vaultDetailBitmap = null
                screen = Screen.VaultList
            }
        }
    }

    fun dismissDiscard() {
        showDiscardDialog = false
    }

    fun confirmDiscardWorkingCopy() {
        showDiscardDialog = false
        clearWorkingCopy()
        screen = Screen.Home
    }

    fun startNewCopy() {
        clearWorkingCopy()
        screen = Screen.Home
    }

    private fun clearWorkingCopy() {
        sourceBitmap = null
        redactions = emptyList()
        suggestions = emptyList()
        showSuggestions = false
        ocrStatus = OcrStatus.IDLE
        recipient = ""
        purpose = ""
        finalBitmap = null
        renderingResult = false
        showDiscardDialog = false
    }

    fun openAbout() {
        screen = Screen.About
    }

    // ------------------------------------------------------------------ vault: open / unlock / lock

    fun openVault() {
        screen = if (vaultKey != null) Screen.VaultList else Screen.VaultGate
    }

    fun lockVaultAndGoHome() {
        lockVaultInternal()
        screen = Screen.Home
    }

    private fun lockVaultInternal() {
        vaultKey?.let { VaultCrypto.wipe(it) }
        vaultKey = null
        vaultItems = emptyList()
        vaultDetailBitmap = null
        vaultDetailLoading = false
        vaultDetailMissing = false
    }

    /** Called when the whole app goes to the background; locks an open vault session. */
    fun onAppBackground() {
        val current = screen
        val inVault = current is Screen.VaultList || current is Screen.VaultDetail || current is Screen.VaultGate
        if (!inVault) {
            keepVaultUnlockedUntil = 0L
            return
        }
        val skip = System.currentTimeMillis() < keepVaultUnlockedUntil
        keepVaultUnlockedUntil = 0L
        if (skip) return
        if (vaultKey != null) {
            lockVaultInternal()
            if (current is Screen.VaultList || current is Screen.VaultDetail) {
                screen = Screen.VaultGate
            }
        }
    }

    fun onAppForeground() {
        keepVaultUnlockedUntil = 0L
    }

    /** Marks that we are launching our own share/print UI; the vault stays unlocked while it is open. */
    fun allowExternalActivity() {
        keepVaultUnlockedUntil = System.currentTimeMillis() + 60_000L
    }

    /** Creates the access code and opens the (empty) vault. */
    suspend fun createVaultAndOpen(pin: String): Boolean {
        vaultBusy = true
        val pair = withContext(Dispatchers.IO) {
            try {
                val key = vaultStore.setupPin(pin)
                key to vaultStore.list(key)
            } catch (_: Exception) {
                null
            }
        }
        vaultBusy = false
        if (pair == null) return false
        vaultKey = pair.first
        vaultItems = pair.second
        hasVaultPin = true
        vaultCount = vaultStore.savedCount()
        screen = Screen.VaultList
        return true
    }

    suspend fun unlockVault(pin: String): UnlockResult {
        vaultBusy = true
        val result = withContext(Dispatchers.IO) { vaultStore.unlock(pin) }
        if (result is UnlockResult.Success) {
            val items = withContext(Dispatchers.IO) { vaultStore.list(result.key) }
            vaultKey = result.key
            vaultItems = items
            vaultCount = vaultStore.savedCount()
            vaultBusy = false
            screen = Screen.VaultList
        } else {
            vaultBusy = false
        }
        return result
    }

    /** Used by the result screen: unlock (or create) the vault, store the copy, then lock again. */
    suspend fun saveCurrentWithPin(pin: String, createNew: Boolean): PinSaveResult {
        val bitmap = finalBitmap ?: return PinSaveResult.Failed
        val metaRecipient = recipient.trim()
        val metaPurpose = purpose.trim()
        val metaDate = copyDate
        val count = redactions.size
        val result = withContext(Dispatchers.IO) {
            try {
                if (createNew) {
                    val key = vaultStore.setupPin(pin)
                    val saved = vaultStore.saveCopy(key, metaRecipient, metaPurpose, metaDate, count, bitmap)
                    VaultCrypto.wipe(key)
                    if (saved != null) PinSaveResult.Success else PinSaveResult.Failed
                } else {
                    when (val unlocked = vaultStore.unlock(pin)) {
                        is UnlockResult.Success -> {
                            val saved = vaultStore.saveCopy(unlocked.key, metaRecipient, metaPurpose, metaDate, count, bitmap)
                            VaultCrypto.wipe(unlocked.key)
                            if (saved != null) PinSaveResult.Success else PinSaveResult.Failed
                        }
                        is UnlockResult.WrongPin -> PinSaveResult.WrongPin(unlocked.attemptsLeft)
                        is UnlockResult.Locked -> PinSaveResult.Locked(unlocked.remainingMs)
                    }
                }
            } catch (_: Exception) {
                PinSaveResult.Failed
            }
        }
        if (result is PinSaveResult.Success) {
            if (createNew) hasVaultPin = true
            vaultCount = vaultStore.savedCount()
        }
        return result
    }

    fun wipeVault() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { vaultStore.resetVault() }
            lockVaultInternal()
            hasVaultPin = false
            vaultCount = 0
            screen = Screen.VaultGate
            showMessage(appContext.getString(R.string.vault_forgot_done))
        }
    }

    // ------------------------------------------------------------------ vault detail

    fun openVaultDetail(id: String) {
        val key = vaultKey
        if (key == null) {
            screen = Screen.VaultGate
            return
        }
        screen = Screen.VaultDetail(id)
        vaultDetailBitmap = null
        vaultDetailMissing = false
        vaultDetailLoading = true
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { vaultStore.loadImage(key, id) }
            if ((screen as? Screen.VaultDetail)?.id != id) return@launch
            vaultDetailBitmap = bmp
            vaultDetailLoading = false
            vaultDetailMissing = bmp == null
        }
    }

    fun deleteVaultItem(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { vaultStore.delete(id) }
            vaultItems = vaultItems.filterNot { it.meta.id == id }
            vaultDetailBitmap = null
            vaultCount = vaultStore.savedCount()
            screen = Screen.VaultList
            showMessage(appContext.getString(R.string.vault_delete_done))
        }
    }
}
