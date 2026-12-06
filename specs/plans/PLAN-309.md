# PLAN-309：平板继续浏览策略与卡片样式

## 1. 现状证据

- `BrowserContinueBrowsingBanner`：`Row(...).shadow(6.dp, shape)`；
- `BrowserNtpScreen`：手机 `top = NtpTopBarHeight + 16.dp`，平板 `top = 8.dp + ControlMedium + 16.dp`；
- `BrowserChromePrefs.restoreSessionOnLaunch` getter 固定默认 `false`；
  `continueBrowsingPrompt` getter 在 restore 开启时强制 false（互斥）；
- `BrowserConfigScreen` 的「继续浏览弹窗」开关无平板分支。

## 2. 唯一方案

1. 卡片：删除 `.shadow(...)`；NTP 两处 top 间距 `16.dp → 8.dp`。
2. NTP：`visible = showContinueBanner && continueOffer != null && !tabletLayout`，
   并在 LaunchedEffect 中平板直接不展示（清 `showContinueBanner`）。
3. 设置：`if (!isTablet) { SwitchSettingItem(继续浏览弹窗) }`。
4. `BrowserChromePrefs` 保存 `appContext`；`restoreSessionOnLaunch` getter：
   `if (prefs.contains(KEY)) stored else BrowserFormFactor.isTablet(appContext)`。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/browser/BrowserContinueBrowsingBanner.kt` | 去阴影 |
| `ui/browser/BrowserNtpScreen.kt` | 上移 8dp、平板不显示 |
| `ui/config/browserConfig/BrowserConfigScreen.kt` | 平板隐藏继续浏览设置项 |
| `browser/engine/BrowserChromePrefs.kt` | 平板默认恢复上次页面 |
| `specs/logs/LOG-309.md` | 实施记录 |

## 4. 数据合同

- `restore_session_on_launch`：键存在 → 用户显式值；键不存在 → 平板 true / 手机 false。
- 不写入新键、不迁移旧数据。

## 5. 执行步骤

1. 改卡片与 NTP 布局。
2. 改设置页条件渲染。
3. 改 prefs 默认值（含 appContext 字段）。
4. 编译 + 单测（若涉及 prefs 单测则补）。

## 6. 测试与回退

- 编译与出包见 PLAN-311。
- 真机：手机卡片位置/无阴影；平板无卡片、启动直接进网页、设置无该项。
- 回退：恢复 shadow 与 16dp；prefs getter 恢复 false。
