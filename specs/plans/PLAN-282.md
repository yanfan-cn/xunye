# PLAN-282：标签页新建策略、锁定与网页空白兜底实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-282 |
| 对应 Spec | [`../features/SPEC-282.md`] |
| 状态 | Ready |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区含未提交 SPEC-272~281 改动） |
| 对应 Log | [`../logs/LOG-282.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`BrowserTabManager.openUrlInActive`（`BrowserTabManager.kt:130-187`）覆盖活动标签；`openNewTab`（`:189-209`）已有完整新建语义。
- 可复用能力：`BrowserTab` 数据类、`BrowserTabPersist` JSON 字段、`SwipeToDismissBox`、`Symbols.Lock`、`BrowserSessionHolder.activeHostFor`。
- 当前缺口：无“用户主动打开”策略；无锁定字段；`closeAll()`（`:277-279`）无条件重置；`BrowserTabsScreen` 卡片只有 `clickable` 与 X；刷新直接 `hostRef?.reload()`（`BrowserSessionScreen.kt:1530/1743/1830`）；`AwContentsHostView` 重挂后无重绘请求。
- 已验证命令：`adb devices -l` 无设备；未运行 Gradle。
- 未验证：空白页自动重载的真实站点命中率、平板标签条操作手感。

## 3. 方案与边界

开工授权继承自 Spec：2026-11-30 操作者回复“确认”；无红色问题；不扩大范围。

采用方案：新增 `BrowserTabManager.openUserUrl()` 作为“用户主动打开”唯一入口，纯函数 `shouldOpenUserUrlInNewTab()` 判定；锁定字段随 `BrowserTabPersist` 保存；`closeAll(keepLocked=true)` 跳过锁定；刷新/空白重载使用通用活动宿主回退；`AwContentsHostView` 在 attach/resume 后 `postInvalidateOnAnimation()`；页面完成后注入一次空白探测 JS，命中时由会话层同 URL 只重载一次。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `BrowserTabManager.kt` | 新入口、锁定 toggle、closeAll 过滤 | 普通 `openUrlInActive` 语义、内部链接 |
| `BrowserTabPersist.kt` | `locked` 字段读写 | 现有字段/上限 |
| `BrowserTabsScreen.kt` | 长按 toggle、锁头、全锁提示 | 点击切换、X、滑动关闭 |
| 各用户打开入口 | 改用 `openUserUrl` | 关于/AI/分享/网页内链接 |
| `BrowserSessionScreen.kt` | 宿主回退、刷新、空白探测/重载 | 历史/翻译/广告/滚动 |
| `AwContentsHostView.kt`（两 flavor） | attach/resume 后重绘 | 加载/绘制路径 |
| 测试 | 纯函数与 Manager 测试 | 现有测试 |

关键合同：

- 输入：`openUserUrl(url, incognito, omniboxLabel)`；`shouldOpenUserUrlInNewTab(tabs, activeId)`。
- 输出：新标签 id 或复用当前标签。
- 锁定：`locked=false` 默认；旧 JSON 无字段按 false。
- 空白探测：只对 http(s)、非错误页、非 `about:blank`；每 URL 只重载一次。
- 安全：不新增权限/网络；JS 只读 `location.href`、body 文本长度、媒体节点，不上传。

明确不做：不改标签条、缩略图、切换动画；不改下载/阅读/净视。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 新入口与纯函数 | BrowserTabManager | 无 | 单测 |
| 2 | 锁定字段/持久化/closeAll | Manager、Persist | 1 | 单测 |
| 3 | 标签 UI 长按/锁头/提示 | BrowserTabsScreen、字符串 | 2 | 编译 + 人工 |
| 4 | 替换用户打开入口 | Home/Ntp/Bookmarks/MainNav/Tablet | 1 | 编译 + 单测 |
| 5 | 刷新宿主回退与重绘 | Session、Host 两 flavor | 无 | 编译 |
| 6 | 空白探测与一次重载 | Session、Client | 5 | 单测/编译 |
| 7 | 回归与构建 | 全模块 | 1-6 | 单测、assembleAlohaDebug |

并行策略：1/2 串行；5 可与 1 并行；3/4 依赖 1/2；6 依赖 5。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-01/02/03/11 | `testAlohaDebugUnitTest --tests "*BrowserTabManagerTest"` | 新建/复用/无痕断言通过 | 测试失败，不交付 |
| TC-02 | AC-05~08 | 同上 + 人工 | 锁头/关闭全部/持久化 | 短提示或标签保留 |
| TC-03 | AC-09 | 代码审查 + 编译 | 刷新不再静默 | 无变化则记录 |
| TC-04 | AC-10 | 单测/人工 | 同 URL 只重载一次 | 保持页面不循环 |
| TC-05 | 回归 | `compileAlohaDebugKotlin` + 人工 | 既有入口不跳变 | 记录未验证 |

人工：需真机；当前无设备，AC-01~11 的真机部分标未验证。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 新标签泛滥 | 每次搜索多一个空白标签 | 唯一空白主页复用 | 回退入口替换 |
| 锁状态丢失 | 重启后锁头消失 | Persist 字段 + 单测 | 保留旧 JSON 兼容 |
| 空白误重载 | 正常空壳页被刷新 | 只重试一次/排除非 http | 关闭探测注入 |
| hostRef 回退错宿主 | 刷新到其他标签 | 同 sessionKey 校验 | 恢复裸 hostRef |

出现需求变化/红色问题/方案不可行时暂停并上报。

## 7. 完成门禁

- [ ] 所有步骤有证据；未完成项明确；
- [ ] AC 有 TC；
- [ ] 失败不静默；
- [ ] 自动测试/人工验证已定义；
- [ ] 回退可执行；
- [ ] 不确定性已确认；
- [ ] Spec 已记录确认；
- [ ] Log 已建立并持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：全锁提示集中在 `BrowserTabManager`（appContext 存在时 Toast），而不是各 UI 调用点；`closeAll` 改为返回 Boolean。
- 原因与影响：覆盖顶栏/底栏/计数菜单等所有关闭入口；现有调用点可忽略返回值，无行为破坏。
- 是否影响 Spec/AC：不影响，补足 AC-06 的全锁提示。
- 最终提交：未提交；Aloha debug `巡页2.7.0-beta.apk`（code 312）已构建。
