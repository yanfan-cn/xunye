# PLAN-297：嗅探视频播放失败的请求头修复与诊断实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-297 |
| 对应 Spec | [`../features/SPEC-297.md`](../features/SPEC-297.md) |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `4d229ee`（工作区含 SPEC-294～296 未提交改动） |
| 对应 Log | [`../logs/LOG-297.md`](../logs/LOG-297.md) |
| 最后更新 | 2026-12-03 |

## 2. 现状与证据

- `BrowserVideoMedia.kt:32-47`：`enriched` 头过滤只去 `User-Agent`，其余全部作为 `DefaultHttpDataSource` 默认请求头。
- `BrowserVideoOffer.kt`：offer.headers 来自 `BrowserAwContentsClient.shouldInterceptRequest` 的 `request.requestHeaders`，包含浏览器单次媒体请求头。
- `BrowserVideoPlayDiag.kt:46-85`：失败探针用 `readText()` 读完整响应体；126 MB MP4 会 8 秒超时，只留下 `InterruptedIOException: timeout`。
- 2026-12-03 现场：直链有效（206/video/mp4/ftyp），ExoPlayer 报 `NoDeclaredBrand`；不带 Referer 时服务器 403 text/html。
- 未验证：过滤后能否播放；需要真机复测。

## 3. 方案与边界

- Agent 最终复述：[`../features/SPEC-297.md` §2]
- 任务下达者确认：2026-12-03 回复“按这个方向开一个 SPEC/PLAN 继续”。
- 需求变化后重新确认：无。
- 红色问题：无。

采用方案：

1. `BrowserVideoMedia.sanitizeRequestHeaders`：保留 `Referer`、`Origin`、`Cookie`、`Authorization`、`User-Agent`、以及站点自定义 `X-*`；过滤 `Range`、`Accept-Encoding`、`Host`、`Connection`、`Content-Length`、`Transfer-Encoding`、`If-*`、`Sec-*`、`Proxy-*`、`TE`、`Trailer`、`Upgrade`。未知头保留，避免误删站点鉴权字段。
2. `buildSource` 使用清洗后的 headers 构建 `DefaultHttpDataSource`；设置连接 15s / 读取 30s；诊断记录清洗前后的头名称（不记录值）。
3. `BrowserVideoPlayDiag.peekOnFailure` 改为最多读 1 KB，记录状态码/类型/长度/前 16 字节；不读完整视频。
4. 单测覆盖清洗规则。
5. 编译、单测、构建 debug 包（供复测）。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `browser/engine/BrowserVideoMedia.kt` | 头清洗、超时、诊断头名 | HLS/DASH/MP4 分支 |
| `browser/engine/BrowserVideoPlayDiag.kt` | 1KB 二进制探针、状态/类型/字节日志 | 失败路径触发 |
| `test/.../BrowserVideoMediaHeaderTest.kt` | 新单测 | 现有测试 |
| 版本/构建 | debug 包 | release 不动 |

关键合同：

- 输入：`offer.headers`、`offer.url`、`offer.pageUrl`。
- 输出：清洗后的 `Map<String,String>`；`Referer`/`Origin`/`Cookie` 必须保留。
- 诊断：不写完整 URL 查询、不写 Cookie 值、不写响应正文。
- 回退：删除 `sanitizeRequestHeaders` 调用即恢复旧头传递。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 头清洗函数 + 单测 | `BrowserVideoMedia.kt`、新测试 | 无 | 单测通过 |
| 2 | 超时与诊断头名 | `BrowserVideoMedia.kt`、`BrowserVideoPlayDiag.kt` | 步骤 1 | 编译 |
| 3 | 1KB 响应探针 | `BrowserVideoPlayDiag.kt` | 无 | 编译 |
| 4 | 编译、单测 | Gradle | 1-3 | BUILD SUCCESSFUL |
| 5 | 构建 debug APK | Gradle | 4 | APK 路径/版本/哈希 |

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-03 | `testAlohaDebugUnitTest --tests "*BrowserVideoMediaHeaderTest"` | 断言通过 | 测试失败 |
| TC-02 | AC-04 | `compileAlohaDebugKotlin` | BUILD SUCCESSFUL | 编译错误 |
| TC-03 | AC-05 | `assembleAlohaDebug` | APK 产出 | 构建错误 |
| TC-04 | AC-01/02 | 操作者真机复测 + logcat `Diag225` | 视频播放；日志含状态/类型/字节 | 记录回传 |

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 过滤掉站点必需头 | 原本可播站点失败 | 只过滤已知请求级头，保留未知/鉴权头 | 缩小过滤名单 |
| Referer 未真正发送 | 仍 403 | 诊断记录状态码；必要时用自定义 DataSource 验证 | 手动设置 Referer |
| 诊断日志泄露 | 日志出现 Cookie/完整 URL | 只记录头名/字节，URL 截断 | 删除日志 |
| 超时放宽导致卡顿 | 长时间加载 | 15s/30s 上限 | 恢复默认 |

停止条件：编译失败无法修复；需要改 ExoPlayer 版本/站点规则；出现新的红色问题。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确；
- [x] 所有 AC 都有对应 TC；真机项标注待验；
- [x] 关键失败不会静默；
- [x] 回退方式可执行；
- [x] 实质不确定性已暴露；
- [x] Spec 记录了复述与“继续”确认；
- [x] 对应 Log 已建立。

## 8. 实际偏差（实施后回填）

- 与计划不同：无功能偏差；已编译、单测、构建 debug 包。
- 原因与影响：AC-01/02 仍需真机复测；AC-03/04/05 已完成。
- 是否影响 Spec/AC：否；真机项保持未验证。
- 最终提交：未提交（本轮未要求 commit/push）。
