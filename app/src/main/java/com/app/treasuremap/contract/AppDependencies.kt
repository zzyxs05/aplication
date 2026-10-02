package com.app.treasuremap.contract

/** 全局依赖包的只读视图，页面按需取用，不必各自接收一长串参数 */
interface AppDependencies {

    val navigator: AppNavigator

    val userRepository: UserRepository

    val treasureRepository: TreasureRepository

    val notifyRepository: NotifyRepository

    val locationProvider: LocationProvider

    val imageStore: ImageStore
}
