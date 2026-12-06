# PLAN-302：启动恢复全部标签并落在主页

## 1. 现状证据

| 事实 | 位置/证据 |
| --- | --- |
| 设备上标签列表为空 | `shared_prefs/browsesth_browser_tabs.xml` = `<map />` |
| 恢复关闭即清空标签与快照 | `BrowserTabManager.persist()`：`BrowserTabPersist.clear` + `BrowserTabWebStateStore.clear` |
| 默认关闭由 SPEC-296 引入 | `BrowserChromePrefs.restoreSessionOnLaunch` 默认 `false` |
| 继续浏览卡片位置/圆角 | `BrowserNtpScreen` 中 `NtpTopBarHeight + 24.dp`；`BrowserContinueBrowsingBanner` 中 `RoundedCornerShape(14.dp)` |

## 2. 唯一方案

### 2.1 持久化

- `BrowserTabManager.persist()`：去掉「恢复关闭就 clear」分支，始终 `BrowserTabPersist.save(...)`。
- `BrowserTabPersist.save(...)`：写入前过滤 `incognito = true` 的标签；
  `activeId` 若指向被过滤的标签，写第一个常规标签的 id（没有常规标签则写空串）。
- `BrowserTabPersist.clear(...)` 仅保留给「清除标签数据」与 SPEC-278 的崩溃兜底使用。

### 2.2 启动分支（`BrowserTabManager.init`）

- `guard.disableRestore`：保持现状（清标签 + 清快照）。
- `restoreSessionOnLaunch == false`：
  - `BrowserTabWebStateStore.clear(app)`（不恢复页面快照）；
  - `BrowserLaunchGuard.markSurvived()`；
  - `BrowserTabPersist.load(app)` → 若有标签：全部 `showHome = true` 后写入内存，
    `activeId` 取已存的 active（不存在则第一个），`BrowserTabThumbnailStore.preloadFromDisk`；
  - 不排队 eager load、不建 WebView、不请求网络。
- `restoreSessionOnLaunch == true`：保持现状（恢复标签 + 加载 active 标签 URL/快照）。

### 2.3 继续浏览卡片样式

- `BrowserContinueBrowsingBanner`：`RoundedCornerShape(24.dp)`（原 14dp）。
- `BrowserNtpScreen`：
  - 手机：`top = NtpTopBarHeight + 16.dp`（原 24dp）；
  - 平板：`top = 8.dp + ControlMedium + 16.dp`（原 24dp）。

## 3. 数据合同

| 项 | 输入 | 输出 | 生命周期 |
| --- | --- | --- | --- |
| 标签持久化 | `_tabs`（过滤无痕） | `browsesth_browser_tabs` | 每次标签变化 |
| 启动标签恢复 | 持久化 JSON | `_tabs` / `_activeId` | 进程启动一次 |
| 继续浏览 | `BrowserContinueStore` | 主页右上角卡片 | 每次启动首次进主页 |

## 4. 改动范围

- `app/src/main/java/io/legado/app/browser/engine/BrowserTabPersist.kt`
- `app/src/main/java/io/legado/app/browser/engine/BrowserTabManager.kt`
- `app/src/main/java/io/legado/app/ui/browser/BrowserContinueBrowsingBanner.kt`
- `app/src/main/java/io/legado/app/ui/browser/BrowserNtpScreen.kt`
- 测试：`app/src/test/java/io/legado/app/browser/engine/`（无痕过滤的纯函数测试）

不新增字符串。

## 5. 执行步骤

1. `BrowserTabPersist.save` 过滤无痕标签 + activeId 兜底。
2. `BrowserTabManager.persist` 去掉 clear 分支。
3. `init` 增加“恢复标签但落主页”分支。
4. 卡片圆角 24dp、间距 16dp。
5. 单元测试（过滤 + activeId 兜底）。
6. 编译、构建、装机验证（3 标签重启 / 开关打开 / 无痕不恢复）。
7. 回填 LOG-302。

## 6. 验证

```text
.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
```

真机：开 3 个常规标签 + 1 个无痕标签 → 杀进程 → 重启：3 个常规标签在、落主页、右上角有「继续浏览」；
打开「启动时恢复上次浏览页面」→ 杀进程 → 重启：直接进上次网页。

## 7. 回退

- `persist()` 恢复原来的 clear 分支即回到 SPEC-296 行为；
- `init` 的新分支可单独移除，不影响恢复开启路径。

## 8. 风险

- 标签列表持久化后，启动时会恢复多个标签但都不加载页面；用户切到某个标签才加载，首屏更快但会看到“空白+标题”。
- 无痕标签不落盘意味着无法跨进程保留无痕现场，这是有意为之。
