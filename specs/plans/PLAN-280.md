# PLAN-280：快速滚动进度条实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-280 |
| 对应 Spec | [`../features/SPEC-280.md`] |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区 395 个未提交条目，保留不动） |
| 对应 Log | [`../logs/LOG-280.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`BrowserSessionScreen` 在 `AlohaBrowserCompose` 之上用 `Box` 叠放加载条、地址建议、底部 chrome（`BrowserSessionScreen.kt:2015-2382`）。
- 可复用能力：`onScrollDirection` 已由 JS 滚动钩子上报方向，用于自动隐藏顶栏（`:2089-2101`）；`AwContents` 支持 `evaluateJavaScript`。
- R1 缺口：没有滚动进度、速度或可拖动控件；JS 只上报方向，不提供 y/max。
- R2 缺口：已有滑块但 70ms 采样跳格、父级每次采样重组、拖动每事件扫描 DOM；底栏/全屏条件不完整。
- 已验证命令：只读代码、JS 语法检查、`git diff --check`；按操作者要求不运行 Gradle。
- 未验证：编译、单测、真机手感、尺寸、触摸冲突；本机无设备。

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：[`../features/SPEC-280.md` §2]
- 任务下达者确认：2026-11-29 明确回复“确认”；2026-11-30 对 R2 回复“确认，按复述开工”
- 需求变化后重新确认：2026-11-30 R2，已确认全屏含义、底栏避让方式和“完全不跑 Gradle”
- 红色问题：无
- 批准方案、范围和限制：无
- 本 Plan 不得扩大确认范围。

采用方案：保留 SPEC-279 的滚动状态上报与 `BrowserScrollIndicatorPolicy` 纯策略，把滑块状态移入独立 `BrowserScrollIndicatorState`，用 `graphicsLayer` 读取动画值，避免每个滚动采样重组整个 `BrowserSessionScreen`。滑块只占右侧 16dp 宽；触摸用 `detectDragGestures`，拖动时调用宿主 `scrollToFraction`。显示状态由速度阈值和 5000ms 静止超时控制；底栏可见时按底栏高度收缩轨道；工具箱全屏时保留滑块并避开退出按钮。

R2 性能修复：

- JS 滚动上报从固定 70ms 改为 `requestAnimationFrame` 合帧，目标约 30fps；滑块用 `Animatable` 线性补间，渲染帧连续移动。
- `onScrollMetrics` 只写状态对象，不直接改 `BrowserSessionScreen` 的 `mutableFloatStateOf`；滑块自身读取状态，父级不随采样重组。
- 拖动时宿主每帧合并为一次 `evaluateJavaScript`，只发送最新目标比例。
- 页面侧在 `__xunyeScrollBridge` 中缓存滚动容器，并提供 `scrollToFraction`；拖动不再每个事件扫描最多 500 个 DOM 节点。

实施后流程：

```text
网页滚动 -> JS 每帧(约30fps)上报 y/max/v -> 策略判断快速? -> 显示滑块
滑块用 Animatable 在采样间连续移动 -> graphicsLayer 平移
拖动滑块 -> 每帧合并最新比例 -> host.scrollToFraction
  -> 页面 bridge 复用缓存容器并直接滚动
松手/静止 5000ms -> 淡出
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `ui/browser/BrowserScrollIndicator.kt` | 16dp 滑块、独立状态、Animatable、graphicsLayer、拖拽手势、淡入淡出 | 不影响网页手势区域 |
| `browser/engine/BrowserScrollIndicatorPolicy.kt` | 快速阈值、比例、拖拽映射、5000ms 淡出 | 纯函数，不依赖 Android |
| `ui/browser/BrowserSessionScreen.kt` | 状态对象、回调、底栏/全屏避让、覆盖层接线 | 现有 chrome/加载条不变 |
| `browser/engine/BrowserScrollBridge.kt` | rAF 合帧上报、缓存滚动容器、拖动专用 bridge、5000ms 常量 | 保留恢复脚本与上报格式 |
| 两个 `AwContentsHostView.kt` | `scrollToFraction` 每帧合并最新目标 | 现有 `restoreScrollY` 不变 |
| 目标单测 | 5000ms、rAF/bridge 脚本断言 | 不改无关测试 |
| 字符串资源四语 | 无障碍名称 | 其他文案不变 |

关键合同：

- 快速阈值：`|velocity| >= 1200 CSS px/s` 且 `max > 0`。
- 滑块 `16dp × 44dp`，圆角；颜色 `#BFBFBF`、alpha `0.45`；轨道高度 = 网页可视区高度减去底栏避让高度（由 `onSizeChanged` 获取）。
- 可拖动距离 = `trackHeight - 44dp`；比例 = `(按下比例 + dy / 可拖动距离).coerceIn(0,1)`。
- 显示保持：最后一次快速滚动/拖动结束后 5000ms 淡出；拖动中不淡出。
- 页面不可滚动、NTP、视频 HTML5 全屏、选元素模式：不显示；工具箱全屏：显示。
- 底栏避让：仅 `!tabletEmbedded && phoneSplitChrome && phoneChromeVisible` 时底部预留 `floatingChromeReserve`；底栏隐藏时为 0；工具箱全屏时预留退出按钮的 110dp。
- 触摸区域仅右侧 `16dp`（可加透明外扩，但不得覆盖网页主要内容）。
- 状态合同：`BrowserScrollIndicatorState.fraction/visible/dragging` 只在滑块子树读取；父级只在显示/隐藏或拖动开始/结束时写状态。
- 拖动合同：每个渲染帧最多一次 `scrollToFraction`，只保留最后目标；页面侧不得重复扫描 DOM。

明确不做：

- 常驻滚动条或百分比数字；
- 自定义颜色/尺寸设置；
- 修改网页 DOM 的滚动条样式；
- 在非网页页面（NTP）显示。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 更新纯策略：5000ms + 单测断言 | `BrowserScrollIndicatorPolicy.kt`、测试 | 无 | 代码审查 |
| 2 | 改造滑块：16dp、浅灰、独立状态、Animatable、graphicsLayer | `BrowserScrollIndicator.kt` | 1 | 代码审查 |
| 3 | 宿主合并拖动目标，页面 bridge 缓存容器 | 两个 `AwContentsHostView.kt`、`BrowserScrollBridge.kt` | 1 | 代码审查 |
| 4 | 屏幕接线状态、5000ms、底栏避让、工具箱全屏 | `BrowserSessionScreen.kt` | 2,3 | 代码审查 |
| 5 | 更新 rAF/bridge 单测断言 | `BrowserScrollBridgeTest.kt` | 3 | 代码审查 |
| 6 | 静态检查（不运行 Gradle） | `git diff --check` 等 | 5 | 命令输出 |

并行策略：1 先完成；2/3 可并行；4 依赖全部；5/6 最后。按操作者 2026-11-30 指示，本轮不执行任何 Gradle 构建/编译/单测。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-01 快速出现 | 真机长网页快速滑动 | 16dp×44dp 浅灰滑块出现且位置跟随 | 不出现/尺寸颜色错 |
| TC-02 | AC-02 慢滑不出现 | 慢速阅读式滑动 | 不出现 | 误出现 |
| TC-03 | AC-03 拖到底/顶 | 按住滑块拖到两端 | 页面到顶/底 | 拖不动/越界 |
| TC-04 | AC-04 自动隐藏 | 松手/停止快速滑动后等待 | 5 秒后淡出 | 常驻/提前消失 |
| TC-05 | AC-05 不拦截 | 在滑块外点击/滑动 | 网页正常响应 | 点击被吞 |
| TC-06 | AC-06 显示条件 | 短页/NTP/视频全屏/选元素/工具箱全屏 | 前四者不出现，工具箱全屏出现 | 误显示/全屏不显示 |
| TC-07 | AC-07 流畅度 | 快速滑动、拖动录屏/主观观察 | 连续跟随、无跳位、无明显掉帧 | 卡顿/跳位 |
| TC-08 | AC-08 底栏避让 | 底栏显示/自动隐藏 | 显示时停在上方，隐藏时到底部 | 压住 FAB |
| TC-09 | 策略/脚本单测 | `BrowserScrollIndicatorPolicyTest`、`BrowserScrollBridgeTest` | 断言通过（本轮不执行） | 单测失败 |
| TC-10 | 回归 | 浏览器现有滚动/顶栏自动隐藏/历史恢复 | 不变 | 顶栏或恢复异常 |

本轮命令边界：按操作者要求完全不运行 Gradle，因此 TC-09 只更新测试源码、不执行；TC-01~08 仍需真机。交付时不得把“代码存在”写成“测试通过”。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 右侧 16dp 吞掉网页手势 | 页面右侧链接点不到 | 只在滑块本体消费拖动，点击不拦截 | 缩窄/改为仅拖动时启用 |
| 滑块跟随抖动 | 进度跳变 | 独立状态 + Animatable + rAF 合帧 | 缩短补间/提高采样率 |
| 拖动时与网页滚动打架 | 拖动卡顿/回弹 | 拖动期间只由滑块驱动，宿主每帧只发最新目标 | 暂停自动上报更新 |
| 页面 bridge 缺失 | 拖动仍扫描 DOM | `scrollToFractionScript` 回退到一次性扫描 | 页面加载完成后重新注入 hook |
| 视频全屏/选元素模式未隐藏 | 控件浮在视频上 | 状态条件排除 | 立即隐藏 |
| 工具箱全屏与退出按钮重叠 | 滑块压住右下角按钮 | 全屏底部预留 110dp | 调整预留值 |
| 底栏隐藏/显示时轨道跳变 | 滑块位置突然变化 | 底部避让用 160ms 动画 | 改为立即切换 |
| 低端机掉帧 | 滑动卡顿 | 30fps 采样 + 60fps 补间，父级不重组 | 降低采样率/补间时长 |

Agent 必须暂停相关实现并在聊天框集中报告：需求或范围变化；发现 Spec 冲突；出现新的红色问题；需要修改宪章；核心方案不可行。普通实现困难先定位根因并在授权范围内解决。

## 7. 完成门禁

- [ ] 所有执行步骤有实际证据，未完成项已明确；
- [ ] 所有 AC 都有对应 TC，没有用“代码存在”代替运行证据；
- [ ] 关键失败不会静默，用户能看到明确反馈；
- [ ] 自动测试、工程检查和必要人工验证已定义；
- [ ] 回退方式可执行，未破坏 Spec 非目标；
- [ ] 所有实质不确定性已在聊天框一次性暴露并确认；
- [ ] Spec 记录了本次需求复述和任务下达者的“确认”，本 Plan 没有扩大确认范围；
- [ ] 对应 Log 已建立并将在实施中持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：
  - 页面 bridge 的拖动目标改为“宿主每帧合并后直接滚动”，不再在 bridge 内再排一次 rAF，减少一帧延迟。
  - 滚动容器缓存去掉 1.2 秒定时重扫，改为首次/URL 变化/`pageshow`/`resize` 时重扫，避免重页面周期性卡顿。
  - 工具箱全屏的底部避让采用固定 `110dp`（退出按钮 48dp + 底边 54dp + 8dp 间隙），不是动态测量。
- 原因与影响：避免双重帧排队导致拖动滞后；去掉定时重扫避免复杂页面周期性卡顿；全屏退出按钮位置由现有布局固定，固定值足够且实现简单。
- 是否影响 Spec/AC：否；AC-07/AC-08 的连续跟随与避让目标不变。
- 验证状态：按操作者 2026-11-30 指示，本轮完全不运行 Gradle；无编译、单测、APK 或真机证据。
- 最终提交：未提交；无本轮 APK。上一轮 `巡页2.6.9-beta.apk`（code 311）不包含 R2 修改。
