package com.app.treasuremap.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.app.treasuremap.contract.LocationProvider
import com.app.treasuremap.contract.model.GeoPoint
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

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
