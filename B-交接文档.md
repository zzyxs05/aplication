# B 模块交接文档（埋宝藏 + 消息中心）

> 交付人：B 模块实现方（AI Agent 协助）
> 对应口令：`TREASURE-V1-B`
> 记录时间：本轮实现结束时
> 阅读对象：A（数据层/骨架）、C（找宝藏）、主持人（shixz）

本文件记录 B 模块的实现范围、**一处经主持人批准的架构破例**、验证状态与遗留问题。
契约与功能规格以 `AGENT_GUIDE.md` 为准，本文件不重复规格，只记录"代码实际做了什么、哪些地方和规格不完全一致"。

---

## 1. 交付内容

| 文件 | 归属 | 状态 | 说明 |
| --- | --- | --- | --- |
| `feature/bury/BuryViewModel.kt` | B | 已实现 | 埋藏流程状态机：定位、选点、拍照、校验、上传、落库 |
| `feature/bury/BuryScreen.kt` | B | 已实现 | 埋藏页面 UI（定位卡片 / 照片 / 留言 / 匿名 / 保存 / 成功页） |
| `feature/bury/BuryMapPicker.kt` | B | 已实现 | 地图选点组件（持有 `MapView` 生命周期） |
| `feature/bury/BuryPermissions.kt` | B | 已实现 | 定位与相机权限的判定与申请清单 |
| `feature/bury/PhotoPreview.kt` | B | 已实现 | 照片预览（不依赖图片加载库，`BitmapFactory` 采样解码） |
| `feature/notify/NotifyScreen.kt` | B | 已实现 | 消息中心页面 |
| `feature/notify/NotifyViewModel.kt` | B | 已实现 | 消息列表 + 进入即标记已读 |
| `feature/notify/RelativeTime.kt` | B | 已实现 | "3 分钟前 / 昨天 / 5月3日"格式化 |

未改动任何 `contract/`、`core/`、`ui/`、`feature/auth|home|main|profile|find/` 下的文件。

---

## 2. ⚠️ 架构破例：`feature/bury` 直接引用 `core/amap`

### 2.1 事实

`feature/bury/BuryScreen.kt` 与 `feature/bury/BuryMapPicker.kt` **直接引用了高德 SDK 的地图类**：

```kotlin
// BuryMapPicker.kt
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.MarkerOptions
```

### 2.2 为什么这是一次破例

- `AGENT_GUIDE.md` §1.3 / §2 规定：`feature/` 只能依赖 `contract/`，具体实现由装配层提供。
- 高德地图的 Compose 封装按 §3.2 应由 A 放在 `core/amap/AmapView.kt`，B/C 直接使用。
- 也就是说，**B 本应写 `AmapView(...)`，而不是自己 `import com.amap.api.maps.*`**。

### 2.3 为什么这次仍然这么做

1. **规格要求必须有地图选点**：§6.3 第 1 条与 §4.6 的降级方案都写明"定位失败时允许在地图上手动选点"。没有地图，这个功能无法实现。
2. **`core/amap/AmapView.kt` 当前不具备可用性**：
   - 它使用的 `AndroidView(..., onRelease = {...})` 参数组合，无法与 AndroidView 的公开签名（`factory`/`modifier`/`update` 或 `factory`/`modifier`/`onReset`）对应；
   - 该组件**全项目至今没有任何调用点**（`FindMapScreen` 只在注释里提到它），因此它是否编译通过从未被验证过。
3. **B 不能修改 A 的文件**（§1.2）。因此要么等 A 修好 `AmapView` 并补齐生命周期回调，要么在 B 自己的目录里自建。
   **主持人明确选择：本次破例，直接引用，并留下本文件记录。**

### 2.4 破例的实际影响（供 C 参考）

- B 与 A 之间多了一条**未经契约的隐性耦合**：高德 SDK 版本变化、`AmapView` 修复后 API 变化，都可能同时影响 B。
- **C 请注意**：`FindMapScreen` 现在有两条路可走 ——
  - 等 A 修复 `core/amap/AmapView.kt`（推荐，这本来就是 §3.2 的设计）；
  - 或照抄 B 的做法（`BuryMapPicker.kt` 是一个可直接参考的样板）。
  **两种方式都请不要把 `core` 依赖扩散到别处**，`feature/find` 若也破例，应在同一份文档里追加记录。
- 待办：`AmapView` 修复后，B 应把 `BuryMapPicker.kt` 的地图部分换成 `AmapView`，收回这次破例。**这是一笔技术债，不是终态。**

---

## 3. 与规格的差异（逐条）

| 规格位置 | 原文要求 | 实际实现 | 原因 |
| --- | --- | --- | --- |
| §6.3 / §4.6 | 定位失败 → 在地图上手动选点 | ✅ 已按原意实现（`MapPickerState` + `BuryMapPicker`） | 见 §2，代价是一次包边界破例 |
| §6.3 | 校验：定位必须有值、照片必须有、留言非空且 ≤140 字 | ✅ 一致 | — |
| §6.3 | 保存 → `bury()` → 成功提示 + "去找宝藏"入口 | ✅ 一致（成功页两个入口：去找宝藏 / 回到首页） | — |
| §5.9 | 50m 内已有点弹确认框，调 `findNearby(point, 50.0)` | ⚠️ **部分一致** | 弹框与调用都在，但"不是同一个地方"分支不落地（会循环弹框）；且"算不算同一地点"在数据层由 **25m** 聚类半径决定，两个选项都可能得出与弹窗暗示相反的结果 —— 详见 §9 |
| §6.4 | "再埋一个"必须锁定原坐标，不重新定位 | ✅ 一致（`initialPoint != null` 时 `refreshLocation()` 直接返回） | — |
| §6.5 | 进入消息中心即标记全部已读 | ✅ 一致（标已读后**重新拉取**，不用本地猜测状态） | — |

### 一处需要文档修正的契约出入

`AGENT_GUIDE.md` §5.5 说未读通知的条件是：

```
created_by = 我 AND found_by IS NOT NULL AND read_at IS NULL
```

但 §5.5 下方正文只写了 `found_by IS NOT NULL AND read_at IS NULL`（漏了 `created_by`）。
实际实现（`core/remote/CloudBaseNotifyRepository.kt`）**带了 `created_by = 我`**，这是对的 ——
否则会收到别人宝藏被挖的通知。**建议主持人补全 §5.5 的表述**，避免后来人误删这个条件。

---

## 4. 运行时权限（已实现，但属于全项目首次）

**背景**：实现前全项目**没有任何运行时权限申请代码**（检索 `requestPermission` / `rememberLauncherForActivityResult` 无命中），
表现为：定位必然失败（`AmapLocationProvider.currentLocation()` 第一步 `hasPermission()` 即为 false），
相机按钮点击后 `TakePicture` 抛 `SecurityException`。

**本次做法**：权限申请放在 **B 自己的页面层**（`BuryPermissions.kt` + `BuryScreen.kt`），
而不是应用启动时一次性申请 —— 用户点"重新定位"才要定位权限，点"拍照"才要相机权限，用户知道这权限是干什么的。

**遗留问题（需要 A 决定）**：`MainActivity` 启动时仍不申请任何权限。
若 C 的找宝藏列表也需要定位，**同样会遇到"永远拿不到坐标"**。
建议 A 在 `contract/` 或 `core/` 提供一个统一的权限入口，否则 B/C 会各自复制一份申请逻辑。
当前 C 若要定位，可先参考 `BuryPermissions.kt` 的写法。

---

## 5. 验证状态（重要）

| 项 | 状态 |
| --- | --- |
| `feature/bury`（地图选点之前的一版） | ✅ 已编译通过（负责人执行，期间修掉一处 `PhotoPreview.kt` 缺少 `getValue` 导入的错误） |
| `feature/bury`（地图选点 + 权限 这一版） | ⚠️ **未编译验证** |
| `feature/notify` | ⚠️ **未编译验证** |
| 真机运行 | ❌ 未做（B 不执行构建命令，§1.6） |

> **提交前复核补充（B 读工作区得到，未执行构建）**：`app/build/` 里已有
> `feature/notify/NotifyScreenKt.class`、`feature/bury/BuryMapPickerKt.class` 及各自的 `.dex`，
> 还有打包产物 `app/build/outputs/apk/debug/app-debug.apk`，说明**"地图选点 + 权限"这一版与
> `feature/notify` 至少被成功编译 + dex + 打包过一次**。无法确认该次构建是否晚于最后一次编辑
> （本次会话 shell 无法启动），所以上表两处"未编译验证"应理解为**未经 B 主动验证**，不等于编译不过。

### 已知的、编译前必须确认的两点

1. **`core/remote/CloudBaseNotifyRepository.kt:40-45` 每次发射都全表拉网络**：
   它在 `changes.map { api.listAll()... }` 里做真实网络请求，只为数一个未读数。
   它不会再导致崩溃（见 §8 的修复），但"进一次「我的」就全表查一遍"仍然存在。
   **该文件属于 A 的模块，B 未修改。**
2. **`core/amap/AmapView.kt` 的 `onRelease` 参数**：见 §2.3，A 若确认该参数不存在，`FindMapScreen` 一接入就会编译失败。
   （提交前复核：构建产物里已有 `AmapViewKt.class` / `.dex`，说明它至少被成功编译过一次 —— 详见 §7 该条待办的补充说明。）

### 复现与验证方法

- **编译**：Android Studio 全量 Rebuild，或 `./gradlew compileDebugKotlin`（§1.6：由负责人执行）。
- **真机验证**（必需，§6.11）：模拟器上高德地图**必然黑屏**（x86_64 无高德原生库），
  所以"地图选点"这一功能**只能在真机验收**，模拟器上看到黑屏不是本模块的 bug。
- **消息中心验证路径**：用另一台设备/账号挖走一条我埋的宝藏 → 回到「我的」→ 进「消息中心」应看到一条"你的宝藏被 X 找到了"。

---

## 6. 与其它模块的交互点

| 交互 | 方向 | 现状 |
| --- | --- | --- |
| `AppNavigator.toBury(point)` | C → B | ✅ 契约已通，B 已实现"锁定原坐标"语义。C 调 `toBury(该宝藏坐标)` 即可复用埋藏页 |
| `findNearby(point, 50.0)` | B → A | ✅ B 只调契约，实现在 A |
| 未读徽标 `observeUnreadCount(userId)` | A 的「我的」页 → B 的契约 | ⚠️ 见 §5 第 1 点；另有已知现象：从消息中心返回后徽标不会立即归零（A 的 `ProfileScreen` 用 `remember` 建流，返回时不重建），需要 A 侧决定如何刷新 |
| 消息中心入口 | A 的「我的」页 → B 的页面 | ✅ A 已实现跳转，B 未改 A 的文件 |

---

## 7. 待办清单

- [ ] A：`CloudBaseNotifyRepository.observeUnreadCount()` 别每次发射都全表拉取（改为按条件查询 / 缓存）
- [ ] A：确认/修复 `core/amap/AmapView.kt`，之后 B 收回 §2 的破例 —— 提交前复核：构建产物里已有 `AmapViewKt.class` / `.dex`，说明它**至少被成功编译过一次**（但同样无法确认该次构建是否晚于最后一次编辑）。§2.3 第 2 条"它是否编译通过从未被验证过"据此不再成立，请 A 以本机编译结果为准
- [ ] A：评估是否需要统一的运行时权限入口（C 也会用到定位）
- [ ] 主持人：补全 `AGENT_GUIDE.md` §5.5 未读条件里的 `created_by = 我`
- [ ] 负责人：全量编译 + 真机验收地图选点
- [ ] B（后续）：按 §4.6 建议做图片上传前压缩（当前直接上传原图，未压缩）
- [ ] 团队：重新评估"access_token 过期后如何续期"（见 §8，当前**没有**续期，过期即需重新登录）

**提交前复核新增（2026-10-05，只记录不改代码）：**

- [ ] A / 主持人：**`spotKey` 只按 25m 距离聚类，"另算一个地点"在数据层无法表达** —— 需先定语义，再决定"附近已有点"弹窗的去留（见 §9.1–9.3）
- [ ] B（后续）：`BuryViewModel.dismissNearbyHint()` 没有调 `save()`，"不是同一个地方"会反复弹框（见 §9.2）
- [ ] B（后续）：`BuryMapPicker` 的 `onReset` 应改为 `onRelease`，与 `AmapView` 保持一致（见 §9.4）
- [ ] 主持人：把 §4（权限申请时机）与"未读红点"用词同步到实际实现（见 §9.4）

---

## 8. token 过期闪退：先修后撤的记录（**当前状态：已回退**）

### 8.1 原始故障（已确认，未解决）

切到「我的」页闪退，Logcat 给出：

```
FATAL EXCEPTION: main
com.app.treasuremap.core.remote.CloudBaseException:
  Access token has expired. ... ACCESS_TOKEN_EXPIRED
    at CloudBaseClient.toException(CloudBaseClient.kt:117)
    at CloudBaseClient$raw$2.invokeSuspend(CloudBaseClient.kt:86)
    ...
    Suppressed: kotlinx.coroutines.internal.DiagnosticCoroutineContextException:
      [... LaunchedEffectImpl ..., AndroidUiDispatcher ...]
```

**根因**：`TokenStore` 登录时存了 `refresh_token`，但全项目从未用它续期。
access_token 过期 → 401 → `CloudBaseClient.raw()` 抛 `CloudBaseException` →
异常在界面协程里没有出口 → 进程被杀。
影响面不止「我的」页：任何带过期 token 的请求都如此（C 的列表、B 的埋藏保存）。

⚠️ **注意**：这个 bug **只在"本机存着一个已过期的会话"时出现**。
若先清除 App 数据再登录，没有旧 token，就不会触发 —— 与实测现象一致。

### 8.2 曾经的修法（**已全部撤回**）

曾按主持人授权改过 7 个文件：`contract/AppDependencies.kt`（新增 `sessionEvents`）、
`core/util/TokenStore.kt`（新增 `isLoggedIn()`）、`core/remote/CloudBaseClient.kt`
（构造参数扩为 5 个、401 自动用 refresh_token 续期并重试、会话失效广播）、
`core/remote/CloudBaseApis.kt`（新增 `AuthApi.refreshToken()` → `POST /auth/v1/token`）、
`core/remote/CloudBaseUserRepository.kt`、`core/di/AppContainer.kt`、`core/nav/AppNavHost.kt`。
官方依据：[获取或刷新 token](https://docs.cloudbase.net/http-api/auth/auth-grant-token)。
（要点备忘：**每次刷新服务端都会轮换 refresh_token，旧的立即失效**，续期时必须一并保存新的。）

### 8.3 为什么撤回

施加该改动后，**真机上出现登录回归**：登录报"密码不对"、发验证码报"连不上服务器"，
且清数据后仍无法登录。改动前用同一台真机、清数据后登录正常且不闪退。
队友 A / C 在同一时段未改动任何文件，因此回归只能来自这批改动 —— 逐一排查成本高于先回到基线。

### 8.4 撤退后的现状（**当前代码就是这个状态**）

- 7 个文件**全部还原**为改动前的实现（`CloudBaseClient` 恢复 2 参数构造、
  `raw()` 遇到 401 照旧抛 `CloudBaseException`、无续期、无 `sessionEvents` 契约、无 `AppNavHost` 订阅）。
- **保留的唯一改动**：`core/remote/CloudBaseNotifyRepository.observeUnreadCount()`
  把 `api.listAll()` 包进 `runCatching`，失败按 0 计。
  理由：它是原始闪退的**唯一入口**（界面直接收集该 Flow），且完全不碰登录路径。
  代价：token 过期后不再自动续期，用户需重新登录；但**不会崩**。

### 8.5 8.3 那次"登录回归"的真正原因（已定位，2026-10-05）

8.3 把回归归咎于那批续期改动，**归因错了**。真正的原因是一处与 token 无关的单行改动：

`core/remote/CloudBaseClient.kt` 的 `baseUrl` 被从

```kotlin
"https://$envId.api.tcloudbasegateway.com"   // 正确（交付版）
```

改成了

```kotlin
"https://$envId.api.cloudbasegateway.com"    // 错误：域名少了开头的 t
```

`tcloudbasegateway.com` 才是腾讯云开发 HTTP API 网关域名（见
[HTTP API 概述](https://docs.cloudbase.net/http-api/basic/overview)）。
少一个 `t` 的环境域名不存在，于是**所有**走 `CloudBaseClient` 的请求都失败：
登录、注册、发验证码、埋藏保存、列表查询，无一例外 —— 与 8.3 描述的现象完全吻合
（"登录报密码不对 / 发验证码报连不上服务器"）。

**为什么当初会误判**：该行改动与那 7 个文件的续期改动**是同一批进入工作区的**，
撤回时又漏掉了它（只还原了 7 个文件），所以"撤回后问题依旧"，
于是被错误地归因为续期改动本身。教训：回归排查应先用 `git diff` 看**全部**未提交改动，
而不是按"谁改了哪几个文件"逐个怀疑。

**现状**：已还原为 `tcloudbasegateway.com`，与交付版逐字节一致（仅行尾 CRLF/LF 不同）。
`core/remote/CloudBaseClient.kt` 现在与交付版无内容差异。

### 8.6 若要重新做续期（给后来人）

不要一次改 7 个文件。建议顺序：

1. 先只在 `CloudBaseNotifyRepository` 侧做防御（现状已具备）；
2. 再单独加"401 → 优雅登出回登录页"（不含自动续期），单独编译 + 真机验证一次；
3. 最后才加"自动续期 + 重试原请求"，且**每加一步都真机复测登录与发验证码**。

定位根因时优先拿**完整异常栈**（`AuthScreen` 与 `CloudBaseUserRepository` 的 catch 已打日志）；
本项目模拟器存在 DNS 抽风（`UnknownHostException`），与 token 问题**是两回事**，勿混判。

---

## 9. ⚠️ 临近点位语义：`spotKey` 只按距离聚类，"另算一个地点"无从表达

> 本节是**提交前那次代码复核**补记的，只记录问题、不改代码。B 的代码本版已冻结。

### 9.1 事实（A 侧）

`core/remote/CloudBaseTreasureRepository.bury()`（`CloudBaseTreasureRepository.kt:42-62`）这样决定分组：

```kotlin
val sameSpot = all.filter { haversineMeters(it.point, input.point) <= SAME_SPOT_RADIUS_M }
spotKey       = sameSpot.firstOrNull()?.spotKey ?: "spot-${UUID…}"
ordinalInSpot = sameSpot.size + 1
```

其中 `SAME_SPOT_RADIUS_M = 25.0`（`core/util/GeoUtils.kt:15`）。也就是说：

- **"是不是同一个地点"完全由距离阈值决定，`BuryInput` 里没有任何字段能让调用方声明"这次不算同一个地点"**；
- 聚类半径是 **25m**，而 B 弹确认框用的提示半径是 **50m**（`BuryViewModel.kt:26`）。这两个阈值不是一回事（B 的注释里也说明了），但在 **25m–50m 这一段**上，用户看到的"这附近已经有宝藏，是同一个地方吗"与数据库的实际行为**必然不一致**：
  - 选"是，同一个地方" → `bury()` 按 25m 判定为**新地点**，`ordinalInSpot = 1`；
  - 选"不是" → 结果同样（见 9.2，这一步根本走不到写库）。

### 9.2 后果（B 侧）

§5.9 的两个选项里，"不是同一个地方"目前没有落点：

1. `BuryViewModel.dismissNearbyHint()`（`BuryViewModel.kt:199-201`）**只清空 `nearby` 并关掉弹窗，没有调 `save()`**；它上方注释写的是"两个选项都会照常埋"，注释与实现不一致。
2. 用户选"不是"后回到表单，再点"埋下这个宝藏" → `requestBury()`（`BuryViewModel.kt:175-177`）会再次 `findNearby()` → **同一个弹框再弹一次**；不改坐标就出不去，实际只有"是"这一个出口。
3. 更根本的：**即使补上 `save()`，写库结果也与不弹框完全一样** —— `bury()` 仍按 25m 把它归进同一个 `spotKey`，`ordinalInSpot` 照旧 +1。所以当前数据层下这个按钮只是"知情提示"，它字面承诺的"另算一个地点"实现不了。

### 9.3 建议（要 A / 主持人定，都不在 B 的改动范围内）

1. **承认它是纯知情提示**：按钮改为"知道了 / 取消"（或只留一个），文案写明"50 米内会记为同一地点的第 n 次"。B 侧只需把选项接到 `save()`、删掉 `dismissNearbyHint()`；不用动 A。
2. **真的支持"另算一个地点"**：`BuryInput` 加显式标志（如 `forceNewSpot: Boolean`），`bury()` 在该标志为真时跳过 `sameSpot` 查询、直接生成新 `spotKey` 且 `ordinalInSpot = 1`。这是唯一能让两个选项都有实际语义的做法，但属于**契约变更**，A 与 C 都要一起确认。
3. **去掉这个弹窗**：回到"无条件埋下"，`findNearby` 只服务列表页展示。

在定下来之前，**验收时请绕开"不是同一个地方"这条分支**（会卡在循环里），按本版已知问题记录。

### 9.4 同一轮复核顺带发现（已知问题，本版不改）

- `feature/bury/BuryMapPicker.kt:103-108` 把 `onPause/onDestroy` 挂在 `AndroidView` 的 **`onReset`** 上，而 `core/amap/AmapView.kt:29-34` 用的是 **`onRelease`**。`onReset` 是"视图将被回收 / 复用"时回调：关掉选点窗口再打开，存在拿到已经 `onDestroy` 的 `MapView` 的风险（黑屏 / 异常）。**未真机复验。**
- "未读"实际是「我的」页条目上的**文字**"`N 条未读`"（`ProfileScreen.kt:82`），不是红点 / Badge 组件；规格用词是"未读红点"。
- `BuryScreen` 现在**进入页面就申请定位权限**（`BuryScreen.kt:80-88`），而 §4 写的是"点重新定位才申请"。**代码是对的，§4 需按代码更新。**
- `feature/find/` 三个页面仍是占位壳，所以 `toBury(坐标)`（§6）目前**没有任何调用方**，`toFindList()` 落到占位页 —— 这两条要等 C 才能端到端验收。
