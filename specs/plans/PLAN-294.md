# PLAN-294：无痕崩溃修复与「无痕浏览标签页」验证时机实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-294 |
| 对应 Spec | [`../features/SPEC-294.md`](../features/SPEC-294.md) |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `4d229ee`（`git status` 干净） |
| 对应 Log | [`../logs/LOG-294.md`](../logs/LOG-294.md) |
| 最后更新 | 2026-12-03 |

## 2. 现状与证据

- 当前入口：
  - `upstream/Xunye/app/src/aloha/java/io/legado/app/browser/engine/BrowserIncognitoRuntime.kt:12-29`：无痕使用 `AwBrowserContextStore.getNamedContext("browsesth_incognito", true)`；普通使用 `AwBrowserContext.getDefault()`。
  - `.../AwContentsHostView.kt:94-203`：每次 `attach()` 先 `destroyContents()`，再按 `incognito` 取 context 并 `AwContents(...)`。
  - `.../BrowserSessionHolder.kt:120-244`：切标签时旧 host 被 `park` 保留；`warm()`（437-446）首帧后额外创建默认 profile WebView。
  - `.../MainActivity.kt:347-354`：首帧后无条件调用 `BrowserSessionHolder.warm(applicationContext)`。
  - `.../ui/browser/BrowserTabsScreen.kt:108-140`：`showIncognito` 初始取当前活动标签是否无痕，分段切换直接改状态。
- 可复用能力：
  - `PrivateAccessGateway`（`domain/gateway/PrivateAccessGateway.kt`）已有 `verifyPassword(target)` / `revoke(target)` / `settings` / `state`。
  - `BiometricUnlockLauncher.launch(...)`（`help/security/BiometricUnlockLauncher.kt:69`）已封装指纹/人脸与密码回退。
  - `AppAlertDialog`、`AppTextField`、`PrivateLockedPage` 等现成组件。
- 当前缺口：
  - 没有“无痕标签页”验证时机设置项；`PrivateUnlockTarget` 没有无痕目标。
  - 无痕与普通 profile 并存导致原生崩溃（2026-12-03 adb 日志，`SIGTRAP` @ `AwContentsJni.init`）。
- 已验证命令：
  - `adb logcat -b all` 抓到 3 次 `SIGTRAP`；tombstone 栈包含 `BrowserSessionHolder.warm` 与 `AlohaBrowserCompose` 两条创建路径。
  - `adb shell run-as ... cat shared_prefs/browsesth_browser_tabs.xml` 确认活动标签为无痕。
- 未验证：新代码的真机表现、指纹路径、构建产物；本轮按操作者要求不构建、不装机。

当前流程：

```text
用户开无痕 → 新 AwContents(命名context) ─┐
普通页仍存活 / 启动 warm 建默认context ───┴→ Chromium 原生 CHECK → SIGTRAP
```

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：[`../features/SPEC-294.md` §2]
- 任务下达者确认：2026-12-03 回复“确认。整个验收先不用做，先不构建app。”
- 需求变化后重新确认：无（仅追加不构建/不验收）
- 红色问题：已获批准（隐私边界）
- 批准方案、范围和限制：方案 A（无痕改用默认 profile）；仅限无痕隔离降级；不含换内核/独立进程/发布/本轮验收。
- 本 Plan 不得扩大上级批准范围。

采用方案：**A —— 无痕统一使用默认 `AwBrowserContext`**。这样同进程始终只有一个 profile，直接消除“第二套 profile 创建 WebView”的原生崩溃；代价是底层缓存/Cookie/站点存储与普通模式共享，已由操作者确认。验证时机复用现有私密解锁基础设施，新增一个解锁目标与一个设置字段，不另建并行验证体系。

实施后流程：

```text
标签页点「无痕」
  → 开关关闭 / 无密码 / 已获准 → 直接 showIncognito=true
  → 需要验证 → BiometricPrompt 或密码弹窗
        ├─ 成功 → verifyPassword(target=IncognitoTabs) → showIncognito=true
        └─ 取消/失败 → 留在常规分段

无痕 WebView 创建
  → BrowserIncognitoRuntime.browserContext(true) = AwBrowserContext.getDefault()
  → 不再产生第二套 profile
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `aloha/.../BrowserIncognitoRuntime.kt` | 无痕返回默认 context；保留私有 Cookie 激活与遗留命名 context 清理 | `activateCookieJar`、`clearIncognitoData` 对外签名 |
| `domain/model/settings/PrivateAccessSettings.kt` | 新增 `verifyOnIncognitoTabs` 默认 false | 现有字段与位置构造兼容 |
| `data/local/preferences/LocalPreferences.kt` | 新增偏好键 | 现有键值 |
| `data/repository/PrivateAccessRepository.kt` | 读写新设置；新增无痕目标授权状态、验证、撤销、锁定清理 | 现有书籍/分组授权语义 |
| `domain/model/PrivateAccess.kt` | 新增 `PrivateUnlockTarget.IncognitoTabs` 与 `isIncognitoTabsGranted()` | 书籍/分组判定 |
| `ui/config/privateConfig/*` | 新增 Intent、ViewModel 分支、设置开关 | 现有验证时机三项 |
| `res/values*/strings.xml` | 新增开关标题/说明与无痕验证标题/说明 | 现有文案 |
| `ui/browser/BrowserTabsScreen.kt` + 新组件 | 分段切换前验证、初始分段、离开撤销 | 标签数据、缩略图、布局 |
| 设备（非仓库） | 备份 prefs，移除卡住的无痕标签，活动标签切回常规 | 书签/历史/设置等其它数据 |

关键合同：

- 输入与输出：`PrivateAccessSettings.verifyOnIncognitoTabs: Boolean`，默认 `false`；偏好键 `private_verify_on_incognito_tabs`。
- 状态与生命周期：`PrivateAccessState.isIncognitoTabsGranted` 只存进程内存；`EveryTime` 下离开标签页撤销；`lock()`/`onAppBackground()` 一并清理。
- 接口与错误：`verifyPassword(password, IncognitoTabs)` 返回布尔；密码错误与生物失败不得放行。
- 安全与隐私：无本地密码或总开关关闭时不拦；不新增日志输出标签内容；无痕不再创建命名 context。
- 兼容与回退：旧偏好缺省为 false；如方案 A 需回退，恢复 `getNamedContext` 即可回到旧行为（但会重新暴露崩溃）。

明确不做：

- 不构建 APK、不装机、不跑真机 AC。
- 不改主页/菜单的无痕入口。
- 不改 Aloha 内核或 systemWv 实现。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 0 | 设备恢复：备份并移除卡住的无痕标签，活动标签切回常规 | 设备 prefs | 操作者已授权 | 启动 App 不再闪退；备份文件保留 |
| 1 | 无痕改用默认 context，崩溃路径消失 | `BrowserIncognitoRuntime.kt` | 无 | 代码审查 + 编译 |
| 2 | 设置字段/偏好键/读写链路完成 | `PrivateAccessSettings`、`LocalPreferences`、`PrivateAccessRepository` | 步骤 1 | 单测断言设置持久化 |
| 3 | 新增无痕解锁目标与状态授予/撤销 | `PrivateAccess.kt`、`PrivateAccessRepository.kt` | 步骤 2 | 单测断言 granted/revoke |
| 4 | 设置页新增开关与四语文案 | `PrivateConfig*`、`strings.xml` | 步骤 2 | 编译 + 资源检查 |
| 5 | 标签页分段验证与初始分段处理 | `BrowserTabsScreen.kt`、新 `IncognitoTabsVerifyDialog` | 步骤 3、4 | 编译 |
| 6 | 目标单测与编译检查 | `:app` | 全部 | 命令结果写入 Log |

并行策略：步骤 1 与步骤 2～4 可并行；步骤 5 依赖 2～4；不构建 APK。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-08 编译 | `.\gradlew.bat :app:compileAlohaDebugKotlin` | BUILD SUCCESSFUL | 编译错误，停止交付 |
| TC-02 | AC-04/05/06 设置与验证逻辑 | `.\gradlew.bat :app:testAlohaDebugUnitTest --tests "*PrivateConfigViewModelTest"` | 新增用例通过 | 测试失败，停止交付 |
| TC-03 | AC-06 无痕授权状态 | 新增纯单测 `PrivateIncognitoTabsAccessTest` | 每次验证/进程解锁/锁定清理断言通过 | 测试失败，停止交付 |
| TC-04 | AC-01/02/03/05 | 真机操作 + adb logcat | 无 SIGTRAP；验证弹窗行为正确 | **本轮不执行（操作者要求）** |

人工验证本轮明确未做；不得用编译通过代替 AC-01/02/03/05/07。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 方案 A 隐私降级被误解为完全隔离 | 文案或汇报出现“完全隔离” | 文案只写“验证后查看”；Log 明确共享范围 | 恢复命名 context（会重新崩溃） |
| 无痕与普通 Cookie 实际共享 | 真机登录态串号 | 已由操作者确认接受；后续可另立 Spec 做独立进程 | 回退方案 A |
| 验证可被其它入口绕过 | 主页/菜单直接进无痕 | 按确认只拦标签页；Log 标注限制 | 后续扩展入口 |
| 初始分段因设置流晚到而短暂显示无痕 | 打开标签页瞬间闪现无痕列表 | 用 `LaunchedEffect` 校正 + 未获准强制常规 | 调整初始值计算 |
| 设备 prefs 改坏 | App 启动异常 | 先备份；仅改活动 id 与移除无痕项 | 还原备份文件 |

停止条件：编译失败且无法在范围内修复；发现 Spec 冲突；出现新的红色问题；设备数据无法安全恢复。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确；
- [x] 所有 AC 都有对应 TC；真机项明确标注本轮不执行；
- [x] 关键失败不会静默，用户能看到明确反馈；
- [x] 自动测试、工程检查和必要人工验证已定义；
- [x] 回退方式可执行，未破坏 Spec 非目标；
- [x] 所有实质不确定性已在聊天框一次性暴露并确认；
- [x] Spec 记录了本次需求复述和任务下达者的“确认”，本 Plan 没有扩大确认范围；
- [x] 对应 Log 已建立并将在实施中持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：
  1. 增加根 `gradle/libs.versions.toml` 的 5 个缺失库/3 个版本补项（`mlkit-*`、`media3-exoplayer-hls/dash`、`exomedia`），否则 app 构建脚本无法编译；
  2. 编译命令需加 `-Pksp.incremental=false` 规避既有 KSP 根路径错误；
  3. 按操作者要求未构建 APK、未装机、未跑真机 AC。
- 原因与影响：前两项是仓库既有构建前置问题，不修无法得到编译证据；补项只恢复 `upstream/Xunye/gradle/libs.versions.toml` 已有的库。第三项只影响验收，不影响代码范围。
- 是否影响 Spec/AC：否；AC-01/02/03/05/07 仍标记未验证。
- 最终提交：未提交（本轮未要求 commit/push）。
