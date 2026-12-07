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
    val name: String? = null,
    @SerializedName("photo_url") val photoUrl: String? = null,
    /** 多图：JSON 数组字符串。优先于 photo_url；旧数据该列为 null */
    @SerializedName("photo_urls") val photoUrls: String? = null,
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

/** 埋藏者留给下一位的线索，同样塞进 extra，不新增列 */
private const val EXTRA_CLUE = "clue"

private val dtoGson = Gson()

/** 读多图列；空/坏数据回退到旧的 photo_url 单列 */
private fun photoUrlsFrom(row: TreasureRow): List<String> {
    val fromColumn = runCatching {
        dtoGson.fromJson(row.photoUrls, Array<String>::class.java)?.toList()
    }.getOrNull()?.filter { it.isNotBlank() }
    if (!fromColumn.isNullOrEmpty()) return fromColumn
    return listOfNotNull(row.photoUrl?.takeIf { it.isNotBlank() })
}

private fun JsonObject.stringOrNull(key: String): String? =
    get(key)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }

private fun extraField(extra: String?, key: String): String? = runCatching {
    dtoGson.fromJson(extra, JsonObject::class.java)?.stringOrNull(key)
}.getOrNull()

private fun noteFromExtra(extra: String?): String? = extraField(extra, EXTRA_FIND_NOTE)

private fun clueFromExtra(extra: String?): String? = extraField(extra, EXTRA_CLUE)

/** 把 findNote 与 clue 一起写进 extra；两个都空就不写 extra */
private fun extraWith(findNote: String?, clue: String?): String? {
    val note = findNote?.takeIf { it.isNotBlank() }
    val hint = clue?.takeIf { it.isNotBlank() }
    if (note == null && hint == null) return null
    return dtoGson.toJson(JsonObject().apply {
        note?.let { addProperty(EXTRA_FIND_NOTE, it) }
        hint?.let { addProperty(EXTRA_CLUE, it) }
    })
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
    name = name.orEmpty(),
    message = message,
    photoUrls = photoUrlsFrom(this),
    createdAt = createdAt,
    createdBy = createdBy,
    anonymous = anonymous,
    foundBy = foundBy,
    foundAt = foundAt,
    findNote = noteFromExtra(extra),
    clue = clueFromExtra(extra),
)

fun Treasure.toRow(): TreasureRow = TreasureRow(
    id = id,
    lat = point.lat,
    lng = point.lng,
    spotKey = spotKey,
    ordinalInSpot = ordinalInSpot,
    name = name.takeIf { it.isNotBlank() },
    message = message,
    photoUrl = photoUrls.firstOrNull()?.takeIf { it.isNotBlank() },
    photoUrls = photoUrls.filter { it.isNotBlank() }
        .takeIf { it.isNotEmpty() }
        ?.let { dtoGson.toJson(it) },
    createdBy = createdBy,
    anonymous = anonymous,
    createdAt = createdAt,
    foundBy = foundBy,
    foundAt = foundAt,
    readAt = null,
    extra = extraWith(findNote, clue),
)
