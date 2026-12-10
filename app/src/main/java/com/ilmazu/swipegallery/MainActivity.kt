package com.ilmazu.swipegallery

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.ilmazu.swipegallery.model.PhotoItem
import com.ilmazu.swipegallery.model.contentUri
import com.ilmazu.swipegallery.model.mimeType
import com.ilmazu.swipegallery.ui.SwipeGalleryApp
import com.ilmazu.swipegallery.ui.SwipeViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: SwipeViewModel by viewModels()
    private var requestedMissingVideoOnLaunch = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        syncPermissionState()
    }

    private val trashRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onTrashBatchResult(result.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        syncPermissionState()
        if (viewModel.uiState.value.missingVideoPermission && !requestedMissingVideoOnLaunch) {
            requestedMissingVideoOnLaunch = true
            requestGalleryPermission()
        }

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            SwipeGalleryApp(
                uiState = uiState,
                onRequestPermission = ::requestGalleryPermission,
                onReloadGallery = viewModel::reloadGallery,
                onSwipe = viewModel::swipe,
                onUndo = viewModel::undo,
                onSelectBucket = viewModel::selectBucket,
                onOpenTrash = viewModel::openTrash,
                onRestoreFromTrash = viewModel::restoreFromTrash,
                onRestoreAllFromTrash = viewModel::restoreAllFromTrash,
                onCommitTrash = ::launchBatchTrash,
                onResetKept = viewModel::resetKept,
                onOpenFullscreen = viewModel::setFullscreenPhoto,
                onOpenInGallery = ::openPhotoInGallery,
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                onStartUpdateDownload = viewModel::startUpdateDownload,
                onDismissUpdateDialog = viewModel::dismissUpdateDialog,
                onConsumeSnackbar = viewModel::consumeSnackbar,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        syncPermissionState()
        if (viewModel.uiState.value.needsInstallPermission && packageManager.canRequestPackageInstalls()) {
            viewModel.retryInstallDownloadedApk()
        }
    }

    private fun openPhotoInGallery(photo: PhotoItem) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(photo.contentUri(), photo.mimeType())
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.showMessage("Nessuna app galleria trovata")
        }
    }

    private fun requestGalleryPermission() {
        val permissions = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions)
    }

    private fun syncPermissionState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val imagesGranted = isGranted(Manifest.permission.READ_MEDIA_IMAGES)
            val videosGranted = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
            val partialGranted = !imagesGranted && !videosGranted &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

            viewModel.onPermissionState(
                granted = imagesGranted || videosGranted || partialGranted,
                partial = partialGranted,
                missingVideoAccess = imagesGranted && !videosGranted,
            )
        } else {
            val granted = isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
            viewModel.onPermissionState(
                granted = granted,
                partial = false,
                missingVideoAccess = false,
            )
        }
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun launchBatchTrash() {
        val intentSender = viewModel.buildTrashIntentSender() ?: return
        trashRequestLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
    }
}
