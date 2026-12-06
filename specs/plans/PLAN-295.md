# PLAN-295：连续闪退回主页与启动 WebView 预热竞态实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-295 |
| 对应 Spec | [`../features/SPEC-295.md`](../features/SPEC-295.md) |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `4d229ee`（工作区含 SPEC-294 未提交改动） |
| 对应 Log | [`../logs/LOG-295.md`](../logs/LOG-295.md) |
| 最后更新 | 2026-12-03 |

## 2. 现状与证据

- 当前入口：
  - `upstream/Xunye/app/src/main/java/io/legado/app/ui/main/MainActivity.kt:347-354`：首帧后无条件 `BrowserSessionHolder.warm(applicationContext)`。
  - `.../BrowserSessionHolder.kt:437-446`：`warm()` 创建 `AwContentsHostView(app)`、`attach(incognito=false)`、立即 pause/destroy。
  - `.../BrowserTabManager.kt:54-132`：启动时读取持久化标签，对活动标签 `markRestoreQueued()` 并排队恢复 Bundle / eager URL。
  - `.../BrowserLaunchGuard.kt:55-81`：只读哨兵与 streak；哨兵在 `markSurvived()`（5 秒）后清零。
  - `.../BrowserTabPersist.kt:15-39`、`BrowserTabWebStateStore`：标签与导航快照持久化。
- 可复用能力：
  - `BrowserLaunchGuardCore` 纯决策表（可扩展崩溃来源）；
  - `BrowserTabPersist.clear`、`BrowserTabWebStateStore.clear`、`BrowserTabManager` 默认单主页标签；
  - `MainActivity` 已有 `consumeNotice()` toast 管线。
- 当前缺口：
  - `warm()` 与恢复 WebView 重叠初始化；
  - 崩溃计数依赖恢复哨兵，崩溃在恢复后/预热中不计；
  - 无系统退出记录读取，无法识别“连续闪退”。
- 已验证命令：SPEC-294 中 `compileAlohaDebugKotlin` 成功；本轮未跑。
- 未验证：小米 15 / 荣耀 500 Pro 的真实崩溃栈；本轮无这些设备日志。

当前流程：

```text
冷启动
  → BrowserTabManager.init() 读标签，排队 restore
  → Compose 创建恢复 WebView
  → MainActivity 首帧后 warm() 再创建 WebView
      └─ 部分骁龙 8 至尊机型：内核竞态 → 进程退出
  → 下次启动：哨兵可能已被 5s 清零 → 继续恢复坏状态 → 再次闪退
```

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：[`../features/SPEC-295.md` §2]
- 任务下达者确认：2026-12-03 回复“确认。你不用单侧，构建debug包给我测试就行。”
- 需求变化后重新确认：无
- 红色问题：无
- 批准方案、范围和限制：不适用
- 本 Plan 不得扩大确认范围。

采用方案：

1. **去掉恢复时的预热重叠**：`BrowserTabManager` 暴露本次启动是否排了恢复；`MainActivity` 仅在“没有恢复任务且本次不是异常恢复启动”时调用 `warm()`。
2. **系统退出记录作为崩溃来源**：新增 `BrowserExitHistory`，Android 11+ 读 `ActivityManager.getHistoricalProcessExitReasons`，将最近一次新退出分类为 CRASH / NORMAL / NONE / UNKNOWN；`BrowserLaunchGuardCore.decide` 增加来源参数，只有新退出早于已处理时间戳时才重复计数。
3. **两次连续崩溃回主页**：沿用 `disableRestore` 分支，清空标签与网页状态、关闭恢复、默认单主页；新增 `CRASH_HOME` 提示。异常恢复启动 5 秒后若仍存活，`markSurvived()` 清零 streak。
4. **旧系统回退**：API<30 或读取失败时沿用原哨兵。

实施后流程：

```text
冷启动
  → BrowserLaunchGuard.init():
       读系统退出记录（新退出? 崩溃/正常）
       + 旧哨兵兜底 → streak
       └ 连续 2 次 → 清标签/网页状态 + 关闭恢复 + 主页 + 提示
  → BrowserTabManager 标记 restoreQueued
  → MainActivity: restoreQueued 或异常恢复 → 不 warm
  → Compose 正常恢复页面
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| 新 `browser/engine/BrowserExitHistory.kt` | 读取/分类系统退出记录 | 不读取用户内容 |
| `browser/engine/BrowserLaunchGuard.kt` | streak 来源接系统记录；新增 suppressWarm、CRASH_HOME、存活清零 | 旧哨兵兜底 |
| `browser/engine/BrowserTabManager.kt` | 暴露 `restoreQueuedOnLaunch`；队列恢复前置位 | 标签序列化、恢复顺序 |
| `ui/main/MainActivity.kt` | 条件化 warm；处理 CRASH_HOME 提示 | 其它启动逻辑 |
| `res/values*/strings_x_browser_b.xml` | 新增 `x_browser_b_crash_home` 四语 | 旧提示保留 |
| `BrowserLaunchGuardCoreTest` | 不改（操作者本轮不要单测） | 旧断言继续成立 |

关键合同：

- 输入：`Context`、SharedPreferences 中的 streak / lastExitTs / sentinel。
- 输出：`BrowserLaunchGuardCore.Decision(skipRestore, disableRestore, crashStreak)`。
- 时间戳：只记录已处理的最近一次进程退出时间，避免同一崩溃跨启动重复计数。
- 安全隐私：不写 URL/标题/输入；日志只写阶段与计数。
- 回退：删除 `BrowserExitHistory` 调用即回到旧哨兵逻辑；`warm()` 可恢复无条件调用。

明确不做：

- 不构建 release、不推送、不新增单测。
- 不改 WebView 内核、GPU 设置、页面恢复格式。
- 不修改 SPEC-294 的无痕逻辑。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 新增系统退出记录分类 | `BrowserExitHistory.kt` | 无 | 编译 |
| 2 | 决策表接入记录 + suppressWarm + CRASH_HOME | `BrowserLaunchGuard.kt` | 步骤 1 | 编译 |
| 3 | 恢复排队标记与条件 warm | `BrowserTabManager.kt`、`MainActivity.kt` | 步骤 2 | 编译 |
| 4 | 四语提示文案 | `strings_x_browser_b.xml` | 无 | `i18n_keys.py` 通过 |
| 5 | 构建 debug APK | Gradle | 步骤 1-4 | `assembleAlohaDebug` 成功，报告路径/大小/SHA-256 |

并行策略：步骤 1 与 4 可并行；步骤 2 依赖 1；步骤 3 依赖 2；步骤 5 最后。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-06 编译/打包 | `.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache "-Pksp.incremental=false"` | BUILD SUCCESSFUL，产出 APK | 构建错误，停止交付 |
| TC-02 | AC-05 旧系统 | 代码审查 `Build.VERSION.SDK_INT < R` 分支 | 回退哨兵，无类加载崩溃 | 启动失败 |
| TC-03 | AC-01/02/03/04 | 操作者真机安装 debug 包 | 按 Spec 场景观察 | 记录现象回传 |
| TC-04 | 文案 | `python tools\i18n_keys.py --files strings_x_browser_b.xml` | 四语 key 对齐 | 缺 key |

人工验证由操作者在小米 15 / 荣耀 500 Pro 执行；本轮无法代为验证。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 系统退出记录误判正常退出为崩溃 | 正常退出后回主页 | 只统计 CRASH/CRASH_NATIVE/ANR/INIT_FAILURE；正常退出清零 | 提高阈值或回退哨兵 |
| 同一崩溃重复计数 | 一次崩溃后连续回主页 | lastExitTs 只处理新退出 | 清空 guard prefs |
| 跳过 warm 导致首次打开变慢 | 启动恢复变慢 | 预热只是优化；恢复本身会初始化 WebView | 恢复无条件 warm |
| 清空标签造成用户数据损失 | 连续崩溃后标签消失 | 只在 2 次连续崩溃后；提示可在设置重开恢复 | 用户无法自动恢复标签；需真机确认可接受 |
| 问题机型根因不是 warm | 仍闪退 | 至少两次后回主页，不再锁死 | 继续收集 tombstone |

停止条件：构建失败无法在范围内修复；发现 Spec 冲突；需要改内核/数据格式；出现新的红色问题。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确；
- [x] 所有 AC 都有对应 TC；真机项明确未验证；
- [x] 关键失败不会静默，用户能看到明确反馈；
- [x] 自动测试、工程检查和必要人工验证已定义；
- [x] 回退方式可执行，未破坏 Spec 非目标；
- [x] 所有实质不确定性已在聊天框一次性暴露并确认；
- [x] Spec 记录了本次需求复述和任务下达者的“确认”，本 Plan 没有扩大确认范围；
- [x] 对应 Log 已建立并将在实施中持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：未新增单测（操作者确认“不用单测”）；按操作者要求直接构建 debug APK。
- 原因与影响：AC-01～AC-05 只能靠操作者真机验证；构建已产出 `巡页2.7.5-beta.apk`。
- 是否影响 Spec/AC：否；AC-07 标注未验证。
- 最终提交：未提交（本轮未要求 commit/push）。
