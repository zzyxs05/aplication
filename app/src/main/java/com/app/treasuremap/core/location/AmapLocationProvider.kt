package com.app.treasuremap.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.app.treasuremap.contract.LocationProvider
import com.app.treasuremap.contract.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 高德定位实现。
 *
 * `currentLocation()` 在无定位权限、超时（10 秒）、高德 errorCode != 0 三种情况下返回 null。
 */
class AmapLocationProvider(private val context: Context) : LocationProvider {

    override fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override suspend fun currentLocation(): GeoPoint? {
        if (!hasPermission()) return null

        return withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val client = AMapLocationClient(context.applicationContext)
                var finished = false

                // 无论成功、失败还是被取消都走这里释放资源，避免重复回调
                fun finish(result: GeoPoint?) {
                    if (finished) return
                    finished = true
                    runCatching {
                        client.stopLocation()
                        client.onDestroy()
                    }
                    if (cont.isActive) cont.resume(result)
                }

                cont.invokeOnCancellation { finish(null) }

                client.setLocationOption(
                    AMapLocationClientOption().apply {
                        // 显式 setter：高德这些方法的 getter 命名不统一，Kotlin 属性语法不保证能合成
                        setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy)
                        setOnceLocation(true)        // 只要一次，不要持续回调
                        setNeedAddress(false)        // 不做逆地理编码，省一次网络请求
                        setLocationCacheEnable(false)
                        setHttpTimeOut(8000)
                    }
                )

                client.setLocationListener { location ->
                    val point = location
                        ?.takeIf { it.errorCode == 0 }
                        ?.let { GeoPoint(it.latitude, it.longitude) }
                    finish(point)
                }

                client.startLocation()
            }
        }
    }

    /**
     * 持续定位。
     *
     * 高德的客户端内部走主线程 Looper，所以在 [flowOn] 里固定到主线程创建；
     * 构建失败（如 SDK 未初始化）时直接结束流，不抛给调用方。
     */
    override fun locationUpdates(intervalMs: Long): Flow<GeoPoint> = callbackFlow {
        if (!hasPermission()) {
            close()
            return@callbackFlow
        }

        val client = runCatching { AMapLocationClient(context.applicationContext) }.getOrNull()
        if (client == null) {
            close()
            return@callbackFlow
        }

        client.setLocationOption(
            AMapLocationClientOption().apply {
                setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy)
                setOnceLocation(false)
                setInterval(intervalMs.coerceAtLeast(MIN_INTERVAL_MS))
                setNeedAddress(false)
                setLocationCacheEnable(false)
                setHttpTimeOut(8000)
            }
        )

        client.setLocationListener { location ->
            // 单次失败由 SDK 自己重试，这里只丢弃这一次回调，不结束整条流
            if (location == null || location.errorCode != 0) return@setLocationListener
            trySend(GeoPoint(location.latitude, location.longitude))
        }

        client.startLocation()

        awaitClose {
            runCatching {
                client.stopLocation()
                client.onDestroy()
            }
        }
    }.flowOn(Dispatchers.Main.immediate)

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val MIN_INTERVAL_MS = 1000L
    }
}
