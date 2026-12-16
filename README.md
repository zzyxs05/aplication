# 藏宝图 · Campus Treasure Map

校园寻宝 Android 应用：用户可以在校园的真实位置埋下一件"宝藏"（坐标、照片、留言，可选匿名与线索），其他人按距离查找、在地图上查看分布，到现场确认找到后留下留言，并可以携带原坐标在同一地点再埋一个，形成寻宝接龙。

## 功能

- **账号**：邮箱验证码注册、自定义 ID + 密码登录、ID 自动填充、会话持久化与 access_token 自动续期
- **埋宝藏**：定位或拖动地图选点、拍照 / 相册多图、名称与留言、匿名开关、可选线索、50 m 附近确认
- **找宝藏**：按距离排序列表（已找到沉底）、地图打点、详情页、稀有度与首发现标记、两步"我已找到"确认、带原坐标再埋
- **寻宝接龙 / 指引 / 足迹 / 成就墙**：同一地点多次埋藏按顺序串联，上一环找到后解锁下一环与线索；罗盘指引与接近震动提醒；我的足迹时间轴；成就解锁
- **消息中心**：由宝藏状态推导通知（无独立通知表）、未读红点、进页面自动已读
- **首页与设置**：实时地图头图、埋 / 找入口、找到榜与埋藏榜双榜单；退出登录

## 技术栈

| 项 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin 2.2.10 + Jetpack Compose / Material3 |
| 构建 | Gradle 9.5.0、AGP 9.3.3、compileSdk / targetSdk 37、minSdk 34、Java 11；只保留 `arm64-v8a` / `armeabi-v7a` |
| 网络 / JSON | OkHttp 4.12.0 + Gson 2.11.0 |
| 地图 / 定位 | 高德 `3dmap-location-search:11.3.100`（内置定位 SDK） |
| 后端 | 腾讯云开发 CloudBase HTTP API（PostgREST 风格数据接口 + 云存储） |
| 导航 / 注入 | 手写 `AppRouter` + `sealed interface Screen`、手写 `AppContainer`（未引入 Navigation / Hilt / Coil） |

## 工程结构

单 module，靠包隔离分层：

```
app/src/main/java/com/app/treasuremap/
├── contract/   契约层：领域模型与仓库 / 平台能力接口（纯 Kotlin）
├── core/       实现层：remote / di / nav / image / location / amap / util / fake
├── feature/    业务页面与 ViewModel：auth / bury / find / guide / footprint / notify / profile / home / main
└── ui/         主题与通用 Compose 组件，不含业务逻辑
```

`AppContainer` 是唯一装配点：构造全部实现、注入 token 续期回调，并保证高德隐私合规声明早于任何地图组件初始化。`feature/` 只通过 `AppDependencies` 取接口，不直接依赖云端或假实现。

## 本地运行

环境：Android Studio（支持 AGP 9.3.3）、JDK 17 及以上（Gradle 守护进程工具链版本为 25，缺失时会自动下载）、Android 14（API 34）及以上真机或模拟器。

1. 复制 `local.properties.example` 为 `local.properties`，填写以下四项（`sdk.dir` 由 Android Studio 自动生成）：

   | 键 | 说明 |
   | --- | --- |
   | `AMAP_KEY` | 高德 Android Key，构建时经 `manifestPlaceholders` 注入 |
   | `CLOUDBASE_ENV_ID` | CloudBase 环境 ID |
   | `CLOUDBASE_PUBLISHABLE_KEY` | CloudBase 客户端 Publishable Key |
   | `CLOUDBASE_STORAGE_BUCKET` | 云存储桶名（需先在控制台创建并设为"所有人可读"） |

   `local.properties` 已被 `.gitignore` 忽略，不会入库。

2. 在 CloudBase 控制台准备好 `treasures` 数据表与云存储桶，字段映射见 `core/remote/Dto.kt`。
3. 构建调试包：`./gradlew assembleDebug`（Windows 下 `gradlew.bat assembleDebug`）。
4. 运行本地单元测试：`./gradlew testDebugUnitTest`。
5. 安装 `app/build/outputs/apk/debug/app-debug.apk` 到设备或模拟器。

> 演示前请先在 `treasures` 表准备多条测试宝藏：一条宝藏全局只能被找到一次，找到后会从所有人的列表中沉底。

## 项目约定

- 单 module 内按包分层：`contract/` 定义能力，`core/` 提供实现，`feature/` 只依赖 `AppDependencies`，`ui/` 不含业务逻辑。
- 按目录划分文件所有权，每个文件只有一个负责人；跨模块只通过 `contract/` 契约对接。
- debug 与 release 共用仓库内同一份调试签名 `app/keystore/debug.keystore`，保证多人构建的 APK 签名一致、同一高德 Key 都能生效。
- 距离计算与格式化统一放在 `core/util/GeoUtils.kt`，各业务模块直接复用。
- 单元测试位于 `app/src/test/java/com/app/treasuremap/`，覆盖距离计算、ID 校验规则、宝藏状态与稀有度推导、寻宝接龙链。
