package com.app.treasuremap.core.util

import android.content.Context

/**
 * 登录态持久化（SharedPreferences）。
 *
 * 会话数据（access_token / refresh_token / user_id）退出登录时清掉；
 * remembered_user_id 保留，供登录页自动填充。
 */
class TokenStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSession(accessToken: String, refreshToken: String?, userId: String) {
        prefs.edit()
            .putString(KEY_ACCESS, accessToken)
            .putString(KEY_REFRESH, refreshToken)
            .putString(KEY_USER, userId)
            // 登录成功顺手记住 ID：退出登录时不清
            .putString(KEY_REMEMBERED_USER, userId)
            .apply()
    }

    fun accessToken(): String? = prefs.getString(KEY_ACCESS, null)

    fun refreshToken(): String? = prefs.getString(KEY_REFRESH, null)

    /** 当前登录的 ID；未登录为 null */
    fun userId(): String? = prefs.getString(KEY_USER, null)

    /** 最近一次登录过的 ID；退出登录后依然有值 */
    fun rememberedUserId(): String? = prefs.getString(KEY_REMEMBERED_USER, null)

    /** 退出登录：只清会话，保留 [rememberedUserId] */
    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_USER)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "treasuremap_auth"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER = "user_id"
        const val KEY_REMEMBERED_USER = "remembered_user_id"
    }
}
