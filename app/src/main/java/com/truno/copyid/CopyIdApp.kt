package com.truno.copyid

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truno.copyid.data.ImageUtils
import com.truno.copyid.ui.AboutScreen
import com.truno.copyid.ui.AppBackground
import com.truno.copyid.ui.HomeScreen
import com.truno.copyid.ui.LoadingOverlay
import com.truno.copyid.ui.RedactScreen
import com.truno.copyid.ui.ResultScreen
import com.truno.copyid.ui.VaultDetailScreen
import com.truno.copyid.ui.VaultGateScreen
import com.truno.copyid.ui.VaultListScreen
import com.truno.copyid.ui.WatermarkScreen
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun CopyIdApp(vm: AppViewModel) {
    val context = LocalContext.current

    // ------------------------------------------------------------------ camera capture
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraPath?.let { File(it) }
        pendingCameraPath = null
        if (success && file != null) {
            vm.onImagePicked(ImageUtils.cameraUri(context, file))
        } else {
            file?.delete()
        }
    }

    // ------------------------------------------------------------------ gallery picker
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onImagePicked(uri)
    }

    val launchCamera: () -> Unit = {
        try {
            val file = ImageUtils.createCameraFile(context)
            pendingCameraPath = file.absolutePath
            cameraLauncher.launch(ImageUtils.cameraUri(context, file))
        } catch (_: Exception) {
            pendingCameraPath = null
            vm.showMessage(context.getString(R.string.home_camera_unavailable))
        }
    }

    val launchGallery: () -> Unit = {
        try {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: Exception) {
            vm.showMessage(context.getString(R.string.snackbar_image_failed))
        }
    }

    BackHandler(enabled = vm.screen != Screen.Home) {
        vm.handleBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground),
    ) {
        when (val screen = vm.screen) {
            Screen.Home -> HomeScreen(vm = vm, onCamera = launchCamera, onGallery = launchGallery)
            Screen.Redact -> RedactScreen(vm)
            Screen.Watermark -> WatermarkScreen(vm)
            Screen.Result -> ResultScreen(vm)
            Screen.VaultGate -> VaultGateScreen(vm)
            Screen.VaultList -> VaultListScreen(vm)
            is Screen.VaultDetail -> VaultDetailScreen(vm, screen.id)
            Screen.About -> AboutScreen(vm)
        }

        // ------------------------------------------------------------------ snackbar
        val message = vm.snackbarMessage
        if (message != null) {
            LaunchedEffect(message) {
                delay(4200)
                if (vm.snackbarMessage == message) vm.clearSnackbar()
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 96.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1F2937),
                contentColor = Color.White,
                shadowElevation = 8.dp,
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (vm.loadingImage) {
            LoadingOverlay(stringResource(R.string.loading_image))
        }
    }
}
