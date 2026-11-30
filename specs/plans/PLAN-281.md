# PLAN-281：关于页社交入口与调试入口精简实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-281 |
| 对应 Spec | [`../features/SPEC-281.md`] |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区有未提交改动，保留不动） |
| 对应 Log | [`../logs/LOG-281.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`AboutScreen.kt:127-180` 的设置组，含贡献者、隐私、许可、免责、崩溃日志、保存日志、创建堆转储七行。
- 当前事件：`AboutContract.kt:20-29` 的 `ShowCrashLogs/SaveLog/CreateHeapDump`；`AboutViewModel.kt:49-60` 分发。
- 当前外链：`AboutEffect.OpenUrl` 由 `MainNavGraph.kt:1293-1306` 处理，走 `BrowserTabManager.openUrlInActive` 并回主页。
- 可复用能力：`SettingItem`、`SplicedColumnGroup`、`NormalCard` 等关于页组件；四语 strings 结构。
- 当前缺口：没有社交图标资源、没有外部 App 深链、没有“未安装回退网页”的提示。
- 已验证命令：只读代码；尚无本轮运行测试。
- 未验证：四个 App 的真实跳转；本机无设备。

## 3. 方案与边界

开工授权继承自 Spec：

- Agent 最终复述：[`../features/SPEC-281.md` §2]
- 任务下达者确认：2026-11-29 明确回复“确认”
- 需求变化后重新确认：无
- 红色问题：无
- 批准方案、范围和限制：无
- 本 Plan 不得扩大确认范围。

采用方案：删除关于页三行；新增 `AboutSocialLinks` 固定数据（平台、App URI、网页 URL、名称/图标资源）。关于页在标语下渲染四个圆形图标，点击发 `AboutIntent.OpenSocial(platform)`；ViewModel 发 `AboutEffect.OpenSocial`，由 `MainNavGraph` 尝试外部 `ACTION_VIEW`，失败则 toast + 用现有浏览器打开网页版并回主页。图标使用本地品牌色资源，不新增网络请求。

实施后流程：

```text
点图标 -> AboutIntent.OpenSocial -> AboutEffect.OpenSocial
      -> startActivity(appUri) 成功 -> 对应 App 个人主页
      -> ActivityNotFound/Security -> toast + 巡页打开 webUrl
```

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `ui/about/AboutSocialLinks.kt`（新增） | 四个平台固定 URI、网页 URL、文案/图标映射 | 不接收外部输入 |
| `ui/about/AboutScreen.kt` | 删三行、加四图标行 | 法务/贡献者四行不变 |
| `ui/about/AboutContract.kt` | 新增 `OpenSocial` intent/effect | 现有 intent 保留 |
| `ui/about/AboutViewModel.kt` | 分发 `OpenSocial` | 现有崩溃/日志能力保留 |
| `ui/main/MainNavGraph.kt` | 外部跳转与网页回退 | 现有 OpenUrl 行为不变 |
| `res/drawable*` | 四个品牌图标 | 其他图标不变 |
| `res/values*/strings.xml` | 四语名称、未安装提示、打开失败提示 | 其他文案不变 |
| R2 `ui/about/AboutScreen.kt` | 图标行移到四行设置项之后；padding 14/24dp | 四行设置、点击逻辑不变 |
| R2 `res/drawable-xxhdpi/ic_about_*.png` | 抖音/小红书/酷安替换为 144×144 方图 | B站现有图标不变 |

关键合同：

- 平台固定四项，顺序：`DOUYIN, XIAOHONGSHU, COOLAPK, BILIBILI`。
- App URI 硬编码，不接受用户输入拼接：
  - `snssdk1128://user/profile/MS4wLjABAAAA7GN77MEcXZP95eNhxvgaoNkweZeOufgegd_34lIC1Y6vLnb1lLaVRIuUxKq31YIy`
  - `xhsdiscover://user/68c0d554000000001900c9bf`
  - `coolmarket://u/33979031`
  - `bilibili://space/109045145`
- 网页回退：
  - `https://www.douyin.com/user/MS4wLjABAAAA7GN77MEcXZP95eNhxvgaoNkweZeOufgegd_34lIC1Y6vLnb1lLaVRIuUxKq31YIy`
  - `https://www.xiaohongshu.com/user/profile/68c0d554000000001900c9bf`
  - `https://www.coolapk.com/u/33979031`
  - `https://space.bilibili.com/109045145`
- 外部跳转使用 `Intent.ACTION_VIEW + Uri.parse(appUri) + FLAG_ACTIVITY_NEW_TASK`；捕获 `ActivityNotFoundException`、`SecurityException` 与通用异常。
- 未安装提示：`未安装%1$s，已打开网页版`；打开失败：`打开失败，请稍后重试`。
- 点击防抖：同一平台 800ms 内只处理一次。
- 图标点按区域 ≥ 44dp；`contentDescription` 使用平台名称。

明确不做：

- 不删除其他设置中的记录日志/堆转储开关；
- 不删除 `CrashReportActivity`、`CrashHandler` 等底层能力；
- 不做社交账号登录、关注、消息；
- 不使用二维码或远程图标。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 新增平台数据与 URI/网页映射 | `AboutSocialLinks.kt` | 无 | 单测通过 |
| 2 | 关于页删三行、加四图标 | `AboutScreen.kt`、图标资源 | 1 | 编译/预览 |
| 3 | 新增 intent/effect 与外部跳转/回退 | Contract、ViewModel、MainNavGraph | 1 | 单测 + 代码审查 |
| 4 | 补四语文案与无障碍 | `res/values*` | 2 | 资源编译 |
| 5 | 回归关于页法务/贡献者/其他设置 | 现有页面 | 2-4 | 代码审查 |
| 6 | 编译 Aloha debug | Gradle | 5 | `BUILD SUCCESSFUL` |
| R2-1 | 三张用户图归一化为 144×144 PNG，裁小红书水印 | `drawable-xxhdpi` | 无 | 资源编译 + 目视 |
| R2-2 | 四图标行移到四行设置项后 | `AboutScreen.kt` | R2-1 | 代码审查/预览 |
| R2-3 | 构建 Aloha debug | Gradle | R2-2 | APK |

并行策略：1 先完成；2/4 可并行；3 与 2 可并行；构建最后。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-01 删三行 | 打开关于页 | 三行不存在 | 仍有入口 |
| TC-02 | AC-02 四图标 | 打开关于页 | 顺序/尺寸/无文字正确 | 缺图标/错序 |
| TC-03 | AC-03 已安装跳转 | 真机四 App 逐一点击 | 进对应个人主页 | 打开首页/无反应 |
| TC-04 | AC-04 未安装回退 | 卸载其中一个 App 后点击 | 提示 + 巡页网页版 | 无反馈/崩溃 |
| TC-05 | AC-05 返回/连点 | 外部 App 返回；快速连点 | 仍在关于页；不叠加 | 多页面/跳走 |
| TC-06 | AC-06 回归 | 法务四行、其他设置开关 | 均正常 | 入口丢失 |
| TC-07 | 单位测试 | `AboutSocialLinksTest` | URI/URL 断言通过 | 单测失败 |
| TC-08 | AC-02/09 位置 | 打开关于页 | 图标在四行下方、标语下无图标 | 位置错 |
| TC-09 | AC-08 新素材 | 亮/暗主题查看 | 无白边/黑角/水印/字标裁切 | 素材错误 |

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| App 深链版本差异 | 打开首页或报错 | 真机四 App 验证；失败回退网页 | 改用网页 URL |
| 未安装判断误判 | 有 App 仍走网页 | 先直接 startActivity，失败才回退 | 保持网页回退 |
| 品牌图标素材争议 | 图标与官方不一致 | 使用品牌色本地资源，Log 记录来源 | 替换为用户提供素材 |
| 连点叠加 Activity | 多次进入 | 800ms 防抖 | 加 `launchMode`/标志 |
| 关于页布局拥挤 | 小屏换行 | 四图标等距、44dp | 缩小间距 |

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

- 与计划不同：保留旧 `ShowCrashLogs/SaveLog/CreateHeapDump` intent 与 ViewModel 方法，只删除关于页入口；四个图标为本地品牌色近似素材（抖音复用现有标识、小红书/酷安为品牌色文字标、B站复用现有粉色标识）。
- 原因与影响：保留底层调试能力，符合“只删关于页三行”的确认范围；图标真机观感待确认，后续可替换为用户提供素材。
- R2 偏差：2026-11-30 操作者提供抖音/酷安/小红书图片并确认水印素材授权；已用三张用户图替换，图标行移到四行设置项下方。B站保持原图。
- 是否影响 Spec/AC：不影响功能 AC；新增 AC-08/09 由 R2 覆盖。
- R2 偏差：图标改为 144×144 圆形透明 mask PNG；小红书裁掉底部水印；图标行移到四行设置项后。
- 最终提交：未提交；Aloha debug `巡页2.7.0-beta.apk`（code 312）已构建。
