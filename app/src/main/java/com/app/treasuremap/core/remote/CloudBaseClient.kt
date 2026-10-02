package com.app.treasuremap.core.remote

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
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
) : Exception(message)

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

    private val baseUrl = "https://$envId.api.tcloudbasegateway.com"

    /** 会被登录/登出替换，所以是可变的 */
    @Volatile
    var accessToken: String = initialToken
        private set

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
     * @return 成功且响应体非空 → 文本；成功但无内容 → null
     * @throws CloudBaseException 非 2xx
     */
    suspend fun raw(
        method: String,
        path: String,
        jsonBody: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String? = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")

        extraHeaders.forEach { (key, value) -> builder.header(key, value) }

        when (method.uppercase()) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            else -> {
                val media = "application/json".toMediaType()
                val payload = (jsonBody ?: "{}").toRequestBody(media)
                when (method.uppercase()) {
                    "POST" -> builder.post(payload)
                    "PUT" -> builder.put(payload)
                    "PATCH" -> builder.patch(payload)
                    else -> error("不支持的 HTTP method: $method")
                }
            }
        }

        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string()
            if (!response.isSuccessful) throw toException(response.code, text)
            text?.takeIf { it.isNotBlank() }
        }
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
