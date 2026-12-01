# PLAN-289：平板工具箱与“我的”面板尺寸统一

## 1. 现状证据

- `TabletBrowserLayout.toolboxWidthFraction(portrait)`：竖屏 0.5、横屏 0.4；`TabletToolboxFloatingCard` 用它 `fillMaxWidth(fraction)`。
- `TabletMyFloatingPanel` 宽度 `maxWidth * 0.4f` 限制 320–420dp，面板 `fillMaxHeight()`，顶部从状态栏下 16dp 开始，带 `MyRouteScreen` 的标题栏。
- `MyScreen` 用 `AppScaffold` + `GlassMediumFlexibleTopAppBar`，内容底部固定 120dp 填充；条目里包含只弹“敬请期待”的“广告”。
- `BrowserHomeTabScreen` 已计算传给 `TabletBrowserShell` 的 `chromeVisible`，但 `MainScreen` 不知道它。

## 2. 唯一方案

1. **统一面板宽度**
   - `TabletBrowserLayout` 删除 `toolboxWidthFraction(portrait)`，新增：
     - `TabletPanelWidthFraction = 0.4f`；
     - `tabletPanelWidthDp(screenWidthDp, screenHeightDp)`：`max(宽, 高) * 0.4`。
   - `TabletToolboxFloatingCard` 用 `LocalConfiguration.screenWidthDp/screenHeightDp` 计算宽度，并用 `BoxWithConstraints.maxWidth` 夹住，避免溢出。
   - `TabletMyFloatingPanel` 调用同一函数，得到与工具箱完全相同的宽度。

2. **工具箱高度**
   - 保留 SPEC-286 的 `heightIn(max = 可用高度)` 与内容自适应；不新增固定高度。

3. **“我的”面板去标题栏、内容自适应**
   - `TabletMyFloatingPanel` 面板本体由 `fillMaxHeight` 改为 `heightIn(max = 可用高度)`，内容多高面板多高。
   - 增加 `topInset: Dp` 参数：`padding(top = 16.dp + topInset)`；`topInset` 为浏览器顶栏高度（标签条 40dp + 功能栏 54dp）或 0。
   - 面板内容仍只做水平 slide，遮罩淡入淡出不变；打开时继续禁止缩略图截图。

4. **浏览器顶栏可见性**
   - `BrowserHomeTabScreen` 抽出 `tabletChromeVisible`，用回调 `onTabletChromeVisibleChange` 上报。
   - `MainScreen` 保存该状态；仅当当前在浏览器主页且顶栏可见时，把 `TabletBrowserLayout.TabletChromeBodyHeight` 作为“我的”面板 `topInset`，否则为 0。
   - `TabletBrowserLayout` 提供 `TabletChromeBodyHeight = 40.dp + BrowserUiTokens.TopBarHeight` 与 `myPanelTopInsetDp(chromeVisible)`，便于单测。

5. **“我的”内容复用与精简**
   - `MyScreen` 抽出 `MyEntries`（`SplicedColumnGroup` + 8 个 `ClickableSettingItem`），删除“广告”项。
   - 手机路径继续 `AppScaffold` + 标题栏，`MyEntries` 放在原滚动列中。
   - 新增 `panel: Boolean = false` 分支：面板路径不套 `AppScaffold`/标题栏，直接 `Column` + `verticalScroll` + 16dp 水平/8dp 垂直内边距；高度贴合内容，超出面板上限时滚动。
   - `MyRouteScreen`/`MyScreen` 删除已无调用方的 `onClose`，手机仍保留标题栏。

6. **MainScreen 接线**
   - 平板 `MyRouteScreen(panel = true)`，不再传 `onClose`。
   - 面板条目跳转仍先 `myPanelOpen = false`。

## 3. 数据合同

- 不新增持久化字段，不改 `MyUiState`/Intent。
- 顶栏可见性是临时 Compose 状态，不持久化。
- 面板宽度/高度为纯布局计算，不写入设置。
- 删除“广告”只删 UI 条目，保留 `R.string.ads` 资源避免影响其他潜在引用。

## 4. 执行步骤

1. 修改 `TabletBrowserLayout` 与 `TabletBrowserLayoutTest`。
2. 修改 `TabletToolboxFloatingCard` 使用新宽度函数。
3. 修改 `BrowserHomeTabScreen` 上报顶栏可见性；`MainScreen` 保存并传 `topInset`。
4. 修改 `TabletMyFloatingPanel` 为内容自适应 + `topInset`。
5. 重构 `MyScreen`/`MyRouteScreen` 的 `MyEntries`、`panel` 分支，删除“广告”和 `onClose`。
6. 更新 `docs/UI设计文档.md`、`docs/会话状态交接.md`。
7. 编译、目标单测、Aloha debug 构建。

## 5. 测试与证据

- 纯函数单测：`tabletPanelWidthUsesLongEdgeInBothOrientations`、`myPanelTopInsetBelowTabletChromeWhenVisible`。
- 编译：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache --console=plain`。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.ui.browser.TabletBrowserLayoutTest" --no-configuration-cache --console=plain`。
- 打包：`.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache --console=plain`。
- 人工验收：平板横竖屏工具箱同宽、我的面板位置/无标题栏/8 项无空白、手机无“广告”。无连接设备时如实标记未验证。

## 6. 回退

- 宽度函数为单点，回退可恢复 0.5/0.4 分方向。
- 我的面板可恢复 `fillMaxHeight` 和 `MyRouteScreen` 标题栏。
- “广告”条目与 `onClose` 可单点恢复。
- 顶栏可见性回调为新增可选参数，删除接线即回到固定偏移。
