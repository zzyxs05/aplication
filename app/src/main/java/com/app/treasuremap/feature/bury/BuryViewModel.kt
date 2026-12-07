package com.app.treasuremap.feature.bury

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.model.BuryInput
import com.app.treasuremap.contract.model.GeoPoint
import com.app.treasuremap.contract.model.Treasure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 留言字数上限 */
const val MESSAGE_MAX_LENGTH = 140

/** 一次埋藏最多几张图 */
const val MAX_PHOTOS = 9

/** 线索字数上限，比留言短：线索是提示，不该写成整段攻略 */
const val CLUE_MAX_LENGTH = 60

/** 宝藏名字长度限制（按字符数算） */
const val NAME_MIN_LENGTH = 2
const val NAME_MAX_LENGTH = 20

/**
 * 该半径内已有点时先弹确认框，把"是不是同一个地点"的判断交给用户。
 *
 * 与 core 的同一地点判定半径是两回事：那个是自动聚类的阈值，这里是提示阈值，
 * 所以在本模块内单独定义，不引用 core 的常量。
 */
private const val NEARBY_HINT_RADIUS_M = 50.0

/** 坐标来源，只用于界面文案 */
enum class PointSource { NONE, LOCATION, MAP, INITIAL }

/** 选点状态：ACTIVE 时页面显示地图，由用户拖动标记决定坐标 */
enum class MapPickerState { HIDDEN, ACTIVE }

/** 保存流程的状态 */
sealed interface SubmitState {
    data object Idle : SubmitState
    data object Submitting : SubmitState
    /** ordinal 是该地点的第几次埋藏，由 repository 算出来 */
    data class Success(val ordinal: Int) : SubmitState
    data class Failed(val reason: String) : SubmitState
}

/** 埋宝藏页的全部界面状态 */
data class BuryUiState(
    val point: GeoPoint? = null,
    val pointSource: PointSource = PointSource.NONE,
    val locating: Boolean = false,
    /** 已选图片引用，最多 MAX_PHOTOS 张 */
    val photoRefs: List<String> = emptyList(),
    val pickingPhoto: Boolean = false,
    val name: String = "",
    val message: String = "",
    /** 可选：留给下一位的线索，空串 = 不藏线索 */
    val clue: String = "",
    val anonymous: Boolean = false,
    /** 打开选点地图时的初始视野中心；为空表示还没有任何可用坐标 */
    val mapCenter: GeoPoint? = null,
    val picker: MapPickerState = MapPickerState.HIDDEN,
    val nearby: List<Treasure> = emptyList(),
    val submit: SubmitState = SubmitState.Idle,
) {
    val canSubmit: Boolean
        get() = point != null && photoRefs.isNotEmpty() &&
            name.trim().length >= NAME_MIN_LENGTH &&
            message.isNotBlank() && submit != SubmitState.Submitting
}

/**
 * 埋宝藏页的状态与业务流转。
 *
 * 所有能力都从 [AppDependencies] 取。
 *
 * @param initialPoint 非空表示从"再埋一个"进入，直接作为初始坐标，不再重新定位
 */
class BuryViewModel(
    private val deps: AppDependencies,
    private val initialPoint: GeoPoint?,
) : ViewModel() {

    private val _state = MutableStateFlow(BuryUiState())
    val state: StateFlow<BuryUiState> = _state.asStateFlow()

    init {
        if (initialPoint != null) {
            applyAcquiredPoint(initialPoint, PointSource.INITIAL)
        }
    }

    /**
     * 取当前定位。
     *
     * "再埋一个"场景必须锁住原坐标，所以已经带坐标进来时直接返回，
     * 否则一次定位漂移就可能超过同一地点判定半径，把第 n 次记成新地点。
     */
    fun refreshLocation() {
        if (initialPoint != null) return

        viewModelScope.launch {
            _state.update { it.copy(locating = true) }
            val point = deps.locationProvider.currentLocation()
            if (point == null) {
                _state.update {
                    it.copy(
                        locating = false,
                        submit = SubmitState.Failed(LOCATION_FAILED_ERROR),
                    )
                }
            } else {
                applyAcquiredPoint(point, PointSource.LOCATION)
            }
        }
    }

    /** 打开地图选点。定位不可用时也走这里，所以视野中心允许为空，由地图自己回落到默认位置 */
    fun openMapPicker() {
        _state.update {
            it.copy(
                picker = MapPickerState.ACTIVE,
                mapCenter = it.point ?: it.mapCenter,
                submit = SubmitState.Idle,
            )
        }
    }

    fun closeMapPicker() {
        _state.update { it.copy(picker = MapPickerState.HIDDEN) }
    }

    /** 用户拖动标记后确认。坐标非法时保持原状并提示，不写入无效值 */
    fun confirmMapPoint(point: GeoPoint) {
        if (!isValidCoordinate(point.lat, point.lng)) {
            _state.update { it.copy(submit = SubmitState.Failed(COORDINATE_ERROR)) }
            return
        }
        applyAcquiredPoint(point, PointSource.MAP)
    }

    fun takePhoto() {
        if (_state.value.pickingPhoto) return
        viewModelScope.launch {
            _state.update { it.copy(pickingPhoto = true) }
            // 没有相机权限时 TakePicture 会抛 SecurityException，不让它冒到界面线程
            val ref = runCatching { deps.imageStore.captureFromCamera() }.getOrNull()
            finishPhotoPick(listOfNotNull(ref))
        }
    }

    fun pickPhoto() {
        if (_state.value.pickingPhoto) return
        viewModelScope.launch {
            _state.update { it.copy(pickingPhoto = true) }
            val refs = runCatching { deps.imageStore.pickFromGalleryMulti(MAX_PHOTOS) }
                .getOrDefault(emptyList())
            finishPhotoPick(refs)
        }
    }

    /** 移除指定下标的图片 */
    fun removePhoto(index: Int) {
        _state.update { state ->
            state.copy(photoRefs = state.photoRefs.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearPhoto() {
        _state.update { it.copy(photoRefs = emptyList()) }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value.take(NAME_MAX_LENGTH)) }
    }

    fun onMessageChange(value: String) {
        _state.update { it.copy(message = value.take(MESSAGE_MAX_LENGTH)) }
    }

    fun onClueChange(value: String) {
        _state.update { it.copy(clue = value.take(CLUE_MAX_LENGTH)) }
    }

    fun onAnonymousChange(value: Boolean) {
        _state.update { it.copy(anonymous = value) }
    }

    /** 点击保存：先校验，再看附近有没有点需要用户确认 */
    fun requestBury() {
        val s = _state.value
        validate(s)?.let { reason ->
            _state.update { it.copy(submit = SubmitState.Failed(reason)) }
            return
        }
        val point = s.point ?: return

        viewModelScope.launch {
            _state.update { it.copy(submit = SubmitState.Submitting) }
            val nearby = runCatching {
                deps.treasureRepository.findNearby(point, NEARBY_HINT_RADIUS_M)
            }.getOrDefault(emptyList())

            if (nearby.isEmpty()) {
                save(point, s)
            } else {
                _state.update { it.copy(nearby = nearby, submit = SubmitState.Idle) }
            }
        }
    }

    /** 确认弹窗里选"就是这个地点" */
    fun confirmSameSpot() {
        val s = _state.value
        val point = s.point ?: return
        _state.update { it.copy(nearby = emptyList()) }
        viewModelScope.launch {
            _state.update { it.copy(submit = SubmitState.Submitting) }
            save(point, s)
        }
    }

    /** 确认弹窗里选"不是，另算一个地点" —— 两个选项都会照常埋，只是留个知情入口 */
    fun dismissNearbyHint() {
        _state.update { it.copy(nearby = emptyList()) }
    }

    fun dismissError() {
        if (_state.value.submit is SubmitState.Failed) {
            _state.update { it.copy(submit = SubmitState.Idle) }
        }
    }

    fun imageUri(index: Int): Uri? =
        _state.value.photoRefs.getOrNull(index)?.let { deps.imageStore.resolveUri(it) }

    private suspend fun save(point: GeoPoint, snapshot: BuryUiState) {
        val refs = snapshot.photoRefs
        if (refs.isEmpty()) {
            _state.update { it.copy(submit = SubmitState.Failed(PHOTO_REQUIRED_ERROR)) }
            return
        }

        // 逐张上传；任何一张失败就整体失败，避免保存时出现"图少了一张"的宝藏
        val uploaded = mutableListOf<String>()
        for (ref in refs) {
            val url = runCatching { deps.imageStore.upload(ref) }.getOrNull()
            if (url == null) {
                _state.update { it.copy(submit = SubmitState.Failed(UPLOAD_FAILED_ERROR)) }
                return
            }
            uploaded += url
        }

        val id = runCatching {
            deps.treasureRepository.bury(
                BuryInput(
                    point = point,
                    name = snapshot.name.trim(),
                    message = snapshot.message.trim(),
                    photoUrls = uploaded,
                    anonymous = snapshot.anonymous,
                    clue = snapshot.clue.trim().takeIf { it.isNotEmpty() },
                )
            )
        }.getOrNull()

        if (id == null) {
            _state.update { it.copy(submit = SubmitState.Failed(SAVE_FAILED_ERROR)) }
            return
        }

        val ordinal = runCatching { deps.treasureRepository.getById(id)?.ordinalInSpot }
            .getOrNull() ?: 1
        _state.update { it.copy(submit = SubmitState.Success(ordinal)) }
    }

    private fun finishPhotoPick(refs: List<String>) {
        if (refs.isEmpty()) {
            _state.update {
                it.copy(pickingPhoto = false, submit = SubmitState.Failed(PICK_CANCELLED_ERROR))
            }
        } else {
            _state.update {
                it.copy(
                    photoRefs = (it.photoRefs + refs).distinct().take(MAX_PHOTOS),
                    pickingPhoto = false,
                    submit = SubmitState.Idle,
                )
            }
        }
    }

    private fun applyAcquiredPoint(point: GeoPoint, source: PointSource) {
        _state.update {
            it.copy(
                point = point,
                pointSource = source,
                locating = false,
                picker = MapPickerState.HIDDEN,
                submit = SubmitState.Idle,
            )
        }
    }

    private fun validate(s: BuryUiState): String? = when {
        s.point == null -> POINT_REQUIRED_ERROR
        s.photoRefs.isEmpty() -> PHOTO_REQUIRED_ERROR
        s.name.trim().length < NAME_MIN_LENGTH -> NAME_REQUIRED_ERROR
        s.message.isBlank() -> MESSAGE_REQUIRED_ERROR
        else -> null
    }

    private fun isValidCoordinate(lat: Double, lng: Double): Boolean =
        !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0

    companion object {
        const val POINT_REQUIRED_ERROR = "需要先确定埋藏地点"
        const val PHOTO_REQUIRED_ERROR = "需要一张照片"
        const val NAME_REQUIRED_ERROR = "给宝藏起个名字吧（2~20 个字）"
        const val MESSAGE_REQUIRED_ERROR = "写一句留言吧"
        const val UPLOAD_FAILED_ERROR = "图片上传失败，请重试"
        const val SAVE_FAILED_ERROR = "保存失败，请检查网络后重试"
        const val PICK_CANCELLED_ERROR = "没有选择图片"
        const val LOCATION_FAILED_ERROR = "定位不可用，点「在地图上选点」手动指定位置"
        const val COORDINATE_ERROR = "这个位置取不到有效坐标，请重新拖动标记"

        /** 页面用 remember 建实例时走这里，不做跨页共享 */
        fun factory(deps: AppDependencies, initialPoint: GeoPoint?): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    BuryViewModel(deps, initialPoint) as T
            }
    }
}
