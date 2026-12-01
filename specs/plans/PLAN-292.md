# PLAN-292：平板标签页转场、净读切标签与底栏英文标签

## 1. 现状证据

- `TabletBrowserChrome` 标签页用 `AnimatedVisibility(fadeIn(180)/fadeOut(140))` 包住 `BrowserTabsScreen`。
- `BrowserHomeTabBody` 的 `EmbeddedReaderSlide` 以 `showEmbeddedReader` 驱动；切标签后 `embeddedKind=null`，触发 220ms 下滑。
- `ReadBookMenuBarTool.ToolButtonItem` 固定 `labelHeight = 22.sp`、`maxLines=2`；`ReadBookMenuBarBottom` 的 `Row` 使用 `CenterVertically`，每列高度不同时图标错位。

## 2. 唯一方案

1. **标签页布局位移**
   - `TabletBrowserChrome` 删除标签页的 `AnimatedVisibility` fade。
   - 新增私有 `TabletTabsSlide(visible, content)`：
     - `BoxWithConstraints` 取 `constraints.maxWidth`；
     - `Animatable` 控制 `Modifier.offset { IntOffset(x, 0) }`；
     - 打开：从右侧宽度滑到 0，180ms `FastOutSlowInEasing`；
     - 关闭：从 0 滑到右侧宽度，180ms；
     - `rendered` 在滑出结束后才置 false；不建 graphicsLayer。
   - 标签页内容仍为 `BrowserTabsScreen`。

2. **净读切标签直达**
   - `BrowserHomeTabBody` 用 `key(active?.id)` 包住 `EmbeddedReaderSlide`。
   - 标签 id 变化时旧 `EmbeddedReaderSlide` 立即销毁，不执行 220ms 退出；新标签从 `visible=false` 开始。
   - `BrowserTabEmbeddedReaderStore` 仍按标签保存净读状态，切回时正常进入。

3. **净读底栏英文标签**
   - `ReadBookMenuBarBottom` 的功能行 `Row` 改 `verticalAlignment = Alignment.Top`。
   - `ToolButtonItem` 删除固定 `22sp` 高度 Box；`Text` 改 `maxLines = 5`、`overflow = Ellipsis` 兜底，保留 9sp/11sp、`softWrap`、文字宽度限制。
   - 每列图标仍为 40/48dp；行内最高标签决定行高，图标统一在顶部。

## 3. 数据合同

- 不新增持久化字段。
- 标签页滑动为临时 UI 状态。
- 净读页状态仍由 `BrowserTabEmbeddedReaderStore` 按 tab id 保存。
- 底栏标签/排序配置不变。

## 4. 执行步骤

1. 修改 `TabletBrowserChrome` 标签页转场。
2. 修改 `BrowserHomeTabBody` 的 `EmbeddedReaderSlide` key。
3. 修改 `ReadBookMenuBarBottom` / `ReadBookMenuBarTool` 标签布局。
4. 编译、目标单测。
5. 构建 Aloha debug。
6. 更新 LOG-292 与 docs。

## 5. 测试与证据

- 编译：`GRADLE_USER_HOME=D:\cursor\.gradle-home .\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache --console=plain`。
- 目标单测：`.\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.ui.browser.TabletBrowserLayoutTest" --no-configuration-cache --console=plain`。
- 构建：`.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache --console=plain`。
- 人工验收：平板标签页滑动、净读中切标签、切回净读、英文底栏多行同高。无设备时如实标记未验证。

## 6. 回退

- 标签页可回退 `AnimatedVisibility` fade。
- 净读 key 可移除，恢复退出下滑。
- 底栏可恢复固定两行高度与 `CenterVertically`。
