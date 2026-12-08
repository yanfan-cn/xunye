# PLAN-313

## 现状证据
- `BrowserDownloadItem.totalBytes` 来自 `Content-Length`；为 -1 时 `progressPercent = -1`，
  UI 走不确定进度条（`LinearProgressIndicator()` 无 progress）。
- 行内大小只在 `PAUSED`/`QUEUED` 显示（`BrowserDownloadsScreen.showInlineSize`）。

## 方案
1. `BrowserDownloadRepository`：总长为 -1 时用 `HEAD` 请求再探测一次（8s 超时，失败返回 -1）。
2. `BrowserDownloadsScreen`：RUNNING 也显示大小；可确定进度时右侧追加 `NN%`。

## 验证
- `:app:compileAlohaDebugKotlin` + `assembleAlohaDebug`。
- 真机：任意大文件下载观察百分比/速度/大小；ColorOS 17 待用户复测。
