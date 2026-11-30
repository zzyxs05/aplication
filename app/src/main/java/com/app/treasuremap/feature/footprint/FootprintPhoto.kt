package com.app.treasuremap.feature.footprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

private val photoHttpClient = OkHttpClient()

/**
 * 足迹缩略图：photoRef 为空或加载失败时显示占位 emoji。
 *
 * 引用一律先过 ImageStore.resolveUri 再按 scheme 分流，不自己猜"是不是网络地址"——
 * 契约里规定了引用是不透明字符串，scheme 判断只能有一处。
 */
@Composable
internal fun FootprintPhoto(
    photoRef: String,
    deps: AppDependencies,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, photoRef) {
        value = withContext(Dispatchers.IO) {
            val uri = photoRef.takeIf { it.isNotBlank() }?.let { deps.imageStore.resolveUri(it) }
            loadThumbnail(context, uri)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image == null) {
            Text(text = "🖼️", fontSize = 26.sp)
        } else {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private const val THUMB_MAX_PX = 240

private fun loadThumbnail(context: Context, uri: Uri?): Bitmap? = runCatching {
    if (uri == null) return null

    val bytes = when (uri.scheme) {
        "http", "https" -> photoHttpClient
            .newCall(Request.Builder().url(uri.toString()).build())
            .execute()
            .use { resp -> if (resp.isSuccessful) resp.body?.bytes() else null }

        else -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } ?: return null

    decodeSampled(bytes, THUMB_MAX_PX)
}.getOrNull()

/** 两遍解码：先读尺寸定采样率，再真正解码，避免整图进内存 */
private fun decodeSampled(bytes: ByteArray, maxPx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxPx || bounds.outHeight / sample > maxPx) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}.getOrNull()
