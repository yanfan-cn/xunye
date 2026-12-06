# SPEC-297：嗅探视频播放失败的请求头修复与诊断

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-297 |
| 状态 | In Progress（debug 已构建；真机待验） |
| 负责人 | AO |
| 目标阶段 | 下一 debug（2.7.6-beta） |
| 需求依据 | 2026-12-03 聊天需求与确认；adb 现场日志；SPEC-132/217/225 |
| 对应 Plan | [`../plans/PLAN-297.md`](../plans/PLAN-297.md) |
| 最后更新 | 2026-12-03 |

## 2. 开工前需求确认

- 已调查事实：
  - 当前网页嗅探到的直链 MP4 为 `cs15.vps-vids.com/...mp4?...`，ExoPlayer 报 `UnrecognizedInputFormatException` / `NoDeclaredBrand`。
  - PC curl、设备 curl、设备 App UID 的 Java `HttpURLConnection` 均能拿到 `206 video/mp4`，开头为 `ftyp isom...`；ffprobe 可识别 H.264/AAC、时长 1147 秒。
  - 不带 `Referer` 请求同一 URL 时，服务器返回 `403 text/html`；带 `Referer` 才返回 MP4。说明服务端按请求头返回不同内容。
  - `BrowserVideoMedia` 会把 WebView 拦截到的整组请求头传给 ExoPlayer，仅过滤 `User-Agent`；`Range`、`Accept-Encoding` 等单次请求头也被带入。
  - `BrowserVideoPlayDiag.peekOnFailure` 用 `readText()` 读整个响应体，遇到 126 MB 视频会 8 秒超时，无法记录状态码/类型/开头字节。
- 疑问处理：已确认按“诊断 + 过滤请求级头”的方向开 Spec/Plan 继续。
- Agent 最终复述：上一条消息中的两点方案（记录播放器实际响应；过滤 `Range` 等请求头并保留 Referer/Origin/Cookie/UA）。
- 任务下达者确认：2026-12-03 回复“按这个方向开一个 SPEC/PLAN 继续”。
- 确认后需求变化：无。

### 红色问题判定

- 是否涉及产品定位/范围、核心用户行为、技术架构、数据安全隐私、外部影响成本或验收承诺：否。
- 判定理由：只调整播放器请求头与诊断日志；不改变内容来源、不绕过站点鉴权、不新增数据上传。
- 上级决策包：无。
- 上级批准转述：无。

## 3. 为什么做

同一视频直链在 curl / Java 探测里是有效 MP4，但在 App 播放器里被当成不可识别流，说明播放器实际请求与探测请求不一致。最可疑的是把浏览器媒体请求的 `Range`/`Accept-Encoding` 等单次头转发给 ExoPlayer，或必要的 `Referer`/`Origin` 未真正生效。需要既修正请求头，也补上能证明“实际响应是什么”的诊断，避免下次继续盲猜。

## 4. 本次范围

要实现：

- 播放器请求只继承必要头：`Referer`、`Origin`、`Cookie`、`User-Agent`、`Authorization` 等站点鉴权/来源头；过滤 `Range`、`Accept-Encoding`、`Host`、`Connection`、`Content-Length`、`Transfer-Encoding`、`If-*`、`Sec-*` 等请求级头。
- 继续由 `DefaultHttpDataSource` 自行生成 `Range`/`Accept-Encoding`，并适当放宽连接/读取超时。
- 诊断日志记录播放器构建时的头名称、失败时 HTTP 状态码、Content-Type、Content-Length 和前 16 字节；只读前 1 KB，不再读完整视频。
- 增加单元测试，断言 `Range`/`Accept-Encoding` 被过滤、`Referer`/`Origin`/`Cookie` 保留。
- 构建 debug 包供操作者复测（如操作者不要求则只编译）。

明确不做：

- 不硬编码该站点 URL、不绕过站点登录/付费/防盗链策略。
- 不更换 ExoPlayer/Media3 版本，不改播放器 UI。
- 不改 HLS/DASH 的站点规则。
- 不记录视频正文、完整 URL 参数或 Cookie 值到日志。

## 5. 用户如何使用

1. 在问题网页点嗅探到的视频 → 原生播放器打开。
2. 正常情况下视频开始播放，不再显示“播放失败”。
3. 若仍失败，`Diag225` 会记录实际 HTTP 状态码/类型/开头字节，便于继续定位。

## 6. 产品规则

- 传给 ExoPlayer 的请求头不得包含浏览器单次请求的 `Range`/`Accept-Encoding` 等；这些由播放器数据源自行设置。
- 必须保留站点播放所需的 `Referer`/`Origin`/`Cookie`/`User-Agent`/`Authorization`。
- 诊断只在失败路径触发；只读最多 1 KB 响应体；日志不写正文和完整查询参数。
- 不因修复请求头而改变已能播放的站点行为；HLS/DASH/MP4 分支保持原样。
- 任何失败必须有明确用户提示（现有“播放失败”保留）。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 数据/状态如何处理 |
| --- | --- | --- |
| 直链 MP4 正常 | 正常播放 | Range 由播放器生成 |
| 站点要求 Referer | 正常播放 | 保留 Referer/Origin |
| 站点要求 Cookie | 正常播放 | 保留 Cookie |
| 服务器 403/HTML | 播放失败（现状） | 诊断记录 403/类型/开头字节 |
| HLS/DASH | 行为不变 | 仅过滤请求头 |
| 响应很慢 | 允许更长超时 | 连接/读取超时放宽 |
| 诊断读取 | 只读 1 KB | 不下载完整视频 |

## 8. 验收标准

- [ ] AC-01：问题网页嗅探视频可以正常播放，不再报 `UnrecognizedInputFormatException`（真机）。
- [ ] AC-02：`Diag225` 在失败时记录 HTTP 状态码、Content-Type、Content-Length、前 16 字节，且不再因读完整视频超时。
- [ ] AC-03：单测断言 `Range`/`Accept-Encoding` 被过滤，`Referer`/`Origin`/`Cookie` 保留。
- [ ] AC-04：HLS/DASH/MP4 的构建分支不变；编译通过。
- [ ] AC-05：构建 debug 包（如需要）并给出路径/版本/哈希。

## 9. 对话确认结果

- 2026-12-03：Agent 提出“诊断实际响应 + 过滤请求级头”方案；任务下达者回复“按这个方向开一个 SPEC/PLAN 继续”。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 所有实质不确定性已经在聊天框一次性暴露并确认；
- [x] Agent 已完整复述需求，任务下达者已针对该次复述回复“继续”；
- [x] 确认后无需求变化；
- [x] 已完成六类红色问题检查，无红色问题；
- [x] 没有把 Mock、静态 UI 或代码存在当作完成；
- [x] Spec 与宪章及引用的 `docs/` 没有冲突。
