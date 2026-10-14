package com.app.treasuremap.core.remote

import android.util.Log
import com.app.treasuremap.contract.RegisterResult
import com.app.treasuremap.contract.SendCodeResult
import com.app.treasuremap.contract.UserRepository
import com.app.treasuremap.core.util.TokenStore

/**
 * 用户体系实现：邮箱验证码注册（同一次提交里绑定自定义 ID + 密码），之后用 ID + 密码登录。
 *
 * 登录成功后把 CloudBaseClient 的 token 换成用户 access_token。契约里只返回
 * Boolean / RegisterResult，拿不到原始错误码，所以详细原因都打到 Logcat（tag = CloudBaseUser）。
 */
class CloudBaseUserRepository(
    private val authApi: AuthApi,
    private val client: CloudBaseClient,
    private val tokenStore: TokenStore,
    private val publishableKey: String,
) : UserRepository {

    /** 发码与校验之间要带上 verification_id，先暂存 */
    private var pendingVerificationId: String? = null

    override suspend fun sendEmailCode(email: String): SendCodeResult {
        return try {
            // target 只能传 "ANY"：官方示例的 "NON_USER" 实测会返回 HTTP 400
            // INVALID_ARGUMENT（该枚举由 protobuf 定义，不能照抄文档）
            val id = authApi.sendEmailCode(email, target = "ANY")
            if (id == null) {
                SendCodeResult.Failed("服务端没有返回 verification_id")
            } else {
                pendingVerificationId = id
                SendCodeResult.Sent
            }
        } catch (e: CloudBaseException) {
            Log.e(TAG, "发验证码失败 http=${e.statusCode} code=${e.code} msg=${e.message}")
            SendCodeResult.Failed(e.message ?: "服务端返回 ${e.statusCode}")
        } catch (e: Exception) {
            Log.e(TAG, "发验证码异常", e)
            SendCodeResult.Failed(reasonOf(e))
        }
    }

    override suspend fun register(
        email: String,
        code: String,
        userId: String,
        password: String,
    ): RegisterResult {
        val verificationId = pendingVerificationId
            ?: return RegisterResult.Failed("请先点击「发送」获取验证码")

        val verificationToken = try {
            authApi.verifyCode(verificationId, code)
        } catch (e: CloudBaseException) {
            Log.e(TAG, "校验验证码失败 http=${e.statusCode} code=${e.code} msg=${e.message}")
            return RegisterResult.InvalidCode
        } ?: return RegisterResult.InvalidCode

        val result = try {
            authApi.signUp(email, verificationToken, userId, password)
        } catch (e: CloudBaseException) {
            Log.e(TAG, "注册失败 http=${e.statusCode} code=${e.code} msg=${e.message}")
            // "ID 已被占用"的错误码未实测过，这里用关键字宽松匹配兜底
            val text = "${e.code.orEmpty()} ${e.message}"
            return when {
                text.contains("exist", ignoreCase = true) ||
                    text.contains("occupied", ignoreCase = true) -> RegisterResult.IdTaken
                else -> RegisterResult.Failed(e.message ?: "注册失败，请稍后重试")
            }
        } ?: return RegisterResult.Failed("注册失败：服务端未返回数据")

        val accessToken = result.get("access_token")?.takeIf { !it.isJsonNull }?.asString
            ?: return RegisterResult.Failed("注册失败：响应里没有 access_token")
        val refreshToken = result.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString

        applySession(accessToken, refreshToken, userId)
        return RegisterResult.Success(userId)
    }

    override suspend fun signIn(userId: String, password: String): Boolean {
        val result = try {
            authApi.signIn(userId, password)
        } catch (e: CloudBaseException) {
            Log.e(TAG, "登录失败 http=${e.statusCode} code=${e.code} msg=${e.message}")
            return false
        } catch (e: Exception) {
            Log.e(TAG, "登录异常", e)
            return false
        } ?: return false
        val accessToken = result.get("access_token")?.takeIf { !it.isJsonNull }?.asString
            ?: return false
        val refreshToken = result.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString

        applySession(accessToken, refreshToken, userId)
        return true
    }

    /**
     * access_token 过期（2 小时）时用 refresh_token 换新的。
     *
     * refresh_token 是一次性的：服务端换完会发新的，所以每次都要连着存回去，
     * 否则下次就没得刷了。这里沿用本地 user_id，不用响应里的 `sub`——
     * sub 是数字用户 ID，而业务表存的是登录名。
     *
     * @return 是否换到了新 token
     */
    suspend fun refreshSession(): Boolean {
        val refreshToken = tokenStore.refreshToken() ?: return false
        val userId = tokenStore.userId() ?: return false

        val result = try {
            authApi.refreshAccessToken(refreshToken)
        } catch (e: CloudBaseException) {
            // 400 invalid_grant = refresh_token 也过期了/已被别人刷过，只能重新登录
            Log.e(TAG, "刷新 token 失败 http=${e.statusCode} code=${e.code} msg=${e.message}")
            return false
        } catch (e: Exception) {
            Log.e(TAG, "刷新 token 异常", e)
            return false
        }

        val accessToken = result?.get("access_token")?.takeIf { !it.isJsonNull }?.asString
        if (accessToken == null) {
            Log.e(TAG, "刷新 token 失败：响应里没有 access_token body=$result")
            return false
        }
        val newRefreshToken = result.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString
            ?: refreshToken

        applySession(accessToken, newRefreshToken, userId)
        Log.i(TAG, "token 已刷新")
        return true
    }

    override suspend fun currentUser(): String? {
        val token = tokenStore.accessToken() ?: return null
        val userId = tokenStore.userId() ?: return null
        // 冷启动时把持久化的 token 装回客户端，否则请求还是匿名身份
        client.updateAccessToken(token)
        return userId
    }

    override suspend fun lastUserId(): String? = tokenStore.rememberedUserId()

    override suspend fun logout() {
        // 只清会话；rememberedUserId 要留着，登录页靠它自动填充
        tokenStore.clearSession()
        // 退回匿名身份，否则登出后仍带着上一个用户的 token
        client.updateAccessToken(publishableKey)
        pendingVerificationId = null
    }

    private fun applySession(accessToken: String, refreshToken: String?, userId: String) {
        tokenStore.saveSession(accessToken, refreshToken, userId)
        client.updateAccessToken(accessToken)
        pendingVerificationId = null
    }

    /** 把底层异常翻译成可直接展示给用户的文案 */
    private fun reasonOf(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> "连不上服务器，请检查网络"
        is java.net.SocketTimeoutException -> "请求超时，请重试"
        is java.net.ConnectException -> "无法连接服务器，请检查网络"
        else -> e.message ?: "未知错误"
    }

    private companion object {
        const val TAG = "CloudBaseUser"
    }
}
