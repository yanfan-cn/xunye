# PLAN-317

## 现状证据
- `ShortCuts.buildScan` 用 `NEW_TASK` 直接启动 `QrCodeActivity`；
  `QrCodeActivity.onScanResultCallback` 无条件 `setResult` + `finish`。
- `QrCodeFragment.onScanResultCallback` 直接调用 `setAnalyzeImage(false)`。

## 方案
1. 识别结果回调：无 `callingActivity` 时用 `MainIntent.createHomeIntent` +
   `EXTRA_OPEN_BROWSER_URL` 交给主界面，再 `finish`。
2. 已 finish/destroyed 直接返回。
3. `setAnalyzeImage(false)` 用 `runCatching` 包裹。

## 验证
- 编译 + 构建；真机：桌面 shortcut 扫码 / 应用内扫码两条路径。
