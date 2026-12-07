package com.app.treasuremap.contract

import android.net.Uri
import com.app.treasuremap.contract.model.GeoPoint
import kotlinx.coroutines.flow.Flow

/** 定位能力 */
interface LocationProvider {

    fun hasPermission(): Boolean

    /** 返回 null 表示获取失败（未授权 / 不可用 / 超时），调用方需自行降级 */
    suspend fun currentLocation(): GeoPoint?

    /**
     * 持续定位流，供"走到附近"这类跟随用户移动的功能使用。
     *
     * 无权限、或定位客户端起不来时流直接结束（不发任何元素），调用方据此降级；
     * 单次定位失败只跳过一次，流本身继续。收集协程取消即停止定位并释放资源。
     *
     * @param intervalMs 定位回调间隔，实现方允许取比它更长的实际间隔
     */
    fun locationUpdates(intervalMs: Long = 2000L): Flow<GeoPoint>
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

    /** 从相册一次选多张，返回引用；用户取消返回空列表 */
    suspend fun pickFromGalleryMulti(maxItems: Int = 9): List<String> = listOfNotNull(pickFromGallery())

    /** 把引用转成可渲染的 Uri */
    fun resolveUri(ref: String): Uri

    /** 上传到云端存储，返回可直接写进数据库的 URL；失败返回 null */
    suspend fun upload(ref: String): String?
}
