package com.app.treasuremap.core.di

import androidx.activity.ComponentActivity
import com.app.treasuremap.BuildConfig
import com.app.treasuremap.contract.AppDependencies
import com.app.treasuremap.contract.AppNavigator
import com.app.treasuremap.contract.ImageStore
import com.app.treasuremap.contract.LocationProvider
import com.app.treasuremap.contract.NotifyRepository
import com.app.treasuremap.contract.TreasureRepository
import com.app.treasuremap.contract.UserRepository
import com.app.treasuremap.core.amap.AmapInitializer
import com.app.treasuremap.core.image.RealImageStore
import com.app.treasuremap.core.location.AmapLocationProvider
import com.app.treasuremap.core.nav.AppNavigatorImpl
import com.app.treasuremap.core.nav.AppRouter
import com.app.treasuremap.core.remote.AuthApi
import com.app.treasuremap.core.remote.CloudBaseClient
import com.app.treasuremap.core.remote.CloudBaseNotifyRepository
import com.app.treasuremap.core.remote.CloudBaseTreasureRepository
import com.app.treasuremap.core.remote.CloudBaseUserRepository
import com.app.treasuremap.core.remote.StorageApi
import com.app.treasuremap.core.remote.TreasureApi
import com.app.treasuremap.core.util.TokenStore
import com.google.gson.Gson

/** 手写依赖装配：集中构造各能力的实现，对外只暴露接口 */
class AppContainer(private val activity: ComponentActivity) : AppDependencies {

    val router = AppRouter()

    override val navigator: AppNavigator = AppNavigatorImpl(router)

    private val tokenStore = TokenStore(activity.applicationContext)

    /** 未登录时 token 是 Publishable Key（匿名身份），登录后会被替换成用户 token */
    private val cloudBase = CloudBaseClient(
        envId = BuildConfig.CLOUDBASE_ENV_ID,
        initialToken = BuildConfig.CLOUDBASE_PUBLISHABLE_KEY,
    )

    private val authApi = AuthApi(cloudBase)
    private val treasureApi = TreasureApi(cloudBase, Gson())
    private val storageApi = StorageApi(cloudBase)

    override val userRepository: UserRepository = CloudBaseUserRepository(
        authApi = authApi,
        client = cloudBase,
        tokenStore = tokenStore,
        publishableKey = BuildConfig.CLOUDBASE_PUBLISHABLE_KEY,
    )

    override val treasureRepository: TreasureRepository = CloudBaseTreasureRepository(
        api = treasureApi,
        currentUserId = { tokenStore.userId() },
    )

    override val notifyRepository: NotifyRepository = CloudBaseNotifyRepository(treasureApi)

    override val locationProvider: LocationProvider =
        AmapLocationProvider(activity.applicationContext)

    override val imageStore: ImageStore = RealImageStore(activity, storageApi)

    init {
        // 必须早于任何 MapView / AMapLocationClient 创建
        AmapInitializer.init(activity)
    }
}
