# PLAN-319

## 现状证据
- `BrowserVideoPlayerScreen` 的 `playlist` 只用于菜单列表，无时长；`formatTime` 已存在。
- `BrowserVideoOffer` 无时长字段。

## 方案
1. 新增 `probeVideoDurationMs(url, headers)`（MediaMetadataRetriever，IO 线程，失败 null）。
2. `LaunchedEffect(playlist)` 串行探测最多 12 条，结果存 `mutableStateMapOf`。
3. 菜单项显示标题 + 时长。
4. `LaunchedEffect(durationMs, probed.size)`：未手动选片、当前 < 8s、存在 > 当前 + 2s 的最长视频时切换一次；
   手动选片置 `userPickedVideo = true`。

## 验证
- 编译 + 构建；真机同页多视频观察默认选择与列表时长。
