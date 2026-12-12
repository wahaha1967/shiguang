package com.shiguang.study.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/**
 * Takes a photo with the system camera. The image lands in the app cache and is handed
 * back as a content [Uri]; nothing is uploaded by the capture itself.
 */
@Composable
fun rememberCameraCapture(
    onResult: (Uri?) -> Unit,
    onDenied: () -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val pending = remember { mutableStateOf<Uri?>(null) }

    val capture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = pending.value
        pending.value = null
        onResult(if (taken) uri else null)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val uri = pending.value
        pending.value = null
        when {
            !granted -> onDenied()
            uri != null -> capture.launch(uri)
            else -> onResult(null)
        }
    }

    return {
        val uri = newCaptureUri(context)
        pending.value = uri
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) capture.launch(uri) else permission.launch(Manifest.permission.CAMERA)
    }
}

private fun newCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File.createTempFile("shot-", ".jpg", dir)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
