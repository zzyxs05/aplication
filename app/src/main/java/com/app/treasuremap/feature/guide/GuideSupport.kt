package com.app.treasuremap.feature.guide

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.app.treasuremap.contract.model.GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 走到这个距离内震动一次 */
internal const val NEAR_RADIUS_M = 50.0

/** 到脚下再震一次，手感更强 */
internal const val TOUCH_RADIUS_M = 10.0

/**
 * 离开这个距离才允许下一次提醒。
 *
 * 阈值上留 15m 缓冲：GPS 在阈值附近来回跳时，没有缓冲会连着震个不停。
 */
internal const val REARM_MARGIN_M = 15.0

/** 两点间的大圆距离（米）。本模块自算，不引用 core 的实现 */
internal fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
    val earthRadiusM = 6371000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val h = sin(dLat / 2) * sin(dLat / 2) +
        cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * earthRadiusM * atan2(sqrt(h), sqrt(1 - h))
}

/** 从 [from] 看向 [to] 的方位角，0 = 正北，顺时针增大 */
internal fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLng = Math.toRadians(to.lng - from.lng)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return normalizeDegrees(Math.toDegrees(atan2(y, x)))
}

/** 把任意角度折到 [0, 360) */
internal fun normalizeDegrees(degrees: Double): Double {
    val mod = degrees % 360.0
    return if (mod < 0) mod + 360.0 else mod
}

/** 距离展示：1 公里内显示米，超过显示公里（保留一位小数） */
internal fun formatDistance(meters: Double): String =
    if (meters < 1000.0) "${meters.toInt()}m" else "%.1fkm".format(meters / 1000.0)

/** 精细或粗略任一授权即可 */
internal val GUIDE_LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

internal fun guideLocationGranted(context: Context): Boolean =
    GUIDE_LOCATION_PERMISSIONS.any { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

/**
 * 手机朝向（方位角，0 = 正北，顺时针）。
 *
 * 用旋转矢量传感器算，比已废弃的 TYPE_ORIENTATION 稳；设备没有这个传感器时
 * 状态保持 null，界面退回"正北朝上"的静态箭头，而不是干脆不给方向。
 */
@Composable
internal fun rememberDeviceAzimuth(): MutableState<Float?> {
    val context = LocalContext.current
    val azimuth = remember { mutableStateOf<Float?>(null) }

    DisposableEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        if (manager == null || sensor == null) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                private val rotation = FloatArray(9)
                private val orientation = FloatArray(3)

                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    SensorManager.getOrientation(rotation, orientation)
                    azimuth.value = normalizeDegrees(Math.toDegrees(orientation[0].toDouble()))
                        .toFloat()
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        }
    }

    return azimuth
}

/**
 * 震动提醒。
 *
 * 走系统 Vibrator 而不是 Compose 的 HapticFeedback：后者的强弱完全由系统设置决定，
 * 关掉触感反馈就什么都不会发生，演示现场很容易被误判成"功能没做"。
 */
internal fun vibrate(context: Context, pattern: LongArray) {
    val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
    if (!vibrator.hasVibrator()) return
    runCatching { vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
}
