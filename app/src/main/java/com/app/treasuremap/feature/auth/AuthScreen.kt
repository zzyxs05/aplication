package com.app.treasuremap.feature.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.RegisterResult
import com.app.treasuremap.contract.SendCodeResult
import com.app.treasuremap.contract.UserIdRules
import kotlinx.coroutines.launch

/**
 * 登录 / 注册页。
 */
@Composable
fun AuthScreen(deps: AppDependencies) {

    val nav = deps.navigator
    val userRepo = deps.userRepository
    val scope = rememberCoroutineScope()

    var isRegister by remember { mutableStateOf(false) }
    var userId by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var prefilled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 回填上次用过的 ID
        userRepo.lastUserId()?.let {
            userId = it
            prefilled = true
        }
        // 冷启动时已有持久化 token，直接进首页
        if (userRepo.currentUser() != null) nav.toHome()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 36.dp),
    ) {
        Text(text = "🗺️", fontSize = 52.sp)
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (isRegister) "创建你的寻宝身份" else "欢迎回来",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isRegister) "一次邮箱验证，之后用 ID 就能登录" else "用你的 ID 和密码继续寻宝",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(28.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {

                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = {
                        Text(
                            if (isRegister) {
                                "ID（${UserIdRules.MIN_LEN}~${UserIdRules.MAX_LEN} 位，小写字母开头）"
                            } else {
                                "ID"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (prefilled && !isRegister) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "已自动填入上次使用的 ID",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }

                if (isRegister) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it },
                            label = { Text("邮箱验证码") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            enabled = !busy && email.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    busy = true
                                    error = null
                                    when (val r = userRepo.sendEmailCode(email.trim())) {
                                        SendCodeResult.Sent ->
                                            info = "验证码已发到邮箱，注意看垃圾箱"
                                        is SendCodeResult.Failed -> {
                                            info = null
                                            error = "发送失败：${r.reason}"
                                        }
                                    }
                                    busy = false
                                }
                            },
                        ) { Text("发送") }
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Button(
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = MaterialTheme.shapes.large,
            onClick = {
                error = null
                info = null
                val idError = if (isRegister) UserIdRules.validate(userId) else null
                if (idError != null) {
                    error = idError
                } else {
                    scope.launch {
                        busy = true
                        if (isRegister) {
                            when (val result = userRepo.register(
                                email = email.trim(),
                                code = code.trim(),
                                userId = userId.trim(),
                                password = password,
                            )) {
                                is RegisterResult.Success -> nav.toHome()
                                RegisterResult.IdTaken -> error = "这个 ID 已经被占用了"
                                RegisterResult.InvalidCode -> error = "验证码不正确"
                                is RegisterResult.Failed -> error = result.reason
                            }
                        } else {
                            if (userRepo.signIn(userId.trim(), password)) {
                                nav.toHome()
                            } else {
                                error = "ID 或密码不对"
                            }
                        }
                        busy = false
                    }
                }
            },
        ) {
            Text(
                text = if (isRegister) "注册并登录" else "登录",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }

        TextButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                isRegister = !isRegister
                error = null
                info = null
            },
        ) { Text(if (isRegister) "已经有账号？去登录" else "还没有账号？去注册") }

        info?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
