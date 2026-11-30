# SPEC-273：systemWv 支持 Android 8（单包，8 上禁用 Bergamot）

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-273 |
| 状态 | Implemented（真机待验） |
| 负责人 | AO |
| 目标阶段 | 发行：systemWv 兼容 Android 8 |
| 需求依据 | 2026-11-26 聊天确认：方案 A「单包 8+，8 上禁用 Bergamot」；先只构建不发布 |
| 对应 Plan | [`../plans/PLAN-273.md`](../plans/PLAN-273.md) |
| 关联 | SPEC-222/251/272；LOG-272 |
| 最后更新 | 2026-11-26 |

## 2. 开工前需求确认

### 已调查事实

- 1.0.0（2026-11-06）工程 `minSdk=26`，可在 Android 8.1 安装。
- SPEC-251 于 2026-11-08 接入 Foxlet/Bergamot；该 AAR 清单声明 `minSdkVersion=28`。提交 `ff587c0`（11-11）把工程 `minSdk` 26→28，注释即「Foxlet/Bergamot AAR requires API 28+」。11-07 至 HEAD 的构建脚本差异只有这两条。
- 当前 `巡页1.0.7-systemwv.apk` 仅 v3 签名；Android 8 只支持 v1/v2，因此即使降低 minSdk 也无法安装。
- `jdeps` 扫描 Foxlet：仅引用 `Context`、`ActivityManager`、`java.time.Instant`（Android 8.0 已有），未发现 28+ 的 Java/Android 类；但其原生库按 API 28 提供，不能在 8 上执行 Bergamot。
- 当前无 Android 8 真机连接（`adb devices` 为空）；只有 API 34 模拟器镜像，且应用仅 arm64，不能用于验证。

### Agent 最终复述

1. 只让 systemWv 支持 Android 8.0/8.1（minSdk 26）；Aloha 保持 28。
2. Android 8 上隐藏 Bergamot，原选择自动改 Google；所有翻译入口加版本门禁，8 上不加载 Foxlet。
3. 接受 Foxlet 仍在包内，用清单覆盖绕过其 minSdk 28 声明。
4. 重新签名，必须包含 v2；沿用同一 debug.keystore。
5. 版本仍 1.0.7 / code 8，仅本地构建，不上传 GitHub。
6. 真机由操作者安装测试；AO 只做构建与静态验证，不宣称真机通过。
7. 不改 Aloha、不上传、不做 8 专用无 Foxlet 变体。

### 任务下达者确认

- 2026-11-26：「确认，按此实施」。

### 确认后需求变化

- 无。

### 红色问题判定

- 涉及第 1 类「产品定位和范围」：systemWv 的最低系统从 9 扩到 8，且 8 上翻译能力降级。
- 判定理由：操作者明确选择方案 A 并知悉 Bergamot 在 8 上不可用；默认产品（Aloha）不变。
- 上级决策包：操作者当场选择方案 A；无需另行转述。
- 上级批准转述：由当前任务下达者当场作出。

## 3. 为什么做

systemWv 原本可覆盖低配/旧设备，但翻译库把最低系统抬到 9；Android 8 用户拿不到这条正式线。通过把 systemWv 的最低系统降回 8、并在 8 上关闭本机 Bergamot，可让这批设备获得可安装、可浏览/净读的正式包，同时不牺牲 9+ 用户的本机翻译。

## 4. 本次范围

要实现：

- systemWv 的 `minSdk` 独立设为 26（Aloha 仍 28）。
- 清单覆盖 Foxlet 的 `minSdk 28` 声明，使 systemWv 可打包并安装到 Android 8。
- Android 8 上：翻译设置不显示 Bergamot；已存 Bergamot 偏好回退 Google；章节译/页内译的 Bergamot 分支返回明确错误，不加载 Foxlet。
- Android 9+：Bergamot 行为与现状一致。
- 新包包含 v2 签名；版本 1.0.7 / code 8；本地构建，不上传。

明确不做：

- 不改 Aloha 版及其 minSdk。
- 不新增 Android 8 专用 flavor，不从 systemWv 移除 Foxlet（除真机证明方案 A 不可行）。
- 不上传 GitHub、不动 AppShare、不发布。
- 不新增翻译能力，不改 Google/AI 行为。
- 不承诺 Android 8 上 Bergamot 可用。

## 5. 用户如何使用

1. 安装新的 `巡页1.0.7-systemwv.apk` 到 Android 8 手机。
2. 首次启动进入浏览器主页，可浏览、净读、使用收藏/历史等。
3. 打开翻译设置：Android 8 只看到「应用 AI 接口」「Google Translate」；若此前选过 Bergamot，会自动落到 Google。
4. Android 9+ 设备安装同一包，仍可使用 Bergamot。

## 6. 产品规则

- Android 8（API 26/27）上不得展示或执行 Bergamot；不得加载 Foxlet 原生库。
- Android 8 上原 Bergamot 偏好必须回退到 Google，不得静默失败。
- 章节翻译/页内翻译在收到 Bergamot 请求但系统不支持时，必须返回明确提示（含「需要 Android 9+」）。
- Android 9+ 的翻译提供方列表与默认行为不得改变。
- 包信息：`com.xunye.app`、`1.0.7-systemwv`、code 8、minSdk 26、targetSdk 37、arm64-v8a。
- 签名必须包含 v2；沿用现有 debug.keystore，保持与 Aloha 1.0.7 可互相覆盖。
- 失败可感知：翻译不可用时必须提示，不得假装成功。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 数据或状态如何处理 |
| --- | --- | --- |
| Android 8 正常启动 | 浏览器主页可用 | 与现有包共享本地数据 |
| Android 8 打开翻译设置 | 无 Bergamot 选项，提示需 Android 9+ | 已存 Bergamot 自动改 Google |
| Android 8 触发 Bergamot 路径 | 明确错误提示，不崩溃 | 不加载 Foxlet，不写坏缓存 |
| Android 9+ 使用 Bergamot | 与 1.0.7 一致 | 不变 |
| 安装到 Android 8 | 安装成功（minSdk 26 + v2 签名） | — |

## 8. 验收标准

- [x] AC-01：`aapt2 dump badging` 显示 `minSdkVersion:'26'`；Aloha 包仍为 28。
- [x] AC-02：`apksigner verify --verbose` 显示 v2 为 true（v3 可选）；证书与 1.0.7 一致。
- [x] AC-03：Android 8 上设置页不出现 Bergamot；已存 Bergamot 偏好回退 Google（单元测试覆盖 `isBergamotSupported` 与 provider 过滤）。
- [x] AC-04：Bergamot 执行入口在 API<28 时返回明确错误，且代码路径不调用 Foxlet 的 `get()`（静态检查 + 单测）。
- [x] AC-05：Aloha 与 systemWv 两 flavor 均编译通过；Android 9+ 的 provider 列表不变（单测覆盖 28）。
- [x] AC-06：release 构建产出 `巡页1.0.7-systemwv.apk`，不上传。
- [ ] AC-07（如实记录）：Android 8 真机由操作者安装验证；AO 不宣称已验证。

## 9. 对话确认结果

- 2026-11-26：操作者选择方案 A（单包 8+，8 上禁用 Bergamot）、先只构建不发布、真机自行安装测试。
- 2026-11-26：Agent 完整复述后，操作者回复「确认，按此实施」。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 不确定性已在聊天框暴露并确认；
- [x] 已完整复述，任务下达者已确认；
- [x] 确认后无需求变化；
- [x] 已完成红色问题检查并记录批准；
- [x] 不把构建成功当作真机通过；
- [x] 与宪章及引用文档无冲突。
