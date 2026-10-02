package com.app.treasuremap.contract

/**
 * 自定义 ID 的校验规则（与服务端一致）：
 * 以小写字母开头，后接 5~24 位字母 / 数字 / - / _，总长 6~25。
 */
object UserIdRules {
    const val MIN_LEN = 6
    const val MAX_LEN = 25

    private val PATTERN = Regex("^[a-z][0-9a-zA-Z\\-_]{5,24}$")

    /** 返回错误提示文案；null 表示校验通过 */
    fun validate(raw: String): String? {
        val id = raw.trim()
        return when {
            id.isEmpty() -> "ID 不能为空"
            id.length < MIN_LEN -> "ID 至少 $MIN_LEN 个字符"
            id.length > MAX_LEN -> "ID 最多 $MAX_LEN 个字符"
            !PATTERN.matches(id) ->
                "ID 必须以小写字母开头，只能包含字母、数字、- 和 _（不支持中文和符号）"
            else -> null
        }
    }
}

sealed interface SendCodeResult {
    /** 已发送 */
    data object Sent : SendCodeResult

    /** 发送失败。reason 已经是可直接展示给用户的文案，UI 不用再加工 */
    data class Failed(val reason: String) : SendCodeResult
}

sealed interface RegisterResult {
    data class Success(val userId: String) : RegisterResult

    /** ID 已被占用 */
    data object IdTaken : RegisterResult

    /** 邮箱验证码错误或已过期 */
    data object InvalidCode : RegisterResult

    data class Failed(val reason: String) : RegisterResult
}

/**
 * 用户体系：邮箱验证码注册（同一次提交里绑定自定义 ID + 密码），之后用 ID + 密码登录。
 */
interface UserRepository {

    /** 发送邮箱验证码（CloudBase 零配置代发） */
    suspend fun sendEmailCode(email: String): SendCodeResult

    /** 一次性完成：验证码校验 + 绑定自定义 ID + 设置密码 */
    suspend fun register(
        email: String,
        code: String,
        userId: String,
        password: String,
    ): RegisterResult

    /** 日常登录 */
    suspend fun signIn(userId: String, password: String): Boolean

    /** 自动登录（持久化 token）；返回当前自定义 ID，null = 未登录 */
    suspend fun currentUser(): String?

    /**
     * 最近一次登录 / 注册用过的 ID。与 [currentUser] 的区别：退出登录后仍然保留，
     * 供登录页自动填充。返回 null = 本机从未用过。
     */
    suspend fun lastUserId(): String?

    suspend fun logout()
}
