# PLAN-298：云盘下载 403 修复与下载列表文案收敛

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-298 |
| 对应 Spec | [`../features/SPEC-298.md`](../features/SPEC-298.md) |
| 状态 | In Progress |
| 执行人 | AO |
| 工作分支 | `main` |
| 基线提交 | `4d229ee`（工作区含 SPEC-294～297 未提交改动） |
| 对应 Log | [`../logs/LOG-298.md`](../logs/LOG-298.md) |
| 最后更新 | 2026-12-03 |

## 2. 现状与证据

- `BrowserSessionScreen.kt:1181-1201`：`enqueueTriggeredDownload` 只传 url/UA/contentDisposition/mime，未传 `referer`。
- `BrowserDownloadHelper.kt:47-100`：已支持 `referer` 参数并写入下载项 `requestReferer`。
- `BrowserDownloadRepository.kt:272-310`：下载/续传使用 `item.requestReferer`；`applyRequestHeaders` 会设置 Referer。
- `BrowserDownloadsScreen.kt:477-563`：
  - RUNNING → `x_browser_d_downloading_speed`（含“下载中”），并显示 `sizeLabel`；
  - COMPLETED → “已完成” + 另一行大小。
- curl 实测：同一 `d0.cldisk.com/download/...` 无 Referer 403，带详情页 Referer 200 octet-stream。
- 未验证：App 内修复后的下载；本轮不构建/不验收。

## 3. 方案与边界

- Agent 最终复述：[`../features/SPEC-298.md` §4/§6]
- 任务下达者确认：2026-12-03 回复“确认”。
- 需求变化后重新确认：无。
- 红色问题：无。

采用方案：

1. `enqueueTriggeredDownload` 取当前页面 URL（`clientRef.lastUrl`，回退地址栏文本）作为 `referer` 传给下载器。
2. `DownloadRow` 文案：
   - RUNNING：`statusLabel = item.speedLabel`；`showInlineSize = false`；
   - COMPLETED + FILE：`statusLabel = item.sizeLabel`，不再显示第二行大小；
   - COMPLETED + PAGE：保留“页面已保存”+ 现有大小；
   - PAUSED/QUEUED/FAILED 不变。
3. 不改下载仓库的请求/持久化逻辑（已支持 Referer）。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `ui/browser/BrowserSessionScreen.kt` | 页面下载补 Referer | 下载触发/提示 |
| `ui/browser/BrowserDownloadsScreen.kt` | 运行中/完成文案 | 进度条、按钮、选择模式 |
| `BrowserDownloadHelper/Repository` | 不改 | Referer 持久化/重试 |
| 版本/构建 | 不构建 | release 不动 |

关键合同：

- 输入：当前页面 URL；缺失时为空，不伪造。
- 输出：`BrowserDownloadItem.requestReferer`。
- 状态：RUNNING 只显示速度；COMPLETED FILE 只显示大小。
- 安全：不打印完整 URL 查询/文件内容；不改站点鉴权。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 页面触发下载补 Referer | `BrowserSessionScreen.kt` | 无 | 编译 |
| 2 | 列表运行中只显示速度 | `BrowserDownloadsScreen.kt` | 无 | 编译 |
| 3 | 完成文件只显示大小 | `BrowserDownloadsScreen.kt` | 步骤 2 | 编译 |
| 4 | 编译检查 | Gradle | 1-3 | BUILD SUCCESSFUL |

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-06 编译 | `.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache "-Pksp.incremental=false"` | BUILD SUCCESSFUL | 编译错误 |
| TC-02 | AC-01 云盘下载 | 真机点下载 | 不再 403，开始下载 | **本轮不执行** |
| TC-03 | AC-03/04 | 真机看列表 | 只速度/只大小 | **本轮不执行** |
| TC-04 | AC-02 | 暂停/续传 | 正常继续 | **本轮不执行** |

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| Referer 不是页面 URL | 仍 403 | 使用 clientRef.lastUrl；真机确认 | 从下载项清除 Referer |
| 某些站点不允许带 Referer | 原本可下变 403 | 仅补页面 URL，不改变无 Referer 场景 | 移除该字段 |
| 完成大小为空 | 完成行空白 | 保留“已完成”兜底 | 回退文案 |
| 误伤 PAGE 快照 | 页面保存显示异常 | PAGE 分支保持原样 | 回退 UI |

停止条件：编译失败无法修复；需要改站点规则/下载格式；出现新的红色问题。

## 7. 完成门禁

- [x] 所有执行步骤有实际证据，未完成项已明确；
- [x] 所有 AC 都有对应 TC；真机项标注未执行；
- [x] 关键失败不会静默；
- [x] 回退方式可执行；
- [x] 实质不确定性已暴露；
- [x] Spec 记录了复述与“确认”；
- [x] 对应 Log 已建立。

## 8. 实际偏差（实施后回填）

- 与计划不同：无功能偏差；按操作者要求未构建 APK、未装机、未验收。
- 原因与影响：AC-01～05 仍需真机验证；AC-06 编译已完成。
- 是否影响 Spec/AC：否；真机项保持未验证。
- 最终提交：未提交（本轮未要求 commit/push）。
