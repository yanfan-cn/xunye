# PLAN-278：启动闪退与超长粘贴闪退实施计划

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-278 |
| 对应 Spec | [`../features/SPEC-278.md`](../features/SPEC-278.md) |
| 状态 | In Progress（实现完成；2026-11-29 补修两处 P1，Aloha debug 已构建；真机未验证） |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `50fb022`（feat: land SPEC-270–271 and release 1.0.7）+ 工作区含 SPEC-270–277 未提交改动 |
| 对应 Log | [`../logs/LOG-278.md`](../logs/LOG-278.md) |
| 最后更新 | 2026-11-29 |

## 2. 现状与证据

- 当前入口（冷启恢复）：
  - `app/src/main/java/io/legado/app/browser/engine/BrowserTabManager.kt:48-81` — `init()` 读 `BrowserTabPersist.load`，命中 http 网址时 `BrowserTabWebStateStore.load` → `queueRestoreState` + `queueEagerLoad`。
  - `app/src/main/java/io/legado/app/browser/engine/BrowserSessionHolder.kt:177-198` — `attachTo` 新建宿主后先 `restoreNavigationState(bundle)`，失败才 `loadUrl`。
  - `app/src/aloha/java/io/legado/app/browser/engine/AwContentsHostView.kt:411-421` — `saveState(bundle)` / `restoreState(state)`。
  - `app/src/systemWv/java/io/legado/app/browser/engine/AwContentsHostView.kt:302-314` — `WebView.saveState` / `restoreState`。
- 当前入口（写盘）：
  - `BrowserSessionHolder.kt:346-366` — `parkSlot` / `persistNavState` 在主线程同步写。
  - `BrowserSessionHolder.kt:84-100` — `pauseActiveForAppBackground`（Activity ON_PAUSE）同步写。
  - `BrowserTabWebStateStore.kt:26-46` — `Parcel.marshall()` 后 `file.writeBytes(bytes)`：**非原子、无上限、无版本、无校验**。
- 可复用能力：
  - `BrowserTabWebStateStore.kt:74-77` `clear()`、`:68-72` `remove()` — 已有按 tab 清理原语，熔断路径直接复用。
  - `BrowserChromePrefs.kt:100-103` — `restoreSessionOnLaunch` 读写点，自动停用直接复用。
  - `BrowserClipboardUrl.kt:17,32` — 已有「纯函数 + 长度守卫 + JVM 可测」写法，本次沿用同一形态。
  - `app/src/test/java/io/legado/app/browser/engine/*Test.kt` — 纯 JVM 单测（`resolveBrowserNavigationInput` 已在 `BrowserHttpsFallbackTest.kt:45` 附近被同样方式处理）。
- 当前缺口：
  1. 恢复失败（含 native 层不可捕获的 abort）后没有任何删除/熔断路径 → 每次冷启重放同一份坏数据（对应用户「退出后再也进不去」）。
  2. 恢复数据格式无自描述信息，内核版本升级或文件半写后仍会被交给 `restoreState`。
  3. 落盘非原子，ON_PAUSE 期间被强杀可写出半截文件整份覆盖可用数据。
  4. 输入与持久化文本无上限：`resolveBrowserNavigationInput`（`BrowserSearchEngines.kt:77-89`）不限长，`updateActiveOmniboxLabel`（`BrowserTabManager.kt:291-300`）原样写入 SharedPreferences，`BrowserTabPersist.save`（`:15-34`）原样落 JSON。
- 已验证命令（开工基线）：见 §5 TC-01 记录；本地 `./gradlew --offline -Pksp.incremental=false --no-configuration-cache :app:compileAlohaDebugKotlin`（仓库根 `D:\cursor\Xunye` 是 Gradle 根，`:app` 指向 `upstream/Xunye/app`）。
- 未验证：真机 AC-01/02/03（本机无 Android 设备）；小米 15 / 一加 Ace 3 Pro 的具体崩溃栈（无 tombstone，属推测）。
- 2026-11-29 复审补充证据：
  - 12:54 的目标单测 7 类 46 例全部通过（测试报告仍在 `app/build/reports/tests/testAlohaDebugUnitTest`）。
  - 13:00 `:app:compileSystemWvDebugKotlin` `BUILD SUCCESSFUL`（`.omniagent-tmp/systemwv.log`）。
  - 12:55 最后修改 `BrowserTabWebStateStore.kt`；此后 13:04、13:15 两次 Aloha 编译都停在 `:app:compileAlohaDebugKotlin`，没有成功记录；15:53 构建因 SDK 路径失败，15:55 最后一次构建守护进程消失、无结果。
  - 最新 APK 是 10:50 的 `巡页2.6.6-beta.apk`（code 308），早于本次修复，不能作为验收产物。
  - 复审确认两个 P1：AC-03 计数被清零且 `disableRestore` 分支被提前 return 遮蔽；`markRestoreQueued` 使用 `apply()` 异步落盘。详见 LOG-278 §8。

当前流程：

```text
App.onCreate -> BrowserTabManager.init -> 读 tabs.json + 读 <tabId>.bin
            -> queueRestoreState -> attachTo -> restoreState(内核)
                                  \-> 失败仅 loadUrl（文件不删，下次继续重放）
```

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：见 SPEC-278 §2「Agent 最终复述」。
- 任务下达者确认：2026-11-30 回复「确认」。
- 需求变化后重新确认：无（补充 bilibili/全新安装事实不改变范围）。
- 红色问题：已获上级批准（由当前操作者 2026-11-30 转述）。
- 批准方案、范围和限制：恢复口径改为「引擎/版本不匹配即降级为仅 URL 恢复」；连续 2 次启动崩溃自动关闭恢复开关；上限 8 KB / 512 字 / 512 KB；超长粘贴「拒绝 + 明确提示」；两 flavor 可编译但**不构建 App 产物**；不改变恢复开关默认值；不做静默截断；本轮不发布。
- 本 Plan 不得扩大上级批准范围。
- 2026-11-29 操作者变更（覆盖上述 ③⑤）：输入/提交上限改为 **2000 字**（草稿仍 512 字）；构建 **Aloha debug** 包；同时修复复审发现的两个 P1（AC-03 计数/分支、哨兵同步落盘）。其余限制不变：不发布、不提交、不安装、不改默认开关。

采用方案：**在持久化边界上做「自描述 + 校验 + 原子 + 熔断」四件事，而不是去猜内核缺陷。**

1. 新增纯 JVM 信封编解码 `BrowserNavStateCodec`：恢复数据落盘带 `magic + schema + 内核版本 + 保存时间 + 长度 + CRC32`；任何一项不匹配 → 判定不可用并删除文件，回落 `loadUrl`。
2. 落盘改 `tmp + fsync + rename` 原子替换；超过 512 KB 直接丢弃。
3. 新增 `BrowserLaunchGuard`：启动哨兵（`inflight`）＋ 连续崩溃计数（`streak`）＋ 阶段面包屑；`启动时发现上次 inflight 未清除` → 本次跳过页面恢复与自动加载、清空恢复数据、保留标签列表但置启动页、清空持久化的上次输入文本；`streak >= 2` → 自动关闭恢复开关。
4. 新增 `BrowserInputLimits`：输入 2000 字上限（提交拦截 + 输入框截断，均有可见提示）、持久化 label 512 字上限。

实施后流程：

```text
App.onCreate -> BrowserTabManager.init
            -> BrowserLaunchGuard.init()
                 \-> 上次 inflight=true：跳过恢复 + 清 web state + 提示（streak++，>=2 关开关）
            -> 正常：读 tabs.json（label 截断） -> 读 <tabId>.bin（信封校验/大小上限）
                 \-> 校验失败：删文件 -> 仅 loadUrl
            -> attachTo -> restoreState -> BrowserLaunchGuard.markRestoreAttempted()
                                          \-> 5s 后仍存活：清 inflight、streak=0
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `browser/engine/BrowserNavStateCodec.kt`（新增） | 纯 JVM 信封编解码 + 校验 | 不依赖 Android，便于单测 |
| `browser/engine/BrowserInputLimits.kt`（新增） | 2000 / 512 / 512 KB 常量与 clamp 纯函数 | 不改 `BrowserClipboardUrl` 的 2048 剪贴板判链接语义 |
| `browser/engine/BrowserLaunchGuard.kt`（新增） | 哨兵、streak、阶段面包屑、一次性提示标记；纯逻辑放在 `BrowserLaunchGuardCore` | 不改 `BrowserChromePrefs` 现有键 |
| `browser/engine/BrowserTabWebStateStore.kt` | 用 codec 封装；原子写；大小上限；引擎版本；非法即删 | `save/load/remove/clear/init` 外签名不变 |
| `browser/engine/BrowserTabPersist.kt` | 写入/读取时截断 label 到 512 字、url 超过 2000 字则丢弃 | JSON 键名与结构不变（向后兼容） |
| `browser/engine/BrowserTabManager.kt` | `init` 接入熔断；`updateActiveOmniboxLabel` / `openUrlInActive` 标签截断 | 标签增删、park、NTP 语义不变 |
| `browser/engine/BrowserSessionHolder.kt` | 恢复失败删持久化数据；恢复尝试后通知 guard | 会话池、park、pause/resume 语义不变 |
| `browser/engine/BrowserSearchEngines.kt` | `resolveBrowserNavigationInput` 超长直接返回 `""` | 搜索/主机判定规则不变 |
| `ui/browser/BrowserSessionScreen.kt` | 提交前拦截 + 提示；两个地址栏输入框截断 + 提示 | 焦点全选、剪贴板候选、建议列表行为不变 |
| `ui/browser/BrowserNtpScreen.kt` | 提交前拦截 + 提示 | NTP 布局与新闻流不变 |
| `res/values*/strings_x_browser_b.xml`（en/zh/zh-rTW/zh-rHK） | 新增 3 条提示文案 | 现有 `x_browser_b_*` 键不变 |
| `app/src/test/java/io/legado/app/browser/engine/`（新增 3 个测试） | codec / limits / launch guard 纯 JVM 用例 | 现有测试不改 |

关键合同：

- **恢复数据文件格式（`.bin`）**：`magic:I=0x58595753("XYWS") | schema:B=1 | engineLen:B | engine:UTF-8 | savedAt:J | bodyLen:I | crc32(body):I | body:bytes`。`body` 为 `Bundle` 的 `Parcel.marshall()` 字节。`bodyLen > 512 KB`、任一段越界、CRC 不符、schema≠1、`engine` ≠ 当前 WebView/Aloha 版本 → 返回 `null` 并删除文件。总文件长度上限 `512 KB + 1 KB 头` 作为读修复保护。
- **哨兵键（新 prefs `browsesth_browser_launch_guard`）**：`restore_inflight:Boolean`、`restore_crash_streak:Int`、`last_stage:String`、`skip_notice_pending:Boolean`。语义：`init()` 读取后立即把 `inflight` 置 false；若本次排队了恢复则重新置 true；恢复尝试成功后 5 s 主线程延时清除 `inflight` 并把 `streak` 归零。
- **状态与生命周期**：`inflight` 只在「本次进程真的准备重放恢复」时置 true；崩溃/被强杀时残留 → 下次启动判定异常。`streak` 只在 `inflight` 残留时 +1，正常存活后归零。
- **接口与错误**：所有校验失败都走「删文件 + 返回 null + `Log.w`」，不抛异常给 UI；用户侧只看到一次 Toast，不出现错误弹窗。
- **安全与隐私**：面包屑只存阶段字符串与计数；不记录 URL、标题、输入文本；`Log` 不打印 restore 内容。
- **兼容与回退**：旧格式 `.bin`（无 magic）一律判为不可用并删除 → 老用户首次启动降级为「仅 URL 恢复」，符合批准口径。回退方式：删除三个新文件、还原 4 处调用点即可回到 1.0.7 行为；prefs 新增键可留在本机无副作用。

明确不做：

- 不迁移旧格式 `.bin`（不写转换器）。
- 不把落盘搬离主线程（理由见 §6 风险 R3：搬线程会引入同进程「读在写前完成」的竞态，首个版本用原子替换已消除截断风险，代价与现状一致）。
- 不重构 `BrowserSessionHolder` 的会话池、不改 `restoreState` 之外的 WebView 生命周期。
- 不改 `BrowserClipboardUrl`、不做剪贴板内容持久化。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 新增 `BrowserInputLimits`（常量 + clamp 纯函数） | `browser/engine` | 无 | `BrowserInputLimitsTest` PASS |
| 2 | 新增 `BrowserNavStateCodec`（信封编解码 + 校验） | `browser/engine` | 步骤 1（上限常量） | `BrowserNavStateCodecTest` PASS |
| 3 | 新增 `BrowserLaunchGuard` + `BrowserLaunchGuardCore` | `browser/engine` | 无 | `BrowserLaunchGuardTest` PASS |
| 4 | `BrowserTabWebStateStore` 改用 codec + 原子写 + 引擎版本 + 上限 | `browser/engine` | 步骤 1、2 | 编译 + codec 用例覆盖 |
| 5 | `BrowserTabPersist` 读写截断；`BrowserTabManager.updateActiveOmniboxLabel/openUrlInActive` 截断 | `browser/engine` | 步骤 1 | 编译 + 单测回归 |
| 6 | `BrowserTabManager.init` 接入熔断（跳过/清状态/提示/停用开关） | `browser/engine` | 步骤 3、4、5 | 编译 + 代码走查证据（Log 记录） |
| 7 | `BrowserSessionHolder` 恢复失败删文件 + 恢复尝试通知 guard | `browser/engine` | 步骤 3、4 | 编译 |
| 8 | `resolveBrowserNavigationInput` 超长返回空 | `browser/engine` | 步骤 1 | `BrowserInputLimitsTest` PASS |
| 9 | UI 提交拦截与输入截断提示（session + NTP）+ 4 语言文案 | `ui/browser`、`res` | 步骤 1、8 | 编译 + `i18n_scan.py` PASS |
| 10 | 编译验证（Aloha + systemWv）+ 单元测试 | 全工程 | 步骤 1–9 | 命令输出记录 |
| 11 | 哨兵/阶段/提示改为同步 `commit()`，避免 native abort 丢失 | `BrowserLaunchGuard.kt` | 步骤 3 | 代码走查 + 单测回归 |
| 12 | 修正 AC-03：跳过启动保留计数、恢复成功才清零；`disableRestore` 判断前移 | `BrowserLaunchGuard.kt`、`BrowserTabManager.kt`、`BrowserLaunchGuardCoreTest.kt` | 步骤 11 | 序列单测 + 代码走查 |
| 13 | 输入上限 8192 → 2000（草稿保持 512） | `BrowserInputLimits.kt`、文档 | 步骤 1 | 单测边界改为 2000 |
| 14 | 构建 Aloha debug APK 并记录产物 | 全工程 | 步骤 10–13 | `:app:assembleAlohaDebug` BUILD SUCCESSFUL + APK 信息 |

并行策略：步骤 1、2、3 相互独立可并行；4–7 必须串行（同一批文件）；9 依赖 1 与 8；11–13 在 10 前完成；14 最后执行。2026-11-29 操作者明确要求构建 Aloha debug，故本轮执行 `assembleAlohaDebug`。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | 基线可编译（开工前） | `./gradlew --offline -Pksp.incremental=false --no-configuration-cache :app:compileAlohaDebugKotlin` | BUILD SUCCESSFUL | N/A（工程侧） |
| TC-02 | AC-09 | 同上命令（改动后） | BUILD SUCCESSFUL | N/A |
| TC-03 | AC-09 | `:app:compileSystemWvDebugKotlin` | BUILD SUCCESSFUL | N/A |
| TC-04 | AC-04/05 | `:app:testAlohaDebugUnitTest --tests "*BrowserNavStateCodecTest"` | 全部用例 PASS（含 CRC 篡改、截断、版本不符、超限拒绝） | 不适用（工程侧，失败即视为数据会进内核） |
| TC-05 | AC-06/07 | `:app:testAlohaDebugUnitTest --tests "*BrowserInputLimitsTest"` | 2000/512 边界、超长超时返回空 | 超长输入被拒绝并提示 |
| TC-06 | AC-02/03/08 | `:app:testAlohaDebugUnitTest --tests "*BrowserLaunchGuardCoreTest"` | `decide()` 覆盖无残留/一次残留/跳过启动保留计数/两次恢复崩溃关闭 | 一次异常后仍可进 App，两次恢复崩溃后关闭开关 |
| TC-07 | AC-01/02/03 真机 | 人工：设备 A 开 bilibili → 强杀 → 重启（AC-01）；用 `adb shell am force-stop` 前置构造哨兵残留场景（AC-02/03） | 真机可进 App、提示一次、第三次恢复正常 | **未验证**：本机无设备，只出包不安装 |
| TC-08 | 回归 | `:app:testAlohaDebugUnitTest --tests "*BrowserTabManagerTest" --tests "*BrowserOmniboxLabelTest" --tests "*BrowserHttpsFallbackTest"` | 原有用例 PASS | 标签/搜索行为不变 |
| TC-09 | 文档一致性 | `python tools/i18n_scan.py --paths ui/browser` | 无新增硬编码中文 | N/A |
| TC-10 | AC-03 补强 | `:app:testAlohaDebugUnitTest --tests "*BrowserLaunchGuardCoreTest"` | 四步序列 `(true,0)→1`、`(false,1)→1`、`(true,1)→2/disable`、`markSurvived→0` 通过 | 两次恢复尝试崩溃后自动关闭 |
| TC-11 | AC-09/10 | `.\gradlew.bat --offline :app:assembleAlohaDebug` | BUILD SUCCESSFUL，产出 APK | 构建失败则记录错误，不伪造通过 |
| TC-12 | AC-10 | 检查 APK 路径、`aapt dump badging` 版本/包名、文件大小、SHA-256 | 与 `version.properties` / `applicationId` 一致 | 不适用（交付证据） |

最低覆盖：正常流程（TC-04 往返编解码）、最重要失败（CRC/版本/超限/残留哨兵/两次恢复崩溃）、受影响回归（TC-08）、交付产物（TC-11/12）。真机验证本轮不可执行，按宪章 8.1 记为「未验证」。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| R1 熔断误判（把正常退出当成崩溃，导致一次丢恢复） | 用户反馈「重启后没恢复上次页面」 | 哨兵只在真正排队恢复时置位、存活 5 s 后清除；跳过只影响一次 | 调大/取消延时清除，或把 `skip` 降级为仅跳过 `restoreState` |
| R2 内核版本号取不到（`WebViewPackage` 为 null） | 日志 `engine=<unknown>` | 取不到时退化为 flavor 标识串，仍保持「同机同版本」可比性；不因此禁用恢复 | 把 engine 字段改为可选（旧行为） |
| R3 主线程落盘耗时 | ANR / 明显卡顿 | 启动关键 prefs 改为 `commit()`，字段极少、只在启动/恢复路径写一次；与原 `apply()` 相比多一次同步小写 | 若真机明显卡顿，再评估把恢复数据落盘搬离主线程（需新 Spec） |
| R4 旧格式 `.bin` 被删除导致老用户首次启动丢前进后退 | 用户反馈「历史没了」 | 属批准口径（降级为 URL 恢复）；标签与 URL 保留 | 保留文件、仅跳过 restoreState |
| R5 输入截断影响正常长网址 | 正常 >2000 字网址打不开 | 2000 字对常见网址足够；超长时提示明确，不静默 | 调高 `MAX_SUBMIT_CHARS` |
| R6 编译环境不完整 | Gradle 报 SDK/依赖缺失 | 先确认 `ANDROID_HOME` / `local.properties`；失败即记录为环境阻塞并如实上报 | 不修改构建脚本；只记录阻塞 |
| R7 KSP 跨盘 / 构建守护进程挂起 | `this and base files have different roots` 或构建长时间无输出 | 用 `GRADLE_USER_HOME=D:\cursor\.gradle-home` 与工程同盘；先确认无残留 daemon；`--offline`；失败保留日志 | 不改构建脚本；记录环境阻塞并交付编译验证结果 |
| R8 2000 字上限偏紧 | 用户反馈某些长网址/长查询打不开 | 上限仍是普通网址的数倍；提示明确；可后续单独调整 | 调高常量并补测试 |

Agent 必须暂停相关实现并在聊天框集中报告：需求或范围变化；发现 Spec 冲突；出现新的红色问题；需要修改宪章；核心方案不可行。需求变化必须重新复述并取得“确认”；红色问题还必须取得上级批准。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确（真机 AC 记为未验证）；
- [x] 所有 AC 都有对应 TC，没有用「代码存在」代替运行证据；
- [x] 关键失败不会静默，用户能看到明确反馈（Toast 文案 3 条）；
- [x] 自动测试、工程检查和必要人工验证已定义；
- [x] 回退方式可执行，未破坏 Spec 非目标；
- [x] 所有实质不确定性已在聊天框一次性暴露并确认；
- [x] Spec 记录了本次需求复述和任务下达者的「确认」，本 Plan 没有扩大确认范围；
- [x] 对应 Log 已建立并将在实施中持续更新；
- [x] TC-11/TC-12 已执行：Aloha debug `BUILD SUCCESSFUL`，APK 元数据与 SHA-256 已记录在 LOG-278 §8。

## 8. 实际偏差（实施后回填）

- 与计划不同：
  1. 步骤 8 的「`resolveBrowserNavigationInput` 超长返回空」与步骤 9 的 UI 拦截在首轮实现中漏做，回填时补齐（NTP `submit()` 也加了拒绝提示）。
  2. 计划未写、实施中修正的行为：`BrowserTabManager.init` 单次崩溃必须**保留标签列表**并置启动页（与 Spec §7 一致），不是清空标签。
  3. 计划未写、实施中修正的行为：原子写失败分支不得删除既有可用快照，只删 tmp。
  4. 新增第 4 个单测 `BrowserNavigationInputLimitTest`（覆盖解析层长度兜底）。
  5. 编译验证以 `-x ksp*` 执行：本机 `:app:kspAlohaDebugKotlin` 报 `this and base files have different roots`（Glide KSP 处理器跨盘扫描），属既有环境问题。
  6. 2026-11-29 复审发现 AC-03 计数清零 + `disableRestore` 分支被提前 return 遮蔽、哨兵用 `apply()` 异步落盘；按操作者确认补修（见 LOG-278 §8）。
  7. 2026-11-29 按操作者要求把输入上限从 8192 改为 2000（草稿仍 512），并补出 Aloha debug 包；原 Plan「本轮不执行 assemble」被明确覆盖。
  8. 首次构建因 `-Pksp.incremental=false` 被 PowerShell 传参后解析成任务 `.incremental=false` 失败；去掉该参数后成功。失败构建仍触发版本预递增，最终 `version.properties` 为 2.6.9/code 311，APK 为 2.6.8/code 310。
  9. 本次用 `GRADLE_USER_HOME=D:\cursor\.gradle-home`（同盘）全量执行 KSP，`different roots` 未再出现；此前 `-x ksp*` 的绕行不再需要。
- 原因与影响：见 LOG-278 §5/§8；AC-03 的口径已按批准改为「两次恢复尝试崩溃（中间允许一次跳过启动）」；AC-01/02/03 仍为真机未验证。
- 是否影响 Spec/AC：影响 AC-03 表述与 AC-06/07 上限数值，已同步 SPEC-278；新增 AC-10 构建产物验收。
- 最终提交：未提交（工作区改动，待操作者决定）
