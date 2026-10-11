package com.app.treasuremap.feature.bury

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * 定位与相机权限的判定与申请清单。
 *
 * 申请动作由页面用 rememberLauncherForActivityResult 发起：
 * 权限属于"当前这一次操作"的授权，放到应用启动时一次性要，用户不知道这些权限要干什么。
 */
object BuryPermissions {

    /** 声明了精确或粗略定位任意一个就算有定位能力 */
    val LOCATION = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    val CAMERA = arrayOf(Manifest.permission.CAMERA)

    fun locationGranted(context: Context): Boolean = LOCATION.any { granted(context, it) }

    fun cameraGranted(context: Context): Boolean = granted(context, Manifest.permission.CAMERA)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
