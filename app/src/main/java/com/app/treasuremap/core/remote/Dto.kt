package com.app.treasuremap.core.remote

import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.google.gson.annotations.SerializedName

/** treasures 表的一行。单独定义 DTO，契约层就不必绑定具体 JSON 库 */
data class TreasureRow(
    val id: String,
    val lat: Double,
    val lng: Double,
    @SerializedName("spot_key") val spotKey: String,
    @SerializedName("ordinal_in_spot") val ordinalInSpot: Int,
    val message: String,
    @SerializedName("photo_url") val photoUrl: String? = null,
    @SerializedName("created_by") val createdBy: String,
    val anonymous: Boolean = false,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("found_by") val foundBy: String? = null,
    @SerializedName("found_at") val foundAt: Long? = null,
    @SerializedName("read_at") val readAt: Long? = null,
    // v2 预留字段，当前不用
    val tags: String? = null,
    val category: String? = null,
    val extra: String? = null,
)

fun TreasureRow.toDomain(): Treasure = Treasure(
    id = id,
    point = GeoPoint(lat, lng),
    spotKey = spotKey,
    ordinalInSpot = ordinalInSpot,
    message = message,
    photoRef = photoUrl.orEmpty(),
    createdAt = createdAt,
    createdBy = createdBy,
    anonymous = anonymous,
    foundBy = foundBy,
    foundAt = foundAt,
)

fun Treasure.toRow(): TreasureRow = TreasureRow(
    id = id,
    lat = point.lat,
    lng = point.lng,
    spotKey = spotKey,
    ordinalInSpot = ordinalInSpot,
    message = message,
    photoUrl = photoRef.takeIf { it.isNotBlank() },
    createdBy = createdBy,
    anonymous = anonymous,
    createdAt = createdAt,
    foundBy = foundBy,
    foundAt = foundAt,
    readAt = null,
)
