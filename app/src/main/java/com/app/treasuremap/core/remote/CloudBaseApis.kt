package com.app.treasuremap.core.remote

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import java.util.UUID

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

    /**
     * 用 refresh_token 换新的 access_token。
     *
     * 服务端行为：原 refresh_token 用一次即作废，同时签发新的（登录响应里的
     * `expires_in` 是 7200 秒，所以 access_token 两小时必过期）。
     *
     * **不能带 Authorization**：实测带 Publishable Key 会被判
     * `401 token hash not match`，不带才返回 200。
     *
     * @throws CloudBaseException refresh_token 失效/过期时抛 400 invalid_grant
     */
    suspend fun refreshAccessToken(refreshToken: String): JsonObject? = client.objectOrNull(
        method = "POST",
        path = TOKEN_PATH,
        body = mapOf(
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
        ),
        // 空值 = 显式去掉这个头
        extraHeaders = mapOf("Authorization" to ""),
    )

    private companion object {
        /** 获取 / 刷新 token，走 grant_type 分流（refresh_token / password / client_credentials） */
        const val TOKEN_PATH = "/auth/v1/token"
    }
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

    /**
     * 写入找到者的留言。
     *
     * extra 存整段 JSON，所以先读出来合进 findNote 再整体写回，避免覆盖掉别的键。
     */
    suspend fun updateFindNote(id: String, note: String) {
        val row = getById(id) ?: return
        client.raw(
            method = "PATCH",
            path = "/v1/rdb/rest/treasures?id=eq.$id",
            jsonBody = gson.toJson(mapOf("extra" to mergeFindNote(row.extra, note))),
        )
    }

    private fun parseRows(text: String?): List<TreasureRow> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching { gson.fromJson<List<TreasureRow>>(text, rowListType) }
            .getOrDefault(emptyList())
    }
}

/**
 * 云存储上传：PG 云存储直传 —— 把文件字节 POST 到 `/v1/storages/object/{bucket}/{name}`，
 * 再拼一个同路径的下载地址返回。
 *
 * ⚠️ 本环境的云存储是 **PG 云存储**，不能用传统云存储的
 * `POST /v1/storages/get-objects-upload-info` + COS 直传那套：
 * 实测该接口对本环境只会返回
 * `pgstore: objectId must contain bucket prefix`（不带目录前缀）或
 * `STORAGE_CONTENT_LENGTH_REQUIRED`（带前缀），拿不到 uploadUrl。
 *
 * 下载地址能直接打开的前提是 **bucket 权限为"所有人可读"**；
 * 私有 bucket 只能用带签名的临时链接，而临时链接会过期，不能存进数据库。
 *
 * @param bucket 目标桶，取自 local.properties 的 CLOUDBASE_STORAGE_BUCKET，
 * 需先在 CloudBase 控制台创建（匿名身份无权建桶，会 403 STORAGE_ACCESS_DENIED）
 */
class StorageApi(
    private val client: CloudBaseClient,
    private val bucket: String,
) {

    /**
     * 上传图片，返回可直接写进数据库、渲染时可打开的 URL；失败返回 null。
     *
     * @param ext 扩展名，含点，如 `.jpg`
     */
    suspend fun uploadImage(bytes: ByteArray, ext: String = ".jpg"): String? {
        if (bucket.isBlank()) {
            Log.e(TAG, "上传失败：local.properties 里没配 CLOUDBASE_STORAGE_BUCKET")
            return null
        }

        // 只用安全字符，拼进 URL 不需要再编码
        val name = "${System.currentTimeMillis()}-" +
            "${UUID.randomUUID().toString().take(8)}$ext"
        val path = "$OBJECT_PATH/$bucket/$name"

        try {
            client.rawBody(
                method = "POST",
                path = path,
                body = bytes,
                contentType = "image/jpeg",
            )
        } catch (e: CloudBaseException) {
            Log.e(
                TAG,
                "上传失败 http=${e.statusCode} code=${e.code} msg=${e.message} path=$path " +
                    "size=${bytes.size}",
            )
            return null
        } catch (e: Exception) {
            Log.e(TAG, "上传异常 path=$path size=${bytes.size}", e)
            return null
        }

        val url = "${client.baseUrl}$path"
        Log.i(TAG, "上传成功 size=${bytes.size} url=$url")
        return url
    }

    private companion object {
        const val TAG = "CloudBaseStorage"

        /** PG 云存储的桶/对象路径，下载也走同一路径 */
        const val OBJECT_PATH = "/v1/storages/object"
    }
}
