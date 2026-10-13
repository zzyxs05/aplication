package com.app.treasuremap.feature.find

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

private val findHttpClient = OkHttpClient()

/**
 * 宝藏图片：photoRef 为空或加载失败时显示占位 emoji。
 *
 * 项目没有图片加载库：网络引用用工程已有 OkHttp 下载字节流，本地引用走 ContentResolver；
 * 统一按显示尺寸采样解码，避免整图进内存。
 */
@Composable
internal fun TreasurePhoto(
    photoRef: String,
    deps: AppDependencies,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, photoRef) {
        value = withContext(Dispatchers.IO) {
            val uri = photoRef.takeIf { it.isNotBlank() }?.let { deps.imageStore.resolveUri(it) }
            loadBitmap(context, uri)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image == null) {
            Text(text = "🖼️", fontSize = 34.sp)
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

private const val PHOTO_MAX_PX = 1080

private fun loadBitmap(context: Context, uri: Uri?): Bitmap? = runCatching {
    if (uri == null) return null
    val bytes = when (uri.scheme) {
        "http", "https" -> {
            findHttpClient.newCall(Request.Builder().url(uri.toString()).build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            } ?: return null
        }
        else -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    }
    decodeSampled(bytes, PHOTO_MAX_PX)
}.getOrNull()

/** 两遍解码：先只读尺寸算出采样率，再真正解码 */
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
