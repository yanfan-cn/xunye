# PLAN-299：无痕本地存储、分段全部关闭、无痕缩略图与指纹进入

## 1. 现状证据

| 事实 | 位置/证据 |
| --- | --- |
| 无痕把网页本地存储整个关掉 | `AwContentsHostView.attach()`：`settings.domStorageEnabled = !incognito` |
| 澎湃在无痕报站点错误、常规正常 | 2026-12-03 真机复现截图；`m.thepaper.cn` 为 Next.js 站点 |
| ✕ 关闭全部分段 | `BrowserTabsScreen` 底部 ✕ → `BrowserTabManager.closeAll()` |
| `closeAllOfMode` 已存在但无调用方 | `BrowserTabManager.kt:412`，清空后 `resetToSingleHomeTab()` 生成常规主页标签 |
| 缩略图只在 onPageFinished 后 650ms 抓 | `BrowserSessionScreen.kt:2377`；快速切走时无图 |
| 指纹状态在弹窗首帧是默认值 | `IncognitoTabsVerifyDialog.kt:47/98`、`PrivateAppStartGate.kt:132/167` |
| 设备已开指纹但无系统验证调用 | 真机点「无痕(0)」直接弹密码；logcat 无 BiometricService/AuthController 记录 |
| AwContents 支持文档起始脚本 | `javap org.chromium.android_webview.AwContents`：`addDocumentStartJavaScript(String, String[])` |
| 空白页无控制台日志 | `BrowserAwContentsClient.onConsoleMessage` 只处理自有前缀，其余直接返回 false |

## 2. 唯一方案

### 2.1 无痕内存版本地存储

- 新增 `BrowserIncognitoStorageJs`：文档起始脚本把 `window.localStorage` 重定义为内存 Storage 实现，底层用 `sessionStorage` 加 `__xunye_inc__:` 前缀保存（同一标签页内跨页面导航仍可用，标签关闭/进程结束即丢）。
- `AwContentsHostView.attach()`：
  - `settings.domStorageEnabled = true`（两种模式都开；常规读写真实存储，无痕被脚本劫持到内存实现）。
  - 无痕时 `awContents.addDocumentStartJavaScript(BrowserIncognitoStorageJs.SCRIPT, arrayOf("*"))`，失败只记日志不阻断。
- 不修改常规模式的任何存储行为。

### 2.2 分段全部关闭

- 重写 `BrowserTabManager.closeAllOfMode(incognito, keepLocked = true)`：
  - 只挑当前分段的未锁定标签；
  - 关闭后若该分段为 0，追加一个该分段的主页标签并切到它（`BrowserTab(..., incognito = incognito, showHome = true)`）；
  - 清理缩略图、内嵌净读存档、Web 状态、会话；
  - 返回 false 表示无可关（全部锁定），由调用方提示。
- `BrowserTabsScreen` 的两处 CloseAll（手机底部 ✕、标签页顶栏）改用 `closeAllOfMode(showIncognito)`，false 时 Toast 既有 `x_browser_a_close_all_locked`。

### 2.3 缩略图补抓

- `BrowserTabManager.switchTo()`：切换前调用 `BrowserSessionHolder.captureActiveThumbnail()`。
- `BrowserSessionScreen`：进入标签页页前（push `MainRouteBrowserTabs`）调用一次。
- 保持现有 `captureAllowed` 与 revision 机制不变。

### 2.4 指纹进入

- 竞态修复：
  - `IncognitoTabsVerifyDialog`、`PrivateAppStartVerifyScreen`：`LaunchedEffect(Unit)` 里先 `gateway.state.first()` 取真实状态，再决定弹指纹还是密码；`launchVerify` 接收该状态。
  - 不改 `PrivateVerifyGate`/`PrivateReadGate`（由用户点击触发，状态已就绪）。
- 默认开启：
  - `PrivateConfigViewModel.savePassword` 成功且是**首次设置密码**、设备支持指纹、当前未启用指纹时，发出既有的 `RequestBiometricEnvelope`，由 `PrivateConfigRouteScreen` 弹一次系统指纹封装密码。
  - 已有密码的修改流程不自动弹，避免打扰。

### 2.5 空白页诊断

- `BrowserAwContentsClient.onConsoleMessage`：非自有前缀且级别 ≥ WARNING 时，以 `XunyeConsole` 写 logcat（URL 去掉查询串，消息截断 300 字）。不改变返回值，不影响页面。

## 3. 数据合同

| 项 | 输入 | 输出 | 生命周期 |
| --- | --- | --- | --- |
| 无痕 localStorage | 页面 `getItem/setItem` | 同标签页内可见 | 标签关闭/进程结束丢弃；不写磁盘 |
| `closeAllOfMode(incognito)` | 分段布尔 | 关闭结果 | 分段空 → 新建该分段主页标签 |
| 缩略图 | 当前 AwContents | `BrowserTabThumbnailStore` 按标签 id | 标签关闭时删除 |
| 指纹信封 | 首次设置的密码 + 系统认证 | `PRIVATE_BIOMETRIC_ENVELOPE/IV` | 关闭开关或密钥失效时清除 |

## 4. 改动范围

- `upstream/Xunye/app/src/main/java/io/legado/app/browser/engine/BrowserIncognitoStorageJs.kt`（新增）
- `upstream/Xunye/app/src/aloha/java/io/legado/app/browser/engine/AwContentsHostView.kt`
- `upstream/Xunye/app/src/aloha/java/io/legado/app/browser/engine/BrowserAwContentsClient.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/browser/engine/BrowserTabManager.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/ui/browser/BrowserTabsScreen.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/ui/browser/BrowserSessionScreen.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/ui/widget/components/privacy/IncognitoTabsVerifyDialog.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/ui/widget/components/privacy/PrivateAppStartGate.kt`
- `upstream/Xunye/app/src/main/java/io/legado/app/ui/config/privateConfig/PrivateConfigViewModel.kt`

不新增依赖、不新增字符串（除必要时）。

## 5. 执行步骤

1. 新增无痕存储脚本 + `AwContentsHostView` 接入。
2. `closeAllOfMode` 重写与标签页 ✕ 接线。
3. 缩略图补抓两处。
4. 指纹：两处 `first()` 竞态修复 + 首次设密码自动弹信封。
5. 控制台诊断日志。
6. `:app:compileAlohaDebugKotlin` 编译。
7. 构建 aloha debug APK 供真机自测。
8. 回填 LOG-299 与 `docs/会话状态交接.md`。

## 6. 验证

- 编译命令：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache "-Pksp.incremental=false"`
- 构建：`.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache "-Pksp.incremental=false"`
- 真机 AC 由操作者执行（本轮提供 APK 与自测步骤）。
- 无法自动验证：澎湃/IT之家实际渲染、指纹弹窗、分段关闭手感。

## 7. 回退

- 逐文件可回退：无痕存储只影响 `AwContentsHostView` 一行开关与一段文档起始脚本；关闭该脚本即回到旧行为。
- 分段关闭只改 `closeAllOfMode` 与两个调用点。
- 指纹自动封装只在首次设密码后触发一次，失败仅提示，不改开关。

## 8. 风险

- 文档起始脚本依赖 Aloha 内核 API；若设备内核不支持会抛异常，已用 runCatching 兜底并记录日志。
- `sessionStorage` 作为内存存储的载体，站点主动 `sessionStorage.clear()` 会连带清掉无痕数据；可接受。
- `IndexedDB`/Cache 仍与常规共享，属已知限制。
- 缩略图补抓是异步 PixelCopy，切换过快时可能仍取到上一帧。
