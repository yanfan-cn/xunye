# SPEC-293：平板标签页无转场与 1.0.8 双 release

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-293 |
| 状态 | In Progress（工程完成；真机待验） |
| 负责人 | AO |
| 目标阶段 | release 1.0.8 |
| 需求依据 | 2026-12-01 聊天需求与确认；SPEC-292 |
| 对应 Plan | [`../plans/PLAN-293.md`](../plans/PLAN-293.md) |
| 最后更新 | 2026-12-01 |

## 2. 开工前需求确认

- 已调查事实：SPEC-292 的标签页布局位移仍被操作者判定很卡；`version-release.properties` 当前为 `1.0.8 / code 9`；Aloha 与 systemWv 共用 release 版本，必须在同一次 Gradle 调用中构建，否则第二个包会变成 1.0.9。
- 疑问处理：已确认标签页改回原无过渡动画；构建 Aloha 1.0.8 与 systemWv 1.0.8。
- Agent 最终复述：2026-12-01 聊天框“标签页改回无动画 + 双 release 1.0.8”。
- 任务下达者确认：2026-12-01 明确要求“改成原来没有过渡动画，或者其他方案？然后构建 release aloha 1.0.8和systemwv 1.0.8”。
- 确认后需求变化：无。

### 红色问题判定

- 是否涉及产品定位/范围、核心用户行为、技术架构、数据安全隐私、外部影响成本或验收承诺：否。
- 判定理由：仅移除平板标签页转场并构建既有 release 变体；不改产品边界、数据或发布渠道。
- 上级决策包：无
- 上级批准转述：无

## 3. 为什么做

平板标签页即使改成布局位移，移动整页缩略图网格仍然卡；原无过渡动画最稳。需要同时产出 Aloha 与 systemWv 的 1.0.8 release。

## 4. 本次范围

要实现：

- 平板标签页进入/退出恢复为原行为：直接显示/消失，无淡入淡出、无位移、无离屏层。
- 构建 Aloha release 1.0.8（code 9）。
- 构建 systemWv release 1.0.8（code 9）。
- 使用本机 debug.keystore 签名，`apksigner verify` 通过。

明确不做：

- 不改标签页数据、缩略图、排序。
- 不改手机标签页已有侧滑。
- 不改 release 版本号规则或签名方案。
- 不构建 debug、不构建 noR8、不发布 GitHub。

## 5. 用户如何使用

1. 平板打开/关闭标签页：立即切换，不再有整页滑动或淡入淡出。
2. 安装 `巡页1.0.8.apk`：Aloha 正式版 1.0.8。
3. 安装 `巡页1.0.8-systemwv.apk`：无 Aloha 正式版 1.0.8。

## 6. 产品规则

- 平板标签页不得使用整页 fade/scale/offset 转场。
- Aloha 与 systemWv 必须同为 versionName 1.0.8 / versionCode 9。
- Aloha 包名 `com.xunye.app`；systemWv versionName 带 `-systemwv` 后缀（数字版本 1.0.8）。
- 签名与既往 release 一致：本机 debug.keystore，证书 SHA-256 以 `8D3FB4...2673` 开头。
- 构建后 `version-release.properties` 进位到 1.0.9 / code 10。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 数据/状态 |
| --- | --- | --- |
| 平板开标签页 | 立即出现 | 无动画 |
| 平板关标签页 | 立即消失 | 无动画 |
| Aloha 1.0.8 | 正式版 | code 9 |
| systemWv 1.0.8 | 正式版 | code 9，versionName 带 -systemwv |
| 构建后版本文件 | 下一版 1.0.9 / 10 | 自动进位 |

## 8. 验收标准

- [ ] AC-01：平板标签页无过渡动画，直接切换。
- [ ] AC-02：`assembleAlohaRelease assembleSystemWvRelease` 同次构建成功。
- [ ] AC-03：Aloha 产物为 1.0.8 / code 9，包名 `com.xunye.app`。
- [ ] AC-04：systemWv 产物为 1.0.8 / code 9，versionName 带 `-systemwv`。
- [ ] AC-05：两包 `apksigner verify` 通过，证书与既往 release 一致。
- [ ] AC-06：构建后 release 版本文件为 1.0.9 / code 10。

## 9. 对话确认结果

- 2026-12-01：操作者要求标签页改回无过渡动画，并构建 Aloha/systemWv 1.0.8。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 所有实质不确定性已经在聊天框一次性暴露并确认；
- [x] Agent 已完整复述需求，任务下达者已针对该次复述确认；
- [x] 确认后无需求变化；
- [x] 已完成六类红色问题检查，无红色问题；
- [x] 没有把 Mock、静态 UI 或代码存在当作完成；
- [x] Spec 与宪章及引用的 `docs/` 没有冲突。
