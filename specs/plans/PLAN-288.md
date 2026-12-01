# PLAN-288：巡页播放器入口、下载大小、书籍网页链接与净视开关

## 1. 现状证据

- `AndroidManifest.xml` 的 `BrowserVideoPlayerOpenWith` 使用 `@string/x_browser_d_open_with`，中文为“用巡页播放视频”，英文为“Open video with Xunye”。
- `BrowserDownloadsScreen.DownloadRow` 在进度条 `Row` 内显示 `sizeLabel`。
- `WebArticleBookFactory.createEphemeralBook` 将 `customIntro = pageUrl`，`BookInfoScreen` 的纯文本简介只渲染 `AnimatedTextLine`。
- `BrowserConfigScreen` 设置项标题为 `x_settings_video_player_prompt`，净视悬浮球项带 `x_settings_video_floating_ball_desc`。
- `BrowserSessionScreen` 的 `onOpenVideoCapsule` 只清除 `dismissedVideoPromptUrl` 并 toast，不切换设置。
- `BrowserToolboxActions` 已有 `videoCapsuleAvailable` 与 `onOpenVideoCapsule`。

## 2. 唯一方案

1. **外部播放器名称**
   - 修改 `values/strings_x_browser_d.xml`、`values-zh/...`、`values-zh-rTW/...`、`values-zh-rHK/...` 的 `x_browser_d_open_with`：
     - 简中“巡页播放器”；
     - 繁中“巡頁播放器”；
     - 英文“Xunye Player”。

2. **下载大小位置**
   - `DownloadRow` 状态文字改为 `Row`：`Text(statusLabel)` + 可选 `Text(sizeLabel)`；仅 RUNNING/PAUSED/QUEUED 显示。
   - 进度条行移除 `sizeLabel`，进度条 `weight(1f)` 占满。
   - COMPLETED/FAILED 下方的 size 行保持。

3. **书籍详情网页链接**
   - `BookInfoIntroContent.Plain` 若文本是单个 http(s) URL，渲染为可点击文本（保留原样式/换行）。
   - 点击回调把 URL 交给巡页内置浏览器：`BrowserOpenBridge.offer(url)` + 启动 `MainActivity`（与分享/更新等入口一致）。
   - 打开策略由 `BrowserTabManager.openUserUrl` 统一处理：手机新建、平板按 SPEC-286 复用当前标签。
   - 非 URL 简介保持不可点击。

4. **设置项更名/去小字**
   - `values/strings_x_settings.xml`、`values-zh/...`、`values-zh-rTW/...`、`values-zh-rHK/...`：
     - `x_settings_video_player_prompt` → “自动启用净视” / `Auto-enable video capsule` / 繁中“自動啟用淨視”；
     - 描述同步为“检测到可播放视频时自动显示净视胶囊” / `Show the video capsule automatically when a playable video appears`。
   - `BrowserConfigScreen` 的净视悬浮球 `SwitchSettingItem` 删除 `description`。
   - 保留 `videoPlayerPromptEnabled` 字段与默认值。

5. **工具箱净视胶囊开关**
   - `BrowserSessionScreen` 的 `onOpenVideoCapsule`：
     - 翻转 `chromePrefs.videoPlayerPromptEnabled`；
     - 若关闭：当前 `videoOffer` 不再显示（`showVideoPlayerPrompt` 立即变 false），并清除 `dismissedVideoPromptUrl`；
     - 若开启：清除 `dismissedVideoPromptUrl`，当前页有 offer 时立即重新显示胶囊/球；
     - 无 offer 时 toast 提示“当前页未检测到可播放视频”。
   - `BrowserToolboxActions.videoCapsuleAvailable` 改为表示“当前页有可播视频”，不再等同于设置开启；图标强调色仍按此。
   - 平板工具箱同一回调。

## 3. 数据合同

- 不改下载模型字段；`sizeLabel` 复用。
- 不改书籍数据；链接从 `customIntro` 文本识别。
- `videoPlayerPromptEnabled` 仍为布尔偏好，默认值不变。
- 外部 alias 只改 label，不改 intent-filter。

## 4. 执行步骤

1. 修改四处 `x_browser_d_open_with`。
2. 修改 `DownloadRow` 布局。
3. 修改 `BookInfoScreen` 的纯文本简介点击；接入 `BrowserOpenBridge` 与 `MainActivity`。
4. 修改设置字符串与 `BrowserConfigScreen` 描述。
5. 修改 `BrowserSessionScreen` 净视胶囊点击；同步平板/手机调用。
6. 补测试：`BrowserDownloadModelsTest` 或 Compose 不可测时补纯函数；`BookInfo` URL 识别抽纯函数并测试。
7. 编译与目标单测。

## 5. 测试与证据

- 纯函数测试：`BookInfoIntroLinkTest`（单个 http(s) URL 识别、普通文本不识别）。
- 编译：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache`。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.browser.engine.BrowserDownloadModelsTest" --tests "io.legado.app.ui.book.info.*"`。
- 人工验收：外部打开方式、下载行、书籍链接、设置文案、工具箱净视开关。

## 6. 回退

- 文案改动可逐项回退。
- 下载行可恢复 size 到进度条右侧。
- 书籍链接点击可回退为纯文本。
- 净视图标可回退为只清除 dismissed 状态。
