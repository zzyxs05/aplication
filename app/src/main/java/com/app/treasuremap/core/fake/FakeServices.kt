package com.app.treasuremap.core.fake

import android.net.Uri
import com.app.treasuremap.contract.ImageStore
import com.app.treasuremap.contract.LocationProvider
import com.app.treasuremap.contract.model.GeoPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow

/**
 * 假定位：始终返回同一个坐标。
 *
 * @param defaultPoint 固定返回的坐标，调试时换成自己的位置
 * @param granted      设为 false 可模拟"用户拒绝定位权限"，用来验证降级路径
 */
class FakeLocationProvider(
    val defaultPoint: GeoPoint = GeoPoint(39.9087, 116.3975),
    private val granted: Boolean = true,
) : LocationProvider {

    override fun hasPermission(): Boolean = granted

    override suspend fun currentLocation(): GeoPoint? = if (granted) defaultPoint else null

    /** 原地不动地反复上报同一个点，配合界面调试"接近提醒"的阈值分支 */
    override fun locationUpdates(intervalMs: Long): Flow<GeoPoint> {
        if (!granted) return emptyFlow()
        return flow {
            while (true) {
                emit(defaultPoint)
                delay(intervalMs.coerceAtLeast(500L))
            }
        }
    }
}

/** 假图片：不调相机，直接返回 fake:// 占位引用（无法真正渲染） */
class FakeImageStore : ImageStore {

    override suspend fun captureFromCamera(): String =
        "fake://camera/${System.currentTimeMillis()}"

    override suspend fun pickFromGallery(): String =
        "fake://gallery/${System.currentTimeMillis()}"

    override fun resolveUri(ref: String): Uri = Uri.parse(ref)

    /** 假上传：不真的上传，直接返回一个假的 URL */
    override suspend fun upload(ref: String): String = "https://fake.local/${ref.hashCode()}.jpg"
}
