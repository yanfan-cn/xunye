# PLAN-312：手机横屏主页隐藏主界面导轨

## 1. 现状证据

- `MainScreen.kt`：`Row { if (useRail && showBottomView) WideNavigationRail(...); AppScaffold(weight 1f) }`；
- `useRail` 来自 `MainActivity`：`smallestWidthDp >= 600 → false`，否则由「平板界面」
  `always/landscape/off/auto` 决定；
- 浏览器主页内 `navAtEnd = phoneHomeNavAtEnd(isTablet = false, landscape)` 渲染右侧竖导航。

## 2. 唯一方案

在 `MainScreen` 内新增：

```kotlin
val phoneLandscapeHome = onBrowserHome &&
    !isTabletFormFactor &&
    LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
```

并把导轨渲染条件改为 `useRail && mainUiState.showBottomView && !phoneLandscapeHome`。
右侧竖导航与内容宽度逻辑不动（`Row` 的 `weight(1f)` 自动占满）。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/main/MainScreen.kt` | 新增 `phoneLandscapeHome` 并用于导轨渲染条件 |
| `specs/logs/LOG-312.md` | 实施与构建记录 |

## 4. 数据合同

无（纯展示条件）。

## 5. 执行步骤

1. 加 `phoneLandscapeHome` 判断。
2. 修改导轨渲染条件。
3. `compileAlohaDebugKotlin` 快速编译。
4. 构建 release 1.2 双 flavor、签名、校验（复用 PLAN-311 流程）。

## 6. 测试与回退

- 编译 + release 构建成功、`apksigner verify` 通过。
- 真机：手机横屏主页无大卡片、右侧导航可用；竖屏/其它页不变。
- 回退：删除 `&& !phoneLandscapeHome`。
