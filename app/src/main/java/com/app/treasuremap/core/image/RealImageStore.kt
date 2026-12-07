package com.app.treasuremap.core.image

import android.net.Uri
import android.util.Log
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
    private var galleryMultiDeferred: CompletableDeferred<List<String>>? = null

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

    private val galleryMultiLauncher: ActivityResultLauncher<PickVisualMediaRequest> =
        activity.registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            galleryMultiDeferred?.complete(uris.map { it.toString() })
            galleryMultiDeferred = null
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

    override suspend fun pickFromGalleryMulti(maxItems: Int): List<String> {
        // PickMultipleVisualMedia 在构造时就要定 maxItems，这里用可变 launcher 不行，
        // 所以注册时用上限 9，实际由调用方截断。
        val deferred = CompletableDeferred<List<String>>()
        galleryMultiDeferred = deferred
        galleryMultiLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
        return deferred.await().take(maxItems)
    }

    /**
     * 引用有两种形态，必须分开处理：
     * - 刚拍 / 刚选的本地引用：`content://`（相册）、绝对路径或 `file://`（相机）
     * - 上传成功、已写进数据库的云端 URL：`http(s)://`
     *
     * 云端 URL 不能走 [Uri.fromFile]：那会得到一个 **file scheme** 的 Uri
     * （路径里塞着 "https:/..."），渲染方按 scheme 分流时会当成本地文件去
     * contentResolver 打开，必然 FileNotFound → 图片永远只剩占位图。
     */
    override fun resolveUri(ref: String): Uri = when {
        ref.startsWith("http://") || ref.startsWith("https://") -> Uri.parse(ref)
        ref.startsWith("content://") || ref.startsWith("file://") -> Uri.parse(ref)
        else -> Uri.fromFile(File(ref))
    }

    /**
     * 上传到 CloudBase 云存储。
     *
     * 本地路径直接读文件，content:// 走 contentResolver 读成字节流；当前未做压缩。
     * 每一步失败都打日志：以前这里全是静默返回 null，界面只剩一句笼统的「图片上传失败」。
     */
    override suspend fun upload(ref: String): String? {
        val bytes = readBytes(ref)
        if (bytes == null) {
            Log.e(TAG, "upload: 读取本地图片失败，ref=${ref.take(120)}")
            return null
        }

        val url = storageApi.uploadImage(bytes)
        if (url == null) {
            Log.e(TAG, "upload: 云存储返回失败（详细原因见 $STORAGE_TAG 的日志）")
        }
        return url
    }

    private suspend fun readBytes(ref: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            if (ref.startsWith("content://")) {
                activity.contentResolver.openInputStream(Uri.parse(ref))?.use { it.readBytes() }
            } else {
                val file = File(ref.removePrefix("file://"))
                if (file.exists()) file.readBytes() else null
            }
        } catch (t: Throwable) {
            // 原来是 runCatching 静默吞掉：相机原图大、相册 URI 读不出来都会走到这里
            Log.e(TAG, "readBytes: 读取失败 ref=${ref.take(120)} scheme=${ref.substringBefore(':')}", t)
            null
        }
    }

    private fun newImageFile(): File {
        val dir = File(activity.cacheDir, "captured").apply { if (!exists()) mkdirs() }
        return File(dir, "img_${System.currentTimeMillis()}.jpg")
    }

    private companion object {
        const val TAG = "ImageStore"
        const val STORAGE_TAG = "CloudBaseStorage"
    }
}
