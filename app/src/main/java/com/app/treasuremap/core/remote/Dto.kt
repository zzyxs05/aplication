package com.app.treasuremap.core.remote

import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import com.google.gson.Gson
import com.google.gson.JsonObject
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
    /** JSON 文本；目前只放找到者的留言 */
    val extra: String? = null,
)

/**
 * extra 是自由文本列，只能存 JSON。
 *
 * 不新增数据库列：建表 SQL 里没有 find_note 字段，加列就要每个人重新执行一遍 DDL，
 * 而 extra 本就是留给这类扩展的。
 */
private const val EXTRA_FIND_NOTE = "findNote"

private val dtoGson = Gson()

private fun noteFromExtra(extra: String?): String? = runCatching {
    dtoGson.fromJson(extra, JsonObject::class.java)
        ?.get(EXTRA_FIND_NOTE)
        ?.takeIf { !it.isJsonNull }
        ?.asString
}.getOrNull()?.takeIf { it.isNotBlank() }

/** 只写 findNote 一个键；要保留 extra 里的其它键请用 [mergeFindNote] */
private fun extraWithNote(note: String?): String? =
    note?.takeIf { it.isNotBlank() }?.let {
        dtoGson.toJson(JsonObject().apply { addProperty(EXTRA_FIND_NOTE, it) })
    }

/** 在已有 extra 上追加 / 覆盖 findNote，保留其它键 */
internal fun mergeFindNote(existing: String?, note: String): String {
    val obj = runCatching { dtoGson.fromJson(existing, JsonObject::class.java) }.getOrNull()
        ?: JsonObject()
    obj.addProperty(EXTRA_FIND_NOTE, note)
    return dtoGson.toJson(obj)
}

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
    findNote = noteFromExtra(extra),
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
    extra = extraWithNote(findNote),
)
