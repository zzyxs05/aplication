package com.app.treasuremap.core.remote

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** CloudBase 的业务错误，保留原始 statusCode 与 code 供上层区分具体原因 */
class CloudBaseException(
    val statusCode: Int,
    val code: String?,
    message: String,
) : Exception(message) {

    /** access_token 过期：refresh_token 还有效的话可以续期后重试 */
    fun isTokenExpired(): Boolean = statusCode == 401 && code == "ACCESS_TOKEN_EXPIRED"
}

/**
 * CloudBase HTTP API 的薄封装。
 *
 * accessToken 未登录时是 Publishable Key（匿名身份），登录后换成用户的 access_token；
 * 所有业务错误统一抛 [CloudBaseException]。
 */
class CloudBaseClient(
    envId: String,
    initialToken: String,
) {

    /** PG 云存储的下载地址要拼在网关域名下，所以对 StorageApi 只读开放 */
    val baseUrl = "https://$envId.api.tcloudbasegateway.com"

    /** 会被登录/登出替换，所以是可变的 */
    @Volatile
    var accessToken: String = initialToken
        private set

    /**
     * 收到 401 `ACCESS_TOKEN_EXPIRED` 时执行的续期动作，返回 true 表示已换到新 token。
     * 由 AppContainer 注入（用 refresh_token 换新的 access_token 并落盘）；
     * 不注入则维持原行为：过期就是过期，交给上层报错。
     */
    @Volatile
    var onAccessTokenExpired: (suspend () -> Boolean)? = null

    /** 有请求正在续期，避免并发重复刷（refresh_token 用一次就作废） */
    @Volatile
    private var refreshing = false

    private val refreshMutex = Mutex()

    private val gson = Gson()

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun updateAccessToken(newToken: String) {
        accessToken = newToken
    }

    /**
     * 发请求，返回响应体文本。
     *
     * token 过期时会先调 [onAccessTokenExpired] 续期，再用新 token 重试一次。
     * @return 成功且响应体非空 → 文本；成功但无内容 → null
     * @throws CloudBaseException 非 2xx（续期后仍失败则抛重试那次的错）
     */
    suspend fun raw(
        method: String,
        path: String,
        jsonBody: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String? = withContext(Dispatchers.IO) {
        executeWithRetry { token ->
            buildRequest(token, method, path, extraHeaders) {
                when (method.uppercase()) {
                    "GET" -> get()
                    "DELETE" -> delete()
                    else -> {
                        val payload = (jsonBody ?: "{}")
                            .toRequestBody("application/json".toMediaType())
                        when (method.uppercase()) {
                            "POST" -> post(payload)
                            "PUT" -> put(payload)
                            "PATCH" -> patch(payload)
                            else -> error("不支持的 HTTP method: $method")
                        }
                    }
                }
            }
        }
    }

    /**
     * 发二进制体请求（PG 云存储直传文件用），返回响应体文本。
     * 同样支持 token 过期自动续期重试。
     * @throws CloudBaseException 非 2xx
     */
    suspend fun rawBody(
        method: String,
        path: String,
        body: ByteArray,
        contentType: String,
    ): String? = withContext(Dispatchers.IO) {
        val payload = body.toRequestBody(contentType.toMediaType())
        executeWithRetry { token ->
            buildRequest(token, method, path, extraHeaders = emptyMap()) {
                when (method.uppercase()) {
                    "POST" -> post(payload)
                    "PUT" -> put(payload)
                    else -> error("不支持的 HTTP method: $method")
                }
            }
        }
    }

    /** 按当前（或续期后的）token 发一次请求，401 过期时续期后重试一次 */
    private suspend fun executeWithRetry(makeRequest: (String) -> Request): String? {
        val usedToken = accessToken
        return try {
            call(makeRequest(usedToken))
        } catch (e: CloudBaseException) {
            if (!e.isTokenExpired() || !refreshToken(usedToken)) throw e
            call(makeRequest(accessToken))
        }
    }

    /**
     * 续期。只在 token 还是请求里用过的那一份时才真正去刷——
     * 别的协程可能已经刷过了（refresh_token 一次性，重复刷会作废）。
     */
    private suspend fun refreshToken(staleToken: String): Boolean {
        val action = onAccessTokenExpired ?: return false
        return refreshMutex.withLock {
            if (refreshing) return@withLock false // 正在刷（通常是续期请求自己又401），别递归
            if (accessToken != staleToken) return@withLock true
            refreshing = true
            try {
                action()
            } finally {
                refreshing = false
            }
        }
    }

    private fun buildRequest(
        token: String,
        method: String,
        path: String,
        extraHeaders: Map<String, String>,
        configure: Request.Builder.() -> Unit,
    ): Request {
        val builder = Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")

        // 值为空 = 明确不要这个头（默认会带上 token，个别接口必须不带）
        extraHeaders.forEach { (key, value) ->
            builder.removeHeader(key)
            if (value.isNotBlank()) builder.header(key, value)
        }
        builder.configure()
        return builder.build()
    }

    private fun call(request: Request): String? =
        http.newCall(request).execute().use { response ->
            val text = response.body?.string()
            if (!response.isSuccessful) throw toException(response.code, text)
            text?.takeIf { it.isNotBlank() }
        }

    suspend fun objectOrNull(
        method: String,
        path: String,
        body: Any? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JsonObject? {
        val text = raw(method, path, body?.let { gson.toJson(it) }, extraHeaders) ?: return null
        return runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull()
    }

    suspend fun arrayOrNull(
        method: String,
        path: String,
        body: Any? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JsonArray? {
        val text = raw(method, path, body?.let { gson.toJson(it) }, extraHeaders) ?: return null
        return runCatching { gson.fromJson(text, JsonArray::class.java) }.getOrNull()
    }

    private fun toException(status: Int, text: String?): CloudBaseException {
        if (text.isNullOrBlank()) {
            return CloudBaseException(status, null, "HTTP $status：服务端未返回内容")
        }
        return runCatching {
            val obj = gson.fromJson(text, JsonObject::class.java)
            CloudBaseException(
                statusCode = status,
                code = obj.get("code")?.takeIf { !it.isJsonNull }?.asString,
                message = obj.get("message")?.takeIf { !it.isJsonNull }?.asString ?: text,
            )
        }.getOrElse { CloudBaseException(status, null, text) }
    }
}
