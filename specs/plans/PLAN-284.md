# PLAN-284：下载实时速度与文件大小显示实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-284 |
| 对应 Spec | [`../features/SPEC-284.md`] |
| 状态 | Ready |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区含未提交 SPEC-272~281 改动） |
| 对应 Log | [`../logs/LOG-284.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`BrowserDownloadRepository.fileLoop`（`:333-383`）计算速度；`hlsLoop`（`:466-546`）没有速度；`BrowserDownloadStore.write/read` 不保存 `speedBps`；每次更新 `store.all()` 重建列表导致速度清零。
- 可复用能力：`BrowserDownloadItem.speedLabel`、`progressPercent`、`formatBytes`（Repository 私有）、`LazyColumn key=id`。
- 当前缺口：列表无大小文字；HLS 无速度；速度被持久化层丢弃；多下载条目可能重排。
- 已验证命令：`adb devices -l` 无设备；未运行 Gradle。
- 未验证：真机速度平滑度、HLS 分片内更新观感。

## 3. 方案与边界

开工授权继承自 SPEC-284 的 2026-11-30 “确认”；无红色问题；不改设置 UI/通知。

采用方案：速度只保留在内存 `_items`，持久化时清零；新增 `updateLive(id, snap)` 原位更新，避免 `store.all()` 重建顺序；文件循环和 HLS 分片循环共用 `SpeedSampler`（500ms 窗口）；新增 `formatDownloadBytes` 纯函数与 `sizeLabel`；下载行在进度条右侧显示大小；HLS 的 total 估算加 `≈`。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `BrowserDownloadModels.kt` | 大小格式化、speed/size label | 字段/持久化格式 |
| `BrowserDownloadRepository.kt` | 内存局部更新、HLS 速度、采样 | 下载 URL/头/文件 |
| `BrowserDownloadsScreen.kt` | 进度条右侧大小 | 设置/搜索/多选/按钮 |
| 新增测试 | 格式化/采样/顺序 | 现有测试 |

关键合同：

- `speedBps` 永不写入 JSON；`Store.write` 前清零。
- `updateLive` 只替换同 id 元素，保持索引。
- 速度窗口 500ms；断流可回 0。
- `formatDownloadBytes(-1)` 返回空；0 返回 `0 B`。
- HLS total 由分片平均估算，UI 前缀 `≈`。
- 完成时以实际文件长度覆盖 total。

明确不做：下载设置 UI、通知、并发、限速、文件格式。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | 格式化/标签纯函数 + 单测 | Models/Test | 无 | 单测 |
| 2 | 速度采样器 + 单测 | Repository/Test | 1 | 单测 |
| 3 | 直链/HLS 内存局部更新 | Repository | 2 | 编译 |
| 4 | 列表显示大小 | Screen | 1 | 编译 |
| 5 | 回归与构建 | 全模块 | 1-4 | 单测、assembleAlohaDebug |

并行策略：1 后 2/4 可并行；3 依赖 2。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-09 | `testAlohaDebugUnitTest --tests "*Download*"` | 边界格式化通过 | 测试失败不交付 |
| TC-02 | AC-01/02/05 | 单测采样 + 人工 | 速度更新、暂停清零 | 记录未验证 |
| TC-03 | AC-03/04 | 人工 | 大小/≈ 显示 | 仅显示已下 |
| TC-04 | AC-06/07 | 单测原位更新 + 代码审查 | 顺序稳定、不落盘 | 回退 updateLive |

人工需真机；无设备时 AC-01~08 真机部分标未验证。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 状态流更新过快 | 列表卡顿 | 500ms 采样/局部更新 | 降频 |
| HLS 估算误导 | 用户看到精确假值 | `≈` 前缀 | 隐藏总长 |
| 持久化竞态 | 暂停后回跳 | pauseFlags 守卫 | 恢复 refresh 路径 |

出现需求变化/红色问题/方案不可行时暂停上报。

## 7. 完成门禁

- [ ] 步骤有证据；未完成项明确；
- [ ] AC 有 TC；
- [ ] 失败不静默；
- [ ] 测试/人工验证已定义；
- [ ] 回退可执行；
- [ ] 不确定性已确认；
- [ ] Spec 已记录确认；
- [ ] Log 已建立并持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：HLS 速度更新放进分片读循环（不止分片边界）；速度完全不再落盘。
- 原因与影响：满足“实时”观感并避免冷启动过期速度；未改设置/通知。
- 是否影响 Spec/AC：不影响，细化 AC-02/AC-07。
- 最终提交：未提交；Aloha debug `巡页2.7.0-beta.apk`（code 312）已构建。
