# PLAN-320

## 现状证据
- `MainScreen` 横屏分支 `navAtEnd`：`Column(align(CenterEnd))` 内含胶囊 Column，
  宽高均 wrap-content。
- `FloatingBarLabel`（`MainScreen` 内私有）使用 `Modifier.fillMaxWidth()`，注释写的是窄屏防溢出。

## 方案
1. 把 `fillMaxWidth()` 改为 `wrapContentWidth(Alignment.CenterHorizontally)`（保留 2dp 内边距）。
2. 其余不变：仍由 `showLabel && (alwaysShowLabel || selected)` 控制标签显隐。

## 验证
- `:app:assembleAlohaDebug` 通过；产物 2.8.7-beta。
- 真机：横屏主页观察右缘导航、点击三项；竖屏回归。
