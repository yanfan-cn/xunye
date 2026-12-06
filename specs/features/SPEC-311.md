# SPEC-311：release 版本号规则改为 0.1 递增并交付双 flavor

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-311 |
| 状态 | Ready |
| 负责人 | AO |
| 目标阶段 | 1.1 release |
| 需求依据 | 2026-12-04 操作者要求；SPEC-244 发布规则 |
| 对应 Plan | [`../plans/PLAN-311.md`](../plans/PLAN-311.md) |
| 最后更新 | 2026-12-04 |

## 2. 开工前需求确认

- 已调查事实：
  - release 版本号取自 `app/version-release.properties`，当前 `1.0.9 / code 10`；
  - 现状版本名为 `MAJOR.MINOR.PATCH`，按“里程表”逐位递增（0-9 进位）；
  - 本机未配置 `RELEASE_STORE_FILE`，release 产物为 unsigned；既往 1.0.7/1.0.8 按
    PLAN-244 / PLAN-272 / PLAN-293 的惯例，用本机 `debug.keystore` 手工签名后交付；
  - 1.0.8 的两个产物确实存在：`巡页1.0.8.apk`、`巡页1.0.8-systemwv.apk`。
- 疑问处理：操作者要求「本次出包为 1.1，以后按 0.1 递增（下次 1.2）」；
  release 签名沿用 1.0.8 方式（debug.keystore 手工签名）。
- Agent 最终复述：2026-12-04 聊天框复述第 5 条（构建要求）。
- 任务下达者确认：2026-12-04「确认…Q2按之前1.0.8的方式处理」。
- 确认后需求变化：新增 release 版本号规则变更（本次 1.1，之后 1.2、1.3…）。

### 红色问题判定

- 涉及产品定位/范围、核心用户行为、技术架构、数据安全隐私、外部影响成本或验收承诺：是（版本号与发布承诺）。
- 判定理由：改变对外版本号序列，但不改变功能范围；已由操作者显式指示。
- 上级决策包：无（操作者已明确指定规则）。
- 上级批准转述：2026-12-04 聊天「本次出包为1.1版本，以后按0.1递增，下次为1.2版本」。

## 3. 为什么做

1.0.x 的逐位递增既慢又难读；操作者希望每次发布只升 0.1，版本号一眼可辨。

## 4. 本次范围

要实现：

1. release 版本名改为 `MAJOR.MINOR`（不含 PATCH），本次为 **1.1**。
2. 每次 release 构建后自动递进：MINOR + 1；超过 9 时进位到 MAJOR（1.9 → 2.0）。
3. `VERSION_CODE` 每次 +1；PATCH 保留为 0 不再参与。
4. debug 版本规则不变（仍 `MAJOR.MINOR.PATCH-beta` + 里程表递增）。
5. 同一次 Gradle 调用构建 `assembleAlohaRelease` + `assembleSystemWvRelease`，两包同版本号；
   不构建 debug。
6. 产物按 1.0.8 惯例处理：无 `RELEASE_STORE_FILE` 时先得 unsigned，再用本机
   `%USERPROFILE%\.android\debug.keystore`（alias `androiddebugkey`，store/key 口令 `android`）
   签名，删除 unsigned 与 `.idsig`，并用 `apksigner verify` 校验。

明确不做：

- 不改 debug 版本序列，不改包名、applicationId、签名证书本身。
- 不提交、不推送、不发布到 GitHub。

## 5. 用户如何使用

1. 安装 `巡页1.1.apk`（Aloha / Chromium，Android 10+）。
2. 需要系统 WebView 版时安装 `巡页1.1-systemwv.apk`。
3. 下次发布自动为 1.2。

## 6. 产品规则

- release 版本号格式：`MAJOR.MINOR`；`version-release.properties` 的 PATCH 固定 0。
- 两 flavor 必须同版本号、同签名，且同一次构建产生。
- 签名凭证不写入仓库；使用本机 debug keystore 仅供内部构建/验证。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 状态处理 |
| --- | --- | --- |
| 本次 release | 版本 1.1 | 文件被递增为 1.2 |
| 下次 release | 版本 1.2 | 依此类推 |
| 1.9 之后 | 2.0 | MINOR 清零、MAJOR +1 |
| 同次双 flavor | 两个 1.1 包 | 只在同一次调用递增一次 |
| 未配签名属性 | 先 unsigned，再手工签名 | 删除 unsigned/.idsig |

## 8. 验收标准

- [ ] AC-01：`version-release.properties` 构建前为 1.1 / code 10，构建后为 1.2 / code 11。
- [ ] AC-02：产出 `巡页1.1.apk` 与 `巡页1.1-systemwv.apk`；Aloha `versionName=1.1`，
  systemWv 沿用既有 flavor 后缀 `1.1-systemwv`；两者 `versionCode=10`。
- [ ] AC-03：两个包 `apksigner verify` 通过，签名证书为 debug.keystore。
- [ ] AC-04：同次构建未触发 debug 产物；debug 版本文件不变。
- [ ] AC-05：构建日志成功，无 unsigned 残留。

## 9. 对话确认结果

- 2026-12-04：操作者要求 release 本次 1.1、以后 0.1 递增；签名按 1.0.8 方式。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 所有实质不确定性已经在聊天框一次性暴露并确认；
- [x] 红色问题（版本号/发布承诺）已获操作者明确指示；
- [x] Agent 已完整复述需求，任务下达者已针对该次复述确认；
- [x] 确认后需求变化已记录；
- [x] 没有把 Mock、静态 UI 或代码存在当作完成；
- [x] Spec 与宪章及引用的 `docs/` 没有冲突（版本规则以本 Spec 为准，SPEC-244 的旧格式说明已过时）。
