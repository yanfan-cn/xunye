# PLAN-287：引导页文档语言与标签页缩略图/标题修复

## 1. 现状证据

- `LocalizedAssets.effectiveLocale` 先取 `AppCompatDelegate.getApplicationLocales()`，为空再取 `context.resources.configuration.locales[0]`。
- `OnboardingViewModel` 的语言 collector 只重新调用 `readAsset`；当 per-app locale 尚未同步、但应用语言状态已为 `zh` 时，仍会走系统英文。
- `BrowserSessionHolder.captureActiveThumbnail()` 在标签页打开后调用；`AwContentsHostView.capturePreviewAsync` 对窗口做 `PixelCopy`，会把标签页覆盖层截入。
- `BrowserTabManager.tabDisplayTitle` 在 `showHome=true` 时直接返回 `homeLabel`。
- 缩略图缓存目录为 `filesDir/tab_thumbs`。

## 2. 唯一方案

1. **引导文档语言**
   - `LocalizedAssets` 增加基于应用语言的解析入口：`readText(context, fileName, language: String?)`。
   - `OnboardingViewModel` 的 `readAsset` 使用当前 `uiState.language`（`auto/zh/tw/en`）解析；`auto` 时再取平台/系统 locale。
   - `OnboardingUiState.language` 变化后重读两篇文档，确保选择后立即切换。
   - 保留现有 `assetDirectory(Locale)` 逻辑与回退顺序。

2. **缩略图来源**
   - 移除 `BrowserTabsScreen` 打开时的 `captureActiveThumbnail()`。
   - 移除/跳过会在一层遮罩出现后截图的 capture 调用：切换标签、打开新标签、关闭标签、回 NTP 的 capture 改为“仅当网页仍可见”才执行，或改由网页可见期间触发。
   - 在 `BrowserSessionScreen` 页面完成/恢复可见时，按当前会话节流截取一次缩略图；不把标签页/侧栏/遮罩截入。
   - 新增 `BrowserTabThumbnailStore` 版本标记：App 版本变化或缓存版本升级时清理一次旧缩略图（只删 `tab_thumbs`）。

3. **标签标题**
   - 新增 `tabGridTitle(tab, homeLabel)`：`title` 非空用 `title`；否则 `url` 有 host 用 host；否则 `homeLabel`。
   - `BrowserTabsScreen` 使用 `tabGridTitle`；`tabDisplayTitle` 保持其他入口语义不变，避免影响 NTP 标签条。
   - 页面标题回调继续写入 `title`；不改变回调的 sessionKey 过滤。

## 3. 数据合同

- 缩略图仍是内存 `Bitmap` + `filesDir/tab_thumbs/<tabId>.webp`；不新增网络请求。
- 清理缓存只影响缩略图，不影响标签、历史、书签。
- 标题不新增字段；仅改变标签页卡片的显示优先级。

## 4. 执行步骤

1. 修改 `LocalizedAssets`，增加按语言读取的重载；补 `LocalizedAssetsTest`（zh/tw/en/auto 解析）。
2. 修改 `OnboardingViewModel`，按 `language` 读取并响应切换。
3. 修改 `BrowserTabsScreen` 去掉打开时 capture，改用 `tabGridTitle`。
4. 修改 `BrowserSessionHolder`/`BrowserSessionScreen` 的 capture 时机（可见时、节流）；标签页/面板打开时跳过。
5. 修改 `BrowserTabThumbnailStore` 增加缓存版本清理。
6. 补 `BrowserTabManagerTest` 的 `tabGridTitle` 用例与缩略图 store 版本测试（如可行）。
7. 编译与目标单测。

## 5. 测试与证据

- `LocalizedAssetsTest`：`zh` 对应 `assets/`、`tw/hk` 对应繁体目录、`en` 对应 `assets-en`、`auto` 回落系统。
- `BrowserTabManagerTest`：标题优先级（title > host > 新标签页；showHome 有 url 仍显示 host）。
- 缩略图：无法在 JVM 测试 PixelCopy，真机人工验收；至少验证缓存版本清理函数与 capture 门控纯逻辑。
- 编译：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache`。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.help.storage.LocalizedAssetsTest" --tests "io.legado.app.browser.engine.BrowserTabManagerTest"`。

## 6. 回退

- 引导语言可回退为仅平台 locale（删除显式语言参数调用）。
- 缩略图 capture 可恢复原调用点；缓存版本清理可通过提高/移除版本号停用。
- 标题可回退 `tabGridTitle` 到 `tabDisplayTitle`。
