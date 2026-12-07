package com.app.treasuremap.contract

import com.app.treasuremap.contract.model.GeoPoint

/** 页面跳转的统一入口。feature 层只依赖它，不直接操作导航栈 */
interface AppNavigator {

    /** 退出登录后回登录页（会清空导航栈，不能再后退回去） */
    fun toAuth()

    fun toHome()

    /**
     * 进入埋藏页。
     * @param point 非空 = "再埋一个"场景，页面以该坐标作为初始值（用户仍可手动改）。
     *              传 null = 普通埋藏，取当前定位。
     */
    fun toBury(point: GeoPoint? = null)

    fun toFindList()

    fun toTreasureDetail(id: String)

    /** @param focusId 非空时地图聚焦到该宝藏 */
    fun toFindMap(focusId: String? = null)

    fun toNotifyList()

    /** 寻宝指引：对着某个宝藏给出方向与距离 */
    fun toProximity(treasureId: String)

    fun toFootprint()

    fun toSettings()

    fun back()
}
