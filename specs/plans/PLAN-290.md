# PLAN-290：平板面板/转场、净读底栏、候选栏与网页链接直达

## 1. 现状证据

- `TabletBrowserChrome`：工具箱 `AnimatedVisibility` 300/240ms slide；`showSideDrawer || showToolboxCard` 时全屏 `scrim.copy(alpha=0.32)`；标签页 `if (sidePanel == Tabs)` 无动画；候选栏 `padding(horizontal=16.dp)` 全宽。
- `TabletMyFloatingPanel`：全屏 `scrim.copy(alpha=0.32)`；面板 300/240ms slide。
- `MainScreen`：平板/手机共用 `pagerState.animateScrollToPage`；`pagerUserScrollEnabled` 平板禁用触摸滑动。
- `BrowserSessionScreen`：多选屏蔽三键栏 `.width(120.dp)`。
- `BrowserHomeTabScreen`：净读退出 `AnimatedVisibility` + `slideOutVertically` 220ms。
- `ReadBookMenuBarBottom`：1.0.7 为 `Modifier.width(if (buttonGlassEnabled) 48.dp else 40.dp)`，当前 `Modifier.weight(1f)`。
- `BookInfoRouteScreen`：`BrowserOpenBridge.offer(url)` 后 `MainActivity.createHomeIntent`；`MainActivity` 未消费打开 URL。
- `BrowseOmniboxSuggestPanel`：调用方传全宽 modifier，内部再 `fillMaxWidth()`。

## 2. 唯一方案

1. **平板面板转场/遮罩**
   - `TabletBrowserChrome`：删除 `scrimAlpha` 及 scrim Box；改为透明 `clickable` 全屏层，仍点外关闭。
   - 工具箱 enter：`fadeIn(160)` + `scaleIn(initialScale=0.94, transformOrigin=TopEnd, 180)`；exit：`fadeOut(120)` + `scaleOut(0.96, 160)`。
   - 工具箱面板加 `shadow(8dp)` + `border(1dp, outlineVariant)`。
   - 侧栏 Box 加 `shadow(8dp)` + `border(1dp)`；无 scrim。
   - `TabletMyFloatingPanel`：删除 scrim 背景/动画；enter：`fadeIn(180)` + `slideInHorizontally(-it/4, 220)`；exit：`fadeOut(140)` + `slideOutHorizontally(-it/4, 180)`；面板加同款 shadow/border。

2. **阅读列表短滑**
   - `MainScreen` 增加 `tabletShortPagerSpec = tween<Float>(160, FastOutSlowInEasing)`。
   - 仅 `BrowserFormFactor.isTablet` 且当前/目标为 `MainDestination.Bookshelf` 时使用该 spec；替换导航点击、返回、NTP 书架入口、桌面快捷方式。
   - 手机与平板其他目的地保持原样。

3. **平板标签页淡入淡出**
   - `TabletBrowserChrome` 的 `if (sidePanel == Tabs)` 改为 `AnimatedVisibility(fadeIn(180)/fadeOut(140))`。
   - 保留 `BrowserTabsScreen` 的 `disableLiquidGlass`/`disableContentSampling`；若真机动画安全回归，回退 slide。

4. **多选屏蔽栏**
   - `BrowserUiTokens` 增加 `PickBarWidthFraction = 0.30f`；`BrowserSessionScreen` 的 `.width(120.dp)` 改为 `.fillMaxWidth(PickBarWidthFraction)`；`pickBarReserve` 不变。

5. **净读退出布局位移**
   - `BrowserHomeTabScreen` 删除 `AnimatedVisibility` 的阅读器下滑；新增 `EmbeddedReaderSlide`：
     - `BoxWithConstraints` 取 `constraints.maxHeight`；
     - `Animatable(fullHeight)`，进入 280ms 到 0、退出 220ms 到 fullHeight；
     - `Modifier.offset { IntOffset(0, value.roundToInt()) }`，不建 graphicsLayer；
     - `rendered` 状态在动画结束后置 false，才释放阅读器；
     - 复用 `exitKind/exitUrl` 保留退出内容。
   - 进入净读仍用 280ms 位移。

6. **净读底栏槽位**
   - `ReadBookMenuBarBottom` 的 `ToolButtonItem` modifier 恢复 `.width(if (buttonGlassEnabled) 48.dp else 40.dp)`；保留两行标签高度修复和 `SpaceBetween`。

7. **书籍链接直达**
   - `MainIntent` 新增 `EXTRA_OPEN_BROWSER_URL`。
   - `BookInfoRouteScreen` 启动 `MainActivity.createHomeIntent` 时附带 URL；删除 `BrowserOpenBridge.offer`。
   - `MainActivity.onCreate/onNewIntent` 在首帧/路由前 `BrowserTabManager.openUserUrl(url)`；`onNewIntent` 再发 `MainShortcutBus.Event.BrowserHomeNow`。
   - `MainShortcutBus` 增加 `BrowserHomeNow`；`MainScreen` 收到后 `pagerState.scrollToPage(homePageIndex)`，不先显示 NTP。
   - 消费后移除 extra，避免重复打开。

8. **候选栏 70%**
   - `TabletBrowserLayout` 增加 `TabletOmniboxSuggestWidthFraction = 0.70f`。
   - `TabletBrowserChrome` 调用候选栏时改为 `.align(TopCenter).fillMaxWidth(0.70f)`，去掉水平 16dp padding；手机调用不变。

## 3. 数据合同

- 不新增持久化字段；不改变 `BrowserTab` 结构。
- `EXTRA_OPEN_BROWSER_URL` 只在 Activity Intent 内消费一次，不落盘。
- 面板动画、短滑、候选栏宽度均为纯 UI 常量。
- 多选屏蔽预留高度、净读底栏排序不变。

## 4. 执行步骤

1. 修改 `TabletBrowserLayout`（候选栏常量）与测试。
2. 修改 `TabletBrowserChrome`（scrim、动画、标签页、候选栏、shadow/border）。
3. 修改 `TabletMyFloatingPanel`（scrim、动画、shadow/border）。
4. 修改 `MainScreen` 短滑与 `BrowserHomeNow` 处理。
5. 修改 `BrowserUiTokens`/`BrowserSessionScreen` 屏蔽栏 30%。
6. 修改 `BrowserHomeTabScreen` 净读布局位移。
7. 修改 `ReadBookMenuBarBottom` 固定槽位。
8. 修改 `BookInfoRouteScreen`、`MainIntent`、`MainActivity`、`MainShortcutBus` 链接直达。
9. 编译、目标单测、Aloha debug 构建；更新 docs 与 LOG-290。

## 5. 测试与证据

- 纯函数单测：`TabletBrowserLayoutTest` 增加候选栏 70% 常量断言；`BrowserUiTokens.PickBarWidthFraction` 30% 断言（如可直接引用）。
- 编译：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache --console=plain`（`GRADLE_USER_HOME=D:\cursor\.gradle-home`）。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.ui.browser.TabletBrowserLayoutTest" --tests "io.legado.app.ui.book.info.*" --no-configuration-cache --console=plain`。
- 打包：`.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache --console=plain`。
- 人工验收：平板面板新转场/无遮罩、阅读列表短滑、标签页淡入淡出、屏蔽栏 30%、净读退出、净读底栏对齐、书籍链接直达、候选栏 70%。无设备时如实标记未验证。

## 6. 回退

- 面板转场为单点 `AnimatedVisibility` 参数；可回退原 slide/scrim。
- 阅读列表短滑为条件 spec；可回退默认 `animateScrollToPage`。
- 标签页 fade 可回退 slide。
- 屏蔽栏可回退 `width(120.dp)`。
- 净读退出可回退 `AnimatedVisibility` 下滑。
- 净读底栏可回退 `weight(1f)`。
- 链接直达可回退 `BrowserOpenBridge.offer` + Home intent。
- 候选栏可回退全宽。
