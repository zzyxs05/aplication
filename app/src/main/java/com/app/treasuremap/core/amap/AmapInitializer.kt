package com.app.treasuremap.core.amap

import android.content.Context
import com.amap.api.location.AMapLocationClient
import com.amap.api.maps.MapsInitializer

/**
 * 高德 SDK 初始化。
 *
 * 必须在创建任何 MapView / AMapLocationClient 之前调用：高德强制隐私合规声明，
 * 未声明时地图空白且不报错。API Key 由 AndroidManifest 注入，这里不用设。
 */
object AmapInitializer {

    private var initialized = false

    /** @param privacyAgreed 用户是否已同意隐私政策（当前默认 true） */
    fun init(context: Context, privacyAgreed: Boolean = true) {
        if (initialized) return
        val app = context.applicationContext

        MapsInitializer.updatePrivacyShow(app, true, privacyAgreed)
        MapsInitializer.updatePrivacyAgree(app, privacyAgreed)
        AMapLocationClient.updatePrivacyShow(app, true, privacyAgreed)
        AMapLocationClient.updatePrivacyAgree(app, privacyAgreed)

        initialized = true
    }
}
