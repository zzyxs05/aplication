package com.app.treasuremap.contract

import com.app.treasuremap.contract.model.GeoPoint

/** 全部页面路由。新增页面在此加一个 case */
sealed interface Screen {

    /** 登录 / 注册 */
    data object Auth : Screen

    /** 首页：埋宝藏、找宝藏两个入口 + 消息入口 */
    data object Home : Screen

    /** 埋宝藏。point 非空 = "再埋一个"场景，带初始坐标进入 */
    data class Bury(val point: GeoPoint? = null) : Screen

    /** 找宝藏列表 */
    data object FindList : Screen

    /** 宝藏详情 */
    data class TreasureDetail(val treasureId: String) : Screen

    /** 地图找宝。focusId 非空时聚焦到该宝藏 */
    data class FindMap(val focusId: String? = null) : Screen

    /** 消息中心 */
    data object Notify : Screen

    /** 寻宝指引：罗盘箭头 + 接近提醒 */
    data class Proximity(val treasureId: String) : Screen

    /** 我的足迹：我埋过的、我找到的 */
    data object Footprint : Screen

    /** 设置：退出登录等账号操作 */
    data object Settings : Screen
}
