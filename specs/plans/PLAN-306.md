# PLAN-306：面板返回处理器后注册

## 1. 现状证据

- `TabletBrowserChrome`：
  - 第 ~186 行 `BackHandler(enabled = sidePanel != None) { onSidePanelChange(None) }`
    在 `content()`（第 ~289 行，网页会话）**之前**注册；
  - 标签页在 `sidePanel == Tabs` 时画在 `content()` 之后的一层 `Box` 里。
- `BrowserSessionScreen` 第 ~1568 行：
  `BackHandler(enabled = sessionLifecycleState.isAtLeast(RESUMED)) { … navigateBackOrHome() }`
  在网页会话内部注册，位于上面那个处理器之后。
- `BackHandler` 按注册先后排列，系统返回交给**最后注册且启用**的那个；平板面板打开时网页仍是
  RESUMED，所以网页处理器获胜：第一次返回执行 `host.goBack()`（面板下方不可见），
  第二次退无可退执行 `clearActiveToNtp()` 回主页 —— 与操作者描述一致。
- 手机横屏 `BrowserHomeTabScreen.PhoneBrowserHome`：`BackHandler(enabled = showTabsOverlay)`
  在会话组合之前注册，同一问题。

## 2. 唯一方案

两处一起做，缺一不可：

1. **注册顺序**：把「关面板」的处理器移动到被覆盖内容**之后**注册（仍是同一处调用，不新增状态）：
   - `TabletBrowserChrome`：把 `BackHandler(enabled = sidePanel != None)` 移到 Column 末尾、
     标签页/侧栏组合完成之后。
   - `BrowserHomeTabScreen.PhoneBrowserHome`：把 `BackHandler(enabled = showTabsOverlay)`
     移到标签页浮层 `if (showTabsOverlay) { … }` 之后。
2. **显式让权**：`BrowserSessionScreen` 新增 `backGestureBlocked: Boolean = false`，
   其返回处理器改为 `enabled = RESUMED && !backGestureBlocked`；
   平板调用点传 `sidePanel != None`，手机调用点传 `showTabsOverlay`。

只做第 1 条不够：网页会话在 NTP↔网页切换时会重新组合，`DisposableEffect` 会把它重新注册到
栈顶，面板打开期间再次压过面板处理器。第 2 条让「面板打开时网页处理器直接停用」，
与组合顺序无关；第 1 条保证面板处理器本身处于可用栈位。第 2 条是自查发现的必要偏差，
已先更新本 Plan 再改代码。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/browser/TabletBrowserChrome.kt` | 移动 BackHandler 到面板之后 |
| `ui/main/home/BrowserHomeTabScreen.kt` | 移动浮层 BackHandler 到浮层之后；两处会话传入 `backGestureBlocked` |
| `ui/browser/BrowserSessionScreen.kt` | 新增 `backGestureBlocked` 参数并用于返回处理器 `enabled` |

不改导航结构、不改网页后退实现、不改顶栏返回按钮。

## 4. 数据合同

无。

## 5. 执行步骤

1. 删除原位置的两个 `BackHandler` 调用。
2. 在对应组合末尾重新声明（`enabled` 条件与回调不变）。
3. 在注释中写明「注册顺序 = 优先级，必须在会话之后」。
4. 编译；真机按 SPEC-306 §8 验证。

## 6. 测试与回退

- 命令：
  ```text
  .\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
  .\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
  ```
- 真机：平板标签页/书签/历史/下载/工具箱各按一次系统返回；手机横屏标签页浮层按一次返回。
- 回退：把两个 `BackHandler` 移回原位。
