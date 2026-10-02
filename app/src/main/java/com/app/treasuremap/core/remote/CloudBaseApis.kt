package com.app.treasuremap.core.remote

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/** 认证接口：发码 → 校验 → signup（signup 同时绑定 username 和 password） */
class AuthApi(private val client: CloudBaseClient) {

    /**
     * 发邮箱验证码。
     * @param target `NON_USER` 账号不存在才发（注册用）；`ANY` 不限制（登录用）
     * @return verification_id，失败抛 CloudBaseException
     */
    suspend fun sendEmailCode(email: String, target: String): String? {
        val obj = client.objectOrNull(
            method = "POST",
            path = "/auth/v1/verification",
            body = mapOf("email" to email, "target" to target),
        )
        return obj?.get("verification_id")?.takeIf { !it.isJsonNull }?.asString
    }

    /** 校验验证码 → verification_token */
    suspend fun verifyCode(verificationId: String, code: String): String? {
        val obj = client.objectOrNull(
            method = "POST",
            path = "/auth/v1/verification/verify",
            body = mapOf(
                "verification_id" to verificationId,
                "verification_code" to code,
            ),
        )
        return obj?.get("verification_token")?.takeIf { !it.isJsonNull }?.asString
    }

    /** 注册并绑定自定义 ID + 密码 */
    suspend fun signUp(
        email: String,
        verificationToken: String,
        userId: String,
        password: String,
    ): JsonObject? = client.objectOrNull(
        method = "POST",
        path = "/auth/v1/signup",
        body = mapOf(
            "email" to email,
            "verification_token" to verificationToken,
            "username" to userId,
            "password" to password,
        ),
    )

    /** 用户名 + 密码登录 */
    suspend fun signIn(userId: String, password: String): JsonObject? = client.objectOrNull(
        method = "POST",
        path = "/auth/v1/signin",
        body = mapOf("username" to userId, "password" to password),
    )
}

/** treasures 表读写（PostgREST 风格，查询条件直接拼在 URL 上，如 `?id=eq.xxx`） */
class TreasureApi(
    private val client: CloudBaseClient,
    private val gson: Gson,
) {

    private val rowListType = object : TypeToken<List<TreasureRow>>() {}.type

    suspend fun listAll(): List<TreasureRow> =
        parseRows(client.raw("GET", "/v1/rdb/rest/treasures?select=*"))

    suspend fun getById(id: String): TreasureRow? {
        val text = client.raw(
            "GET",
            "/v1/rdb/rest/treasures?id=eq.$id&select=*&limit=1",
        )
        return parseRows(text).firstOrNull()
    }

    suspend fun insert(row: TreasureRow) {
        client.raw(
            method = "POST",
            path = "/v1/rdb/rest/treasures",
            jsonBody = gson.toJson(row),
            extraHeaders = mapOf("Prefer" to "return=representation"),
        )
    }

    /** 标记找到；条件带 `found_by=is.null`，保证全局只被找到一次 */
    suspend fun markFound(id: String, foundBy: String, foundAt: Long) {
        client.raw(
            method = "PATCH",
            path = "/v1/rdb/rest/treasures?id=eq.$id&found_by=is.null",
            jsonBody = gson.toJson(mapOf("found_by" to foundBy, "found_at" to foundAt)),
        )
    }

    /** 把某人的未读通知全部标记已读 */
    suspend fun markAllRead(ownerId: String) {
        client.raw(
            method = "PATCH",
            path = "/v1/rdb/rest/treasures" +
                "?created_by=eq.$ownerId&found_by=not.is.null&read_at=is.null",
            jsonBody = gson.toJson(mapOf("read_at" to System.currentTimeMillis())),
        )
    }

    private fun parseRows(text: String?): List<TreasureRow> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching { gson.fromJson<List<TreasureRow>>(text, rowListType) }
            .getOrDefault(emptyList())
    }
}

/**
 * 云存储上传：取上传信息 → PUT 到 COS 直传地址 → 返回 downloadUrl。
 * 第二步是另一个域名和另一套鉴权头，所以不走 CloudBaseClient。
 */
class StorageApi(
    private val client: CloudBaseClient,
    private val uploader: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build(),
) {

    /**
     * 上传图片，返回可直接访问的 downloadUrl；失败返回 null。
     * @param ext 扩展名，含点，如 `.jpg`
     */
    suspend fun uploadImage(bytes: ByteArray, ext: String = ".jpg"): String? {
        val objectId = "treasures/${System.currentTimeMillis()}-" +
            "${UUID.randomUUID().toString().take(8)}$ext"

        // 步骤 1：取上传信息
        val infoArray = client.arrayOrNull(
            method = "POST",
            path = "/v1/storages/get-objects-upload-info",
            body = listOf(mapOf("objectId" to objectId)),
        ) ?: return null

        val info = infoArray.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val uploadUrl = info.stringOrNull("uploadUrl") ?: return null
        val authorization = info.stringOrNull("authorization") ?: return null
        val token = info.stringOrNull("token") ?: return null
        val meta = info.stringOrNull("cloudObjectMeta") ?: return null
        val downloadUrl = info.stringOrNull("downloadUrl") ?: return null

        // 步骤 2：PUT 到 COS
        val success = putToCos(uploadUrl, bytes, authorization, token, meta)
        return if (success) downloadUrl else null
    }

    private suspend fun putToCos(
        url: String,
        bytes: ByteArray,
        authorization: String,
        token: String,
        meta: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", authorization)
            .header("X-Cos-Security-Token", token)
            .header("X-Cos-Meta-Fileid", meta)
            .put(bytes.toRequestBody("image/jpeg".toMediaType()))
            .build()

        runCatching {
            uploader.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString
}
