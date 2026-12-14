import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.app.treasuremap"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.app.treasuremap"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 高德地图原生库只有 arm64-v8a / armeabi-v7a。若同时打进 Compose 的 x86_64
        // 库，模拟器会按 x86_64 加载，导致高德 ARM 库找不到 → 地图黑屏。
        // 只保留 ARM ABI，雷电等 x86_64 模拟器会启用 ARM 转译，地图正常显示。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        // ---- 从 local.properties 读取密钥并注入 ----
        // local.properties 不进 Git，各人只填自己的值
        val props = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        val amapKey = props.getProperty("AMAP_KEY").orEmpty()
        buildConfigField("String", "AMAP_KEY", "\"$amapKey\"")
        buildConfigField(
            "String", "CLOUDBASE_ENV_ID",
            "\"${props.getProperty("CLOUDBASE_ENV_ID").orEmpty()}\"",
        )
        buildConfigField(
            "String", "CLOUDBASE_PUBLISHABLE_KEY",
            "\"${props.getProperty("CLOUDBASE_PUBLISHABLE_KEY").orEmpty()}\"",
        )
        // PG 云存储的桶名：需先在 CloudBase 控制台创建，权限设为"所有人可读"
        buildConfigField(
            "String", "CLOUDBASE_STORAGE_BUCKET",
            "\"${props.getProperty("CLOUDBASE_STORAGE_BUCKET").orEmpty()}\"",
        )
        manifestPlaceholders["AMAP_KEY"] = amapKey
    }

    signingConfigs {
        // 全组共用的调试签名，让三人编译出来的 APK 签名一致，同一个高德 Key 才能都生效
        create("sharedDebug") {
            storeFile = file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sharedDebug")
        }
        release {
            // release 复用同一份签名，使高德的"发布版"与"调试版"安全码是同一个值
            signingConfig = signingConfigs.getByName("sharedDebug")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        // 用于注入 AMAP_KEY / CLOUDBASE_*
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // ---- 网络与 JSON：CloudBase HTTP API ----
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // ---- 高德：3D 地图 + 定位 + 搜索一体化 ----
    // 11.3.100 在 x86_64 模拟器（雷电等）也能正常渲染地图；旧的 10.0.600
    // 会因缺少 x86 原生库而在模拟器上黑屏。该包已内置定位 SDK，
    // 无需再单独引 com.amap.api:location，否则会 Duplicate class。
    implementation("com.amap.api:3dmap-location-search:11.3.100_loc11.3.101_sea9.8.1")
}