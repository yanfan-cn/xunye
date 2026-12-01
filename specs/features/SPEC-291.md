# SPEC-291：修复 PDF 漫画页没有 Fetcher 导致无法显示

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-291 |
| 状态 | In Progress（工程完成；真机待验） |
| 负责人 | AO |
| 目标阶段 | 2.7.4-beta 修复 |
| 需求依据 | 2026-12-01 聊天 PDF 排查与确认；SPEC-174/186 |
| 对应 Plan | [`../plans/PLAN-291.md`](../plans/PLAN-291.md) |
| 最后更新 | 2026-12-01 |

## 2. 开工前需求确认

- 已调查事实：`PdfMangaPages` 把本地 PDF 页地址写成 `pdf-page://N`；`CoverInterceptor` 已放行该 scheme；`CoverFetcher.fetch()` 有 PDF 渲染分支；但 `CoverFetcher.Factory.create()` 只接受 `http/https/data`，`pdf-page` 直接返回 null。Coil 的 `StringMapper` 会先把 `pdf-page://N` 转成 `coil3.Uri`，因此工厂必然拒绝，PDF 分支是死代码。
- 疑问处理：已确认按最小补丁修复，仅编译与目标单测，不构建 APK。
- Agent 最终复述：2026-12-01 聊天框“结论/建议的最小修改”两段。
- 任务下达者确认：2026-12-01 回复“可以编译，先不用构建”。
- 确认后需求变化：无。

### 红色问题判定

- 是否涉及产品定位/范围、核心用户行为、技术架构、数据安全隐私、外部影响成本或验收承诺：否。
- 判定理由：仅让已有 PDF 渲染分支可达，并补缺失参数时的明确错误；不改变 PDF/漫画数据结构。
- 上级决策包：无
- 上级批准转述：无

## 3. 为什么做

本地 PDF 能进入漫画阅读器、章节和页数正常，但每一页图片请求都被 Coil 工厂拒绝，表现为空白/“重试本章失败页面”。已有 PDF 渲染代码从未真正执行。

## 4. 本次范围

要实现：

- `CoverFetcher.Factory` 接受 `pdf-page` scheme，让 `CoverFetcher.fetch()` 的 PDF 分支可达。
- PDF 页请求缺少 `Manga`/`MangaBookUrl` 时抛出明确 `IOException`，不得继续按 HTTP/URL 处理。
- 增加 scheme 纯函数单测，覆盖 `pdf-page` 与原有 http/https/data。

明确不做：

- 不改 `PdfFile` 的 PDF 渲染尺寸/封面逻辑。
- 不增加非 seekable content URI 的复制回退（作为后续风险记录）。
- 不构建 APK、不构建 systemWv。

## 5. 用户如何使用

1. 从书架/详情打开本地 PDF：进入漫画阅读器。
2. 翻页时每页由 `PdfFile` 渲染成图片显示，不再出现每页加载失败。
3. 若 PDF 文件本身无法打开，仍显示原有错误，并保留 `PDF open failed` 日志。

## 6. 产品规则

- `pdf-page://N` 必须由 `CoverFetcher` 处理，不得落到 Coil 默认网络/文件 fetcher。
- 只有同时具备漫画标记与所属书籍时才渲染 PDF 页；缺参数必须报错而不是静默尝试网络。
- 不改变 PDF 页地址格式、章节结构、进度折算。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 数据/状态 |
| --- | --- | --- |
| 正常 PDF 页 | 漫画页图片 | `PdfFile.getImage` 渲染 |
| 缺 Manga 标记 | 明确错误，不发网络请求 | 抛 IOException |
| 缺 MangaBookUrl | 明确错误 | 抛 IOException |
| PDF 文件打不开 | 原有 content_empty/错误 | `PDF open failed` 日志 |
| 非 PDF 请求 | 原有 http/https/data 行为 | 不变 |

## 8. 验收标准

- [ ] AC-01：`CoverFetcher.Factory` 对 `pdf-page` 返回可处理，不再为 null。
- [ ] AC-02：PDF 页请求带齐 extras 时走 `PdfFile.getImage` 并返回图片字节。
- [ ] AC-03：缺 `Manga` 或 `MangaBookUrl` 时抛明确错误，不发起 HTTP 请求。
- [ ] AC-04：http/https/data 原有行为不变。
- [ ] AC-05：新增 scheme 单测通过；`:app:compileAlohaDebugKotlin` 通过。
- [ ] AC-06：不构建 APK。

## 9. 对话确认结果

- 2026-12-01：Agent 给出 PDF 页工厂拒绝 `pdf-page` 的根因与最小补丁；任务下达者回复“可以编译，先不用构建”。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 所有实质不确定性已经在聊天框一次性暴露并确认；
- [x] Agent 已完整复述需求，任务下达者已针对该次复述确认；
- [x] 确认后无需求变化；
- [x] 已完成六类红色问题检查，无红色问题；
- [x] 没有把 Mock、静态 UI 或代码存在当作完成；
- [x] Spec 与宪章及引用的 `docs/` 没有冲突。
