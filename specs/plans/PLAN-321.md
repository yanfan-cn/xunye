# PLAN-321

## 现状证据
- `BrowserNtpScreen`：`showContinueBanner` 条件只判断 `tabletLayout`；`visible` 亦然。
- `VideoDurationProbe.probe` 仅 `MediaMetadataRetriever.setDataSource(url, headers)`。
- 胶囊列表（`VideoPlayerPromptCapsule`）与播放器列表各自维护局部时长 map。

## 方案
1. NTP：条件与 `LaunchedEffect` 的 key 加入 `LocalConfiguration.orientation`；横屏强制
   `showContinueBanner = false`。
2. `VideoDurationProbe` 增加 `put(url, ms)`；`probe` 先查缓存。
3. `BrowserSessionScreen`：页面上有可播放 offer 时，用 `BrowserSessionHolder.activeHostFor(sessionKey)`
   执行 `VIDEO_DURATION_JS` 读取所有 `video.duration`，匹配 offer URL（全等/文件名包含/数量相等时按下标）
   后写入缓存。
4. 胶囊列表与播放器列表读取顺序：本地 map → 全局缓存 → 播放器当前 `durationMs`。

## 验证
- 编译 + `assembleAlohaRelease`（本轮只出 release）。
- 真机：横屏主页、同页多视频打开两个列表。
