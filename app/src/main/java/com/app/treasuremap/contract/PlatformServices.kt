package com.app.treasuremap.contract

import android.net.Uri
import com.app.treasuremap.contract.model.GeoPoint

/** 定位能力 */
interface LocationProvider {

    fun hasPermission(): Boolean

    /** 返回 null 表示获取失败（未授权 / 不可用 / 超时），调用方需自行降级 */
    suspend fun currentLocation(): GeoPoint?
}

/**
 * 图片能力。
 *
 * 返回的 String 是不透明引用，既不是 Uri 也不是文件路径，渲染前必须经 [resolveUri] 转换。
 */
interface ImageStore {

    /** 调起相机拍照，返回引用；用户取消返回 null */
    suspend fun captureFromCamera(): String?

    /** 从相册选图，返回引用；用户取消返回 null */
    suspend fun pickFromGallery(): String?

    /** 把引用转成可渲染的 Uri */
    fun resolveUri(ref: String): Uri

    /** 上传到云端存储，返回可直接写进数据库的 URL；失败返回 null */
    suspend fun upload(ref: String): String?
}
