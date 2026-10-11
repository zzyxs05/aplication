package com.app.treasuremap.feature.notify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.FindNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 消息中心页的界面状态 */
data class NotifyUiState(
    val loading: Boolean = true,
    /** 按找到时间倒序，排序由 repository 保证 */
    val items: List<FindNotification> = emptyList(),
    val error: String? = null,
) {
    val isEmpty: Boolean
        get() = !loading && error == null && items.isEmpty()
}

/**
 * 消息中心：我埋的宝藏被谁挖走了。
 *
 * 进入页面即取列表并把未读标为已读：这个页面的全部内容就是这些通知，
 * 看过即已读，不额外加一步"全部已读"按钮。
 */
class NotifyViewModel(private val deps: AppDependencies) : ViewModel() {

    private val _state = MutableStateFlow(NotifyUiState())
    val state: StateFlow<NotifyUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }

            val userId = deps.userRepository.currentUser()
            if (userId == null) {
                _state.update {
                    it.copy(loading = false, items = emptyList(), error = "还没有登录")
                }
                return@launch
            }

            val items = runCatching { deps.notifyRepository.listForOwner(userId) }.getOrNull()
            if (items == null) {
                _state.update {
                    it.copy(loading = false, error = "消息加载失败，请检查网络")
                }
                return@launch
            }

            _state.update { it.copy(loading = false, items = items) }

            // 标已读后重新取一次：让"未读"标记立刻消失，而不是靠本地猜
            if (items.any { !it.read }) {
                runCatching { deps.notifyRepository.markAllRead(userId) }
                val refreshed = runCatching { deps.notifyRepository.listForOwner(userId) }
                    .getOrNull()
                if (refreshed != null) {
                    _state.update { it.copy(items = refreshed) }
                }
            }
        }
    }
}
