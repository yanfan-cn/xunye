# PLAN-286：平板端标签逻辑、工具箱、我的悬浮面板与多选屏蔽

## 1. 现状证据

- `BrowserTabManager.openUserUrl` 对所有形态都执行“非唯一空白主页就新建”。
- `TabletBrowserLayout.tabletToolboxHeightFraction() = 0.55f`；`TabletToolboxFloatingCard` 用固定高度，`BrowserToolboxBody` 的网格使用 `weight(1f)`。
- 平板“我的”是 `MainScreen` 的 `HorizontalPager` 页面；平板入口有左侧 `WideNavigationRail` 和网页顶栏“我的”。
- `TabletSettingsScreen` 调用 `BrowserConfigScreen` 时未传 `onOpenPickBlock`，默认空 lambda。
- 屏蔽底栏在 `BrowserSessionScreen` 内使用全宽 `FloatingBottomBar`，`pickBarReserve` 只依赖高度。
- 中文资源 `x_browser_a_pick_block`、`x_settings_pick_block` 等仍为“点选屏蔽/點選遮蔽”。

## 2. 唯一方案

1. **平板标签打开策略**
   - `BrowserTabManager.openUserUrl` 增加 `reuseActiveTab: Boolean = reuseActiveTabByFormFactor()`；默认值通过 `BrowserFormFactor.isTablet(appContext)` 计算。
   - 为 true 时直接走 `openUrlInActive`，否则保留现有新建判定。
   - 手机/折叠屏外屏（sw<600）不受影响；测试显式传参覆盖两种策略。

2. **平板工具箱自适应高度**
   - `BrowserToolboxBody` 增加 `wrapContent: Boolean = false`。
   - `wrapContent=true`（仅平板非编辑态）时：
     - 面板外层 `Column` 使用 `Modifier.heightIn(max = 可用高度).verticalScroll(...)`；
     - 内容用 `FlowRow(maxItemsInEachRow = 4)`，每格宽度 `(maxWidth - 3*12dp)/4`；
     - 网页背景卡保留在顶部；
     - 面板高度由内容决定，超过可用高度才滚动。
   - 编辑态仍使用现有 `LazyVerticalGrid` + 固定最大高度（拖拽排序需要 bounded 父容器）。
   - `TabletToolboxFloatingCard` 用 `BoxWithConstraints` 获取可用高度，去掉 `screenHeight * 0.55f`。
   - 提取 `ToolboxGridCell` 与快捷入口定义，避免两套点击逻辑分叉。

3. **平板“我的”左侧悬浮面板**
   - `MainScreen` 增加 `myPanelOpen` 状态与 `openMyPanel()`。
   - 平板（`isTabletFormFactor`）点导航栏“我的”或网页顶栏“我的”时打开面板，不再切 pager。
   - 新增 `TabletMyFloatingPanel`：全屏 Box + 遮罩 + 左侧 `AnimatedVisibility` 面板；宽度 `min(420dp, maxWidth*0.4f).coerceAtLeast(320dp)`，上下 16dp、左 16dp、圆角 24dp。
   - 面板内容复用 `MyRouteScreen`；增加可选 `onClose`，在顶栏显示关闭按钮。
   - 动画只对面板做水平 slide（避免 SPEC-100 的 fade/scale 覆盖 AwContents）；遮罩单独淡入淡出。
   - 点遮罩、返回、再次点“我的”、关闭按钮关闭；面板内条目先关闭再跳转。
   - 手机仍走 pager 的 `MainDestination.My`。

4. **多选屏蔽底栏**
   - `BrowserSessionScreen` 屏蔽栏 `FloatingBottomBar` 外层改为 `Modifier.width(120.dp)` 并居中（父 Column `Alignment.CenterHorizontally`）。
   - `pickBarReserve` 不动，网页留白保持一致。

5. **平板设置入口**
   - `TabletSettingsScreen` 增加 `onOpenPickBlock` 参数并传给 `BrowserConfigScreen`。
   - `SettingsActivity` 传入 `backStack.add(MainRouteBrowserPickBlock)`。

6. **中文更名**
   - `values-zh`、`values-zh-rTW`、`values-zh-rHK` 的“点选屏蔽/點選屏蔽/點選遮蔽”改为“多选屏蔽/多選屏蔽”，提示同步。
   - 英文 `values/strings_x_browser_a.xml`、`values/strings_x_settings.xml` 不动。

## 3. 数据合同

- 不新增持久化字段；`videoPlayerPromptEnabled` 等设置不变。
- 我的面板是临时 UI 状态，不持久化；关闭后不改变当前分页/网页。
- 平板标签复用只更新当前 `BrowserTab` 的 url/title/omniboxLabel/showHome/navEpoch，与 `openUrlInActive` 现有语义一致。
- 缩略图缓存不属于本 Plan。

## 4. 执行步骤

1. 修改 `BrowserTabManager` + `BrowserTabManagerTest`，验证手机/平板两条路径。
2. 修改 `TabletBrowserLayout`/`TabletToolboxFloatingCard`/`BrowserToolboxSheet`，实现自适应高度；补布局纯函数测试（如抽出高度策略）。
3. 新增 `TabletMyFloatingPanel`，接入 `MainScreen` 的平板入口和返回处理；`MyRouteScreen`/`MyScreen` 增加可选关闭按钮。
4. 修改 `BrowserSessionScreen` 屏蔽栏宽度。
5. 修改 `TabletSettingsScreen`、`SettingsActivity` 入口。
6. 更新中文资源。
7. 运行 `:app:testAlohaDebugUnitTest --tests ...` 与 `:app:compileAlohaDebugKotlin`。

## 5. 测试与证据

- 单元测试：`BrowserTabManagerTest` 新增 `openUserUrlOnTabletReusesActiveTab`、`openUserUrlOnPhoneCreatesNewTab`。
- 布局纯函数：如新增 `TabletBrowserLayout` 高度/宽度计算，补 `TabletBrowserLayoutTest`。
- 编译：`.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache`。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.browser.engine.BrowserTabManagerTest" --tests "io.legado.app.ui.browser.*"`。
- 人工验收：平板横竖屏工具箱、我的面板、屏蔽底栏 120dp、设置入口。

## 6. 回退

- 标签策略由单一布尔参数控制，可回退为默认 false。
- 工具箱 `wrapContent` 默认 false，手机路径不变；平板可回退固定高度。
- 我的面板为新增覆盖层，删除入口接线即回到 pager 整页。
