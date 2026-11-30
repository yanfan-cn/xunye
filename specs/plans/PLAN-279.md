# PLAN-279：网页返回恢复滚动位置实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-279 |
| 对应 Spec | [`../features/SPEC-279.md`] |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区有未提交改动，保留不动） |
| 对应 Log | [`../logs/LOG-279.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`BrowserAwContentsClient.onPageFinished` 仅在历史导航时调用 `BrowserScrollMemory.recall(url)` 与 `host.restoreScrollY`（`BrowserSessionScreen.kt:2259-2274`）。
- 记录入口：`BrowserAwContentsClient.onConsoleMessage` 解析 `BROWSESTH_SCROLLY` 并用 `lastUrl` 记录（Aloha `BrowserAwContentsClient.kt:245-250`；systemWv `:251-255`）。
- 可复用能力：`BrowserScrollMemory` 已有按 URL、LRU 48 条的内存记录（`BrowserScrollMemory.kt:6-30`）；宿主已有 `restoreScrollY`（Aloha `AwContentsHostView.kt:391-399`；systemWv `:282-289`）。
- 当前缺口：
  1. 记录使用 `lastUrl`，跳转开始后可能已变成新页地址，记录挂错 URL；
  2. 只在滚动后 180ms 发一次位置，离开页面瞬间的最后位置可能丢失；
  3. `restoreScrollY` 只在 0/50/200ms 重试，图片晚加载时页面高度不够，位置被夹到顶部；
  4. 历史返回时浏览器自身也可能做滚动恢复，与应用层互相覆盖。
- 已验证命令：只读代码与 `git status`；尚无本轮运行测试。
- 未验证：真机历史返回、标签切换、晚加载图片页面；本机无设备。

当前流程：

```text
网页滚动 -> JS 180ms 节流 -> console BROWSESTH_SCROLLY -> 用 lastUrl 记录
返回 -> onPageStarted 标记 history -> onPageFinished -> recall -> scrollTo 三次(200ms 内)
```

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：[`../features/SPEC-279.md` §2]
- 任务下达者确认：2026-11-29 明确回复“确认”
- 需求变化后重新确认：无
- 红色问题：无
- 批准方案、范围和限制：无
- 本 Plan 不得扩大确认范围。

采用方案：新增一个纯 Kotlin `BrowserScrollBridge` 统一生成 JS 钩子、解析滚动状态、生成恢复脚本。JS 在滚动时上报“真实 `location.href` + 当前 y + 最大滚动距离 + 速度”，并在 `pagehide`/页面隐藏时补报一次；Kotlin 用真实 URL 记录。历史返回时用更耐心的恢复脚本，最多约 2.4 秒持续校正，用户触摸/滚轮/按键立即取消。

实施后流程：

```text
滚动/离开页面 -> JS 上报真实 URL+y+max -> BrowserScrollMemory 记录
返回 -> history 标记 -> onPageFinished -> recall -> 恢复脚本(可重试/可取消)
标签切回 -> AwContents 原样保留（park/reattach 不重载）
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `browser/engine/BrowserScrollBridge.kt`（新增） | JS 钩子、状态解析、恢复脚本、阈值常量 | 不新增网络/存储 |
| `browser/engine/BrowserScrollMemory.kt` | 增加忽略 fragment 的查询、记录真实 URL | 保留 LRU 语义 |
| `app/src/aloha/.../BrowserAwContentsClient.kt` | 使用新钩子、解析状态、回调 | 广告/外链/弹窗逻辑不变 |
| `app/src/systemWv/.../BrowserAwContentsClient.kt` | 与 Aloha 同步 | 同上 |
| 两个 `AwContentsHostView.kt` | `restoreScrollY` 改用统一恢复脚本 | 其他宿主能力不变 |
| `ui/browser/BrowserSessionScreen.kt` | 历史恢复调用与状态回调接线 | 导航/书签/启动恢复不变 |
| R3 `BrowserScrollBridge.restoreScript` | 每 tick 现算 max；max≤8 且 target>0 只重试不写 0；完整 2.4s 窗口；晚到复位再校正 | 用户输入取消、2.4s 上限 |
| R3 `BrowserScrollMemory` | 恢复期间拒绝同 URL 的 0 写入 | 恢复结束后 0 仍正常记录 |
| R3 `BrowserSessionScreen` | 恢复前 arm、结束后 clear | 历史/标签恢复入口不变 |

关键合同：

- JS 上报格式：`BROWSESTH_SCROLLSTATE:{y}|{max}|{velocity}|{urlEncodedHref}|{leave}`。
- `y>=0`、`max>=0`、`velocity` 为 CSS px/s 整数；`leave=1` 表示离开/隐藏补报。
- URL 使用 `encodeURIComponent`；Kotlin `URLDecoder` 解码；无效字段整条丢弃。
- 记录生命周期：进程内内存，最多 48 个 URL；进程结束清空。
- 恢复只由 history 导航触发；无记录、`y<=0`、页面不可滚动时不执行。
- 用户输入取消：`touchstart`、`wheel`、`keydown` 任一发生即停止后续校正。
- 恢复上限约 2400ms；页面最大滚动距离不足时停在底部。

明确不做：

- 不持久化滚动位置到磁盘；
- 不修改 SPEC-278 启动恢复信封/哨兵；
- 不改前进/后退历史结构；
- 不处理 iframe 内独立滚动（主文档与常见单列滚动容器优先）。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 新增 JS 桥、解析与恢复脚本，单测通过 | `BrowserScrollBridge.kt`、测试 | 无 | `BrowserScrollBridgeTest` 通过 |
| 2 | 两个 flavor 客户端改用新钩子并回调真实 URL | 两个 `BrowserAwContentsClient.kt` | 1 | 代码审查 + 编译 |
| 3 | 两个宿主 `restoreScrollY` 使用统一恢复脚本 | 两个 `AwContentsHostView.kt` | 1 | 代码审查 + 编译 |
| 4 | 历史返回接恢复；记录在滚动/离开时更新 | `BrowserSessionScreen.kt`、`BrowserScrollMemory.kt` | 2,3 | 单测 + 代码审查 |
| 5 | 回归 SPEC-073/278 相关测试 | 现有测试 | 4 | 目标单测 0 失败 |
| 6 | 编译 Aloha debug | Gradle | 5 | `BUILD SUCCESSFUL` |
| R3-1 | 恢复脚本不再用陈旧高度写 0，完整窗口重校正 | `BrowserScrollBridge.kt` | 1 | `BrowserScrollBridgeTest` |
| R3-2 | 恢复期间 0 不覆盖记忆 | `BrowserScrollMemory.kt`、Session | R3-1 | `BrowserScrollMemoryTest` |
| R3-3 | 双 flavor 复用共享脚本；仅构建 Aloha | Gradle | R3-2 | 编译 + assemble |

并行策略：步骤 1 先完成；步骤 2/3 可并行；步骤 4 依赖 1-3；构建最后执行。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-01 历史返回 | 真机长网页滚到中部→点链接→返回 | 1 秒内回到 ±80px | 回到顶部（不通过） |
| TC-02 | AC-02 晚加载 | 图片站按 TC-01 操作 | 2.5 秒内到位 | 停在偏上位置 |
| TC-03 | AC-03 用户取消 | 返回后立即滑动 | 只跟手，无回拉 | 被拉回旧位置 |
| TC-04 | AC-04 标签切换 | A 滚动→切 B→切回 A | 位置保持、不重载 | 回顶部/重载 |
| TC-05 | AC-05 页面变短 | 返回改版/短页 | 停底部、不崩 | 白屏/抖动 |
| TC-06 | 解析/恢复脚本 | `BrowserScrollBridgeTest`、`BrowserScrollMemoryTest` | 断言通过 | 单元测试失败 |
| TC-07 | 回归 | `:app:testAlohaDebugUnitTest --tests ...` | 0 失败 | 现有行为回归 |
| TC-08 | AC-08/09/10 | `BrowserScrollBridgeTest` + `BrowserScrollMemoryTest` | 无 max=0 写入、窗口内持续、guard 生效 | 单测失败 |
| TC-09 | AC-08 真机 | 长页返回后观察 3 秒 | 不再回顶 | 记录未验证（无设备） |

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| console 消息过密导致卡顿 | 快速滑动掉帧、logcat 刷屏 | 70ms 节流，只在滚动/离开上报 | 提高节流到 120ms |
| `pagehide` 补报丢失 | 返回位置仍偏上 | 保留滚动中最后一次上报；恢复时允许误差 | 改为 `onPageStarted` 前主动查询 |
| 恢复脚本与用户抢滚动 | 用户滑动后被拉回 | 触摸/滚轮/按键取消 | 缩短重试窗口 |
| 内嵌滚动容器未覆盖 | 部分站点仍回顶部 | 优先主文档；记录限制 | 后续单独 Spec |
| 两个 flavor 客户端不同步 | systemWv 编译失败 | 同一格式、同步修改 | 回退该 flavor 改动 |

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

- 与计划不同：新增 `BrowserSessionHolder.consumeReattached()`，在标签切回时按记录恢复；原计划仅依赖内核保留滚动。
- 原因与影响：确保“切标签回来”在 park/reattach 后仍满足 AC-04；未改变新开链接行为。
- 是否影响 Spec/AC：不影响，细化 AC-04 实现。
- R3 偏差：恢复脚本不再用稳定计数提前停止，而是跑满 2.4s；更直接满足“晚到复位也拉回”。增加恢复期间 0 写入 guard。
- 最终提交：未提交；Aloha debug `巡页2.7.0-beta.apk`（code 312）已构建，systemWv 未编译/未测试。
