# PLAN-296：继续浏览弹窗与启动恢复默认关闭实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-296 |
| 对应 Spec | [`../features/SPEC-296.md`](../features/SPEC-296.md) |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `4d229ee`（工作区含 SPEC-294/295 未提交改动） |
| 对应 Log | [`../logs/LOG-296.md`](../logs/LOG-296.md) |
| 最后更新 | 2026-12-03 |

## 2. 现状与证据

- 当前入口：
  - `BrowserChromePrefs.kt:100-103`：`restoreSessionOnLaunch` 默认 true。
  - `BrowserTabManager.kt:544-551`：恢复关闭时 `persist()` 清空标签/网页快照，不能直接复用。
  - `BrowserTabManager.kt:438-458`：`updateActiveMeta` 集中接收页面 URL/标题。
  - `BrowserNtpScreen.kt:688-793`：手机顶部三个功能键（历史/书签/标签数）；平板无这三个键。
  - `BrowserConfigScreen.kt`：恢复开关的现有 UI。
- 可复用能力：`BrowserTabManager.updateActiveMeta`、`NtpGlassIcon`/`BrowserUiTokens`、`AppText`/`Symbols.Close`、`AnimatedVisibility`。
- 当前缺口：无“上次网页”独立存储；无继续浏览弹窗；恢复默认 true。
- 已调查：页面返回主页后 `showHome=true`，但 `url/title` 保留；`updateActiveMeta` 在页面加载/标题变化时调用。
- 未验证：本轮不构建、不装机。

## 3. 方案与边界

- Agent 最终复述：[`../features/SPEC-296.md` §2]
- 任务下达者确认：2026-12-03 回复“确认”。
- 需求变化后重新确认：无
- 红色问题：无

采用方案：

1. `BrowserChromePrefs`：
   - `restoreSessionOnLaunch` 默认 false；
   - 新增 `continueBrowsingPrompt`，默认 true；
   - 两个 setter 互斥；getter 在恢复开启时返回 false；
   - 老用户已有恢复 true 保留。
2. 新增 `BrowserContinueStore`：
   - SharedPreferences 保存 `url/title/saved_at`；
   - 只接受 http/https；无痕写入即清空；
   - 进程内 `offerConsumed` 保证一次启动只申请一次。
3. `BrowserTabManager`：
   - `updateActiveMeta` 记录当前非无痕网页；
   - 切到无痕标签 / 新建无痕 / 设置无痕 / 打开无痕 URL 时清空记录。
4. `BrowserNtpScreen`：
   - 条件满足时申请一次 offer，显示 `ContinueBrowsingBanner`；
   - `AnimatedVisibility` 淡入+轻微下移，退出反向；
   - 5 秒自动关闭；X 关闭；文案点击 `onOpenUrl(url,false,title)`；
   - 手机顶部偏移 `NtpTopBarHeight+24dp`，平板 `8dp+ControlMedium+24dp`；右对齐。
5. 设置页新增开关，四语文案。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `browser/engine/BrowserChromePrefs.kt` | 默认值、互斥、新键 | 其它偏好 |
| 新 `browser/engine/BrowserContinueStore.kt` | 上次网页存储 | 不存无痕页 |
| `browser/engine/BrowserTabManager.kt` | 记录/清除钩子 | 标签恢复逻辑 |
| `ui/browser/BrowserNtpScreen.kt` | 弹窗与动画 | 三个功能键布局 |
| `ui/config/browserConfig/BrowserConfigScreen.kt` | 两个互斥开关 | 其它设置 |
| `res/values*/strings_x_settings.xml` | 四语开关文案 | 旧恢复文案 |
| 新 `ui/browser/BrowserContinueBrowsingBanner.kt` | 弹窗组件 | — |

关键合同：

- 输入：`BrowserContinueStore.record(url,title,incognito)`。
- 输出：`LastPage(url,title)` 或 null。
- 生命周期：进程内只 offer 一次；关闭/点击/超时都消耗本次机会。
- 错误：无有效 URL、无痕、恢复开启时返回 null。
- 安全：只存本机；不写日志内容；无痕清除。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 偏好默认值与互斥 | `BrowserChromePrefs.kt` | 无 | 编译 |
| 2 | 上次网页存储 | `BrowserContinueStore.kt` | 无 | 编译 |
| 3 | 记录/清除钩子 | `BrowserTabManager.kt` | 步骤 2 | 编译 |
| 4 | 弹窗组件 | `BrowserContinueBrowsingBanner.kt` | 无 | 编译 |
| 5 | 主页接入与设置页 | `BrowserNtpScreen.kt`、`BrowserConfigScreen.kt` | 步骤 1-4 | 编译 |
| 6 | 四语文案 | `strings_x_settings.xml` | 无 | `i18n_keys.py` |

并行策略：1/2/4 可并行；3 依赖 2；5 依赖全部；6 与 1 可并行。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-08 编译 | `.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache "-Pksp.incremental=false"` | BUILD SUCCESSFUL | 编译错误 |
| TC-02 | AC-08 四语 | `python tools\i18n_keys.py --files strings_x_settings.xml` | 四语 key 对齐 | 缺 key |
| TC-03 | AC-01～07 | 真机安装 debug 包 | 按 Spec 场景 | **本轮不执行** |

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 老用户设置被覆盖 | 升级后恢复被关 | getter/setter 保留显式 true | 改回默认值/迁移 |
| 弹窗重复打扰 | 回主页又弹 | 进程内 offer 一次 | 去掉自动 offer |
| 无痕页被记录 | 无痕退出后仍弹 | 写无痕即清空；切无痕清除 | 清空 store |
| 位置与三键重叠 | 弹窗盖住图标 | 手机 54dp+24dp；平板顶栏高度+24dp | 调偏移 |
| 动画掉帧 | 进出卡顿 | 只 fade+轻位移，不用整页离屏层 | 降级为 fade |

停止条件：编译失败无法在范围内修复；发现 Spec 冲突；需要改恢复格式/内核。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确；
- [x] 所有 AC 都有对应 TC；真机项明确未执行；
- [x] 关键失败不会静默，用户能看到明确反馈；
- [x] 自动测试、工程检查和必要人工验证已定义；
- [x] 回退方式可执行，未破坏 Spec 非目标；
- [x] 所有实质不确定性已在聊天框暴露并确认；
- [x] Spec 记录了复述与“确认”，本 Plan 没有扩大范围；
- [x] 对应 Log 已建立并持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：无功能偏差；按操作者要求未构建 APK、未装机、未验收。
- 原因与影响：AC-01～AC-07 仍需真机验证；AC-08 仅完成编译与四语 key 检查。
- 是否影响 Spec/AC：否；真机项保持未验证。
- 最终提交：未提交（本轮未要求 commit/push）。
