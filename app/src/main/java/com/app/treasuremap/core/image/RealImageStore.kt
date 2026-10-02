package com.app.treasuremap.core.image

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.app.treasuremap.contract.ImageStore
import com.app.treasuremap.core.remote.StorageApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 相机 / 相册 / 上传的真实实现。
 *
 * launcher 在构造时就注册（`registerForActivityResult` 必须早于 Activity STARTED），
 * 回调用 CompletableDeferred 桥接成 suspend 函数。选相册用系统照片选择器，不需要读存储权限。
 */
class RealImageStore(
    private val activity: ComponentActivity,
    private val storageApi: StorageApi,
) : ImageStore {

    private var cameraDeferred: CompletableDeferred<String?>? = null
    private var pendingCameraPath: String? = null
    private var galleryDeferred: CompletableDeferred<String?>? = null

    private val cameraLauncher: ActivityResultLauncher<Uri> =
        activity.registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val path = if (success) pendingCameraPath else null
            cameraDeferred?.complete(path)
            cameraDeferred = null
            pendingCameraPath = null
        }

    private val galleryLauncher: ActivityResultLauncher<PickVisualMediaRequest> =
        activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            galleryDeferred?.complete(uri?.toString())
            galleryDeferred = null
        }

    override suspend fun captureFromCamera(): String? {
        val file = newImageFile()
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            file,
        )
        pendingCameraPath = file.absolutePath

        val deferred = CompletableDeferred<String?>()
        cameraDeferred = deferred
        cameraLauncher.launch(uri)
        return deferred.await()
    }

    override suspend fun pickFromGallery(): String? {
        val deferred = CompletableDeferred<String?>()
        galleryDeferred = deferred
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
        return deferred.await()
    }

    override fun resolveUri(ref: String): Uri = when {
        ref.startsWith("content://") || ref.startsWith("file://") -> Uri.parse(ref)
        else -> Uri.fromFile(File(ref))
    }

    /**
     * 上传到 CloudBase 云存储。
     *
     * 本地路径直接读文件，content:// 走 contentResolver 读成字节流；当前未做压缩。
     */
    override suspend fun upload(ref: String): String? {
        val bytes = readBytes(ref) ?: return null
        return storageApi.uploadImage(bytes)
    }

    private suspend fun readBytes(ref: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            if (ref.startsWith("content://")) {
                activity.contentResolver.openInputStream(Uri.parse(ref))?.use { it.readBytes() }
            } else {
                val file = File(ref.removePrefix("file://"))
                if (file.exists()) file.readBytes() else null
            }
        }.getOrNull()
    }

    private fun newImageFile(): File {
        val dir = File(activity.cacheDir, "captured").apply { if (!exists()) mkdirs() }
        return File(dir, "img_${System.currentTimeMillis()}.jpg")
    }
}
