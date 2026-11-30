# PLAN-272：无 Aloha 正式线（systemWv 1.0.7 发布包）

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-272.md`](../features/SPEC-272.md) |
| 日期 | 2026-11-26 |
| 分支/提交 | `main` @ `50fb022` |
| 结果目标 | `巡页1.0.7-systemwv.apk`（release 签名）+ 两线并存规则落文档 |

## 1. 现状证据

- 双 flavor：`aloha`（默认，打包 `libs/aloha-bromium-localbuild.aar`）与 `systemWv`（系统 WebView，不打包该 AAR），见 `app/build.gradle.kts` §flavorDimensions / productFlavors / dependencies。
- `minSdk = 28`，注释明确因 Foxlet/Bergamot AAR 要求；`compileSdk/targetSdk = 37`。
- 当前 HEAD 已通过 `:app:compileSystemWvDebugKotlin`（2026-11-26 实测 BUILD SUCCESSFUL，7m24s）。
- `version-release.properties` 当前为 **1.0.8 / code 9**（1.0.7 打包后按 SPEC-244 进位）。
- 已发布 Aloha `巡页1.0.7.apk`：`versionCode 8`，证书 SHA-256 `8d3fb4bcc03382935b0cda552d4a14ea7fe4d274bc40d993f38e358d08742673`（`apksigner --print-certs` 实测）。
- 构建配置：无 `RELEASE_STORE_FILE` 属性时 release 产物**未签名**；按 LOG-244 惯例用 `%USERPROFILE%\.android\debug.keystore`（alias `androiddebugkey`，store/key 口令 `android`）手工签名，并删除 unsigned 与 `.idsig`。
- `adb devices` 无设备。工作区仅有 `gesture_crash.txt`、`rec.mp4`、`rec2.mp4` 三个未跟踪文件，属既有用户文件，保持不动。

## 2. 唯一方案

沿用既有 `systemWv` flavor（不新建 flavor、不改内核），本次只做三件事：

1. 临时把 release 版本文件钉到 1.0.7 / code 8，构建 `assembleSystemWvRelease`；配置期 bump 会自动把它写回 1.0.8 / code 9，无需手工回填。
2. 修正包内三份说明文字的内核描述，使 Aloha 版与无 Aloha 版都成立。
3. 同步 README、决策基线、SPEC-244 与会话交接：两线并存、默认只构建 Aloha、systemWv 按需构建。

不采用：新建 flavor/包名、降 minSdk、拆 Foxlet、双包一起构建（均超出本次确认范围）。

## 3. 数据合同（产物与版本）

| 字段 | 值 |
| --- | --- |
| 文件 | `upstream/Xunye/app/build/outputs/apk/systemWv/release/巡页1.0.7-systemwv.apk` |
| package | `com.xunye.app` |
| versionName | `1.0.7-systemwv`（flavor 后缀，数字版本 1.0.7） |
| versionCode | `8` |
| minSdk / targetSdk | `28` / `37` |
| ABI | `arm64-v8a` |
| 签名 | 与 Aloha 1.0.7 同一证书（SHA-256 `8d3fb4…2673`） |
| 内核 | 系统 WebView；包内不得出现 Aloha/Bromium 原生库 |
| 构建后版本文件 | `version-release.properties` = `1.0.8` / code `9` |

失败重试规则：若构建在配置期 bump 后失败，版本文件已是 1.0.8 / 9；重试前必须重新钉回 1.0.7 / 8，避免产出 1.0.8。

## 4. 改动范围

| 文件 | 改动 |
| --- | --- |
| `upstream/Xunye/app/version-release.properties` | 临时钉 `1.0.7` / `8`（构建后由 bump 写回 1.0.8 / 9） |
| `upstream/Xunye/app/src/main/assets/privacyPolicy.md` | 内核句改为「Chromium 系：默认版内置 Aloha Core，无 Aloha 版使用系统 WebView」 |
| `upstream/Xunye/app/src/main/assets/disclaimer.md` | 两处「捆绑 Chromium」改为两版都成立的表述 |
| `upstream/Xunye/app/src/main/assets/LICENSE.md` | 说明默认版含 Aloha Core，无 Aloha 版随包不分发 Chromium 内核 |
| `README.md` | 系统要求与构建说明：两线并存；默认只构建 Aloha，systemWv 按需 |
| `docs/产品与开发决策基线.md` | §5 内核行补「systemWv 为并存正式线，Android 9+」 |
| `docs/会话状态交接.md` | 当前焦点、版本与按需构建规则 |
| `specs/features/SPEC-244.md` | 追加一行：SPEC-272 起改为默认只构建 Aloha，同号规则不变 |

不改：Gradle 逻辑、`minSdk`、flavor 结构、业务代码、Aloha 包。

## 5. 执行步骤

1. **开工基线**：`git status`、HEAD、`version-release.properties` 复核（已在本 Plan §1 记录）。
2. **钉版本**：把 `version-release.properties` 改为 `VERSION_CODE=8`、`1.0.7`。
3. **文案修正**：按 §4 修改三份 assets；`git diff --check`。
4. **文档同步**：README、决策基线、SPEC-244、会话交接。
5. **构建**：
   ```powershell
   $env:GRADLE_USER_HOME = "D:\cursor\.gradle-home"
   cd D:\cursor\Xunye\upstream\Xunye
   .\gradlew.bat :app:assembleSystemWvRelease --no-configuration-cache
   ```
6. **签名**：用 `build-tools\37.0.0\apksigner.bat` 与 `%USERPROFILE%\.android\debug.keystore` 对 `巡页1.0.7-systemwv.apk` 签名；删除 unsigned 副本与 `.idsig`。
7. **产物核对**：`apksigner verify --print-certs`（对比 Aloha 1.0.7）、`aapt2 dump badging`、解包检查原生库、体积。
8. **两线编译**：
   ```powershell
   .\gradlew.bat :app:compileAlohaDebugKotlin :app:compileSystemWvDebugKotlin --no-configuration-cache
   ```
9. **Log-272** 回填命令、结果、偏差、未验证项。
10. **交付**：给出 APK 路径与证据；不推送代码。
11. **追加指令（2026-11-26）**：创建 GitHub Release `v1.0.7` 并上传两个 1.0.7 APK（操作者明确授权）。

## 6. 测试与验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01 | 构建命令退出码 0；产物存在 |
| TC-02 | AC-02 | `apksigner verify --print-certs` 通过且证书一致；`aapt2 dump badging` 核对 package/version/minSdk |
| TC-03 | AC-03 | 解包列 `lib/arm64-v8a`，确认无 `libchrome*`/`libbromium*`；文件体积 |
| TC-04 | AC-04 | 两条 compile 任务成功 |
| TC-05 | AC-05 | 阅读三份 assets 与三份文档；`git diff` 检查 |
| TC-06 | AC-06 | `Get-Content app\version-release.properties` |
| TC-07 | AC-07 | `adb devices` 确认无设备；Log 标未验证 |

## 7. 风险与回退

| 风险 | 处理 |
| --- | --- |
| R8 对 systemWv 误删类 | 构建后核对类/入口；失败时按 SPEC-153 思路排查，不关闭 R8 交差 |
| 版本钉错或重复 bump | 构建前核对 1.0.7/8；构建后核对 1.0.8/9；失败重试前重新钉回 |
| 签名证书不一致 | 以 Aloha 1.0.7 的 SHA-256 为准；不一致即停止并排查 keystore |
| 文案改动影响 Aloha 版 | 只改描述性句子，不涉及权限/数据；审阅 diff |
| 无真机 | AC-07 如实标未验证，不宣称装机通过 |

回退：`git checkout -- <被改文件>`；删除本轮生成的 APK/unsigned/idsig；版本文件按需恢复 1.0.8/9。
