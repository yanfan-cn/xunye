# PLAN-273：systemWv 支持 Android 8（单包，8 上禁用 Bergamot）

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-273.md`](../features/SPEC-273.md) |
| 日期 | 2026-11-26 |
| 分支/提交 | `main` @ `50fb022`（工作区含 SPEC-272 未提交文档改动） |
| 结果目标 | `巡页1.0.7-systemwv.apk`：minSdk 26 + v2 签名 + 8 上禁用 Bergamot；不发布 |

## 1. 现状证据

- 1.0.0 时代 `minSdk=26`；SPEC-251 接入 Foxlet 后 `ff587c0` 改为 28（AAR 清单 `minSdkVersion=28`），11-07 至 HEAD 构建脚本仅此差异。
- 当前 1.0.7 systemWv 仅 v3 签名；Android 8 不认 v3。
- `jdeps` 显示 Foxlet 仅依赖 `Context` / `ActivityManager` / `java.time.Instant`（API 26 可用）；无 28+ Java/Android 类。
- 当前 `FoxletTranslateClient` 被 `TranslateChapterUseCase`、`WebPageInPlaceTranslator`、`GoogleTranslateClient`（仅语言标签纯函数）引用；设置列表固定包含 Bergamot。
- `adb devices` 无设备；应用仅 arm64，API 34 模拟器不可用。
- 版本文件当前 1.0.8 / code 9（1.0.7 发布后进位）。

## 2. 唯一方案

1. **最低系统按 flavor 分开**：`systemWv` flavor 设 `minSdk = 26`，`aloha` 沿用 28。
2. **清单覆盖**：新增 `src/systemWv/AndroidManifest.xml`，用 `tools:overrideLibrary="io.github.yinvoker.foxlet"` 放行 Foxlet 的 28 声明。
3. **Bergamot 在 8 上不可达**：
   - 纯语言函数从 `FoxletTranslateClient` 拆到新 `TranslationLang`，Google/AI 路径不再引用 Foxlet 类。
   - `TranslationConstants` 增加 `isBergamotSupported(sdk)` 与 `providerEntries(sdk)`。
   - 设置页按 SDK 过滤提供方；8 上显示提示。
   - 已存 Bergamot 偏好在 8 上映射为 Google。
   - 章节译/页内译的 Bergamot 分支与 `FoxletTranslateClient.get()` 加版本门禁，返回明确错误。
4. **签名**：release 产物用 `apksigner` + 现有 debug.keystore 签名，确保 v2=true；仍 v3 供 9+。
5. **版本**：临时钉 `1.0.7` / code `8`，构建后自动回 `1.0.8` / `9`；不发布。

不采用：新增 8 专用 flavor、从 systemWv 移除 Foxlet、改 Aloha minSdk。

## 3. 数据合同（产物）

| 字段 | 值 |
| --- | --- |
| 文件 | `upstream/Xunye/app/build/outputs/apk/systemWv/release/巡页1.0.7-systemwv.apk` |
| package | `com.xunye.app` |
| versionName / code | `1.0.7-systemwv` / `8` |
| minSdk / target | `26` / `37` |
| 签名 | v2=true（v3 可选）；证书 SHA-256 `8d3fb4…2673` |
| 翻译 | 8 上仅 Google / 应用 AI；9+ 保留 Bergamot |
| 发布 | 不上传，仅本地产物 |

## 4. 改动范围

| 文件 | 改动 |
| --- | --- |
| `app/build.gradle.kts` | systemWv flavor 增加 `minSdk = 26` |
| `app/src/systemWv/AndroidManifest.xml` | 新建，`tools:overrideLibrary` 放行 Foxlet |
| `domain/model/TranslationConstants.kt` | 增加 `isBergamotSupported(sdk)`、`providerEntries(sdk)` |
| `data/repository/FeatureSettingsRepositories.kt` | 8 上已存 Bergamot → Google |
| `ui/config/translation/TranslationConfigScreen.kt` | 使用按 SDK 过滤的提供方；8 上提示 |
| `model/translation/TranslationLang.kt` | 新建，搬移 `toFoxletTag` / `guessSourceLang` 等纯函数 |
| `model/translation/FoxletTranslateClient.kt` | 纯函数改为委托/删除；`get()` 加版本门禁 |
| `model/translation/GoogleTranslateClient.kt` | 语言标签改用 `TranslationLang` |
| `browser/reader/WebPageInPlaceTranslator.kt` | 语言标签改用 `TranslationLang`；Bergamot 分支显式化并加门禁；未知提供方不落到 Foxlet |
| `domain/usecase/TranslateChapterUseCase.kt` | Bergamot 分支加版本门禁与明确错误 |
| `app/src/test/.../TranslationSupportTest.kt` | 新增：SDK 26/27/28 的可用性与 provider 过滤 |

不改：Aloha flavor、`defaultConfig.minSdk`、Foxlet AAR、业务翻译文案。

## 5. 执行步骤

1. 开工基线：分支/HEAD/`git status`/版本文件（已记录）。
2. 改 Gradle + 新增 systemWv 清单。
3. 拆分 `TranslationLang`，更新调用点。
4. 加 SDK 门禁与设置过滤。
5. 新增单测。
6. 钉版本：`version-release.properties` → `1.0.7` / `8`。
7. 构建：
   ```powershell
   $env:GRADLE_USER_HOME = "D:\cursor\.gradle-home"
   cd D:\cursor\Xunye\upstream\Xunye
   .\gradlew.bat :app:assembleSystemWvRelease --no-configuration-cache
   ```
8. 签名（v2 必须）并删除 unsigned/.idsig：
   ```powershell
   $apksigner = "C:\Users\32082\AppData\Local\Android\Sdk\build-tools\37.0.0\apksigner.bat"
   & $apksigner sign --ks "$env:USERPROFILE\.android\debug.keystore" `
     --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey `
     --min-sdk-version 26 --v2-signing-enabled true `
     --out 巡页1.0.7-systemwv.signed.apk 巡页1.0.7-systemwv.apk
   ```
9. 核对：`aapt2 dump badging`（minSdk 26）、`apksigner verify --verbose`（v2 true）、证书、体积、包内 Foxlet 仍在（预期）。
10. 两 flavor 编译 + 单测：`compileAlohaDebugKotlin`、`compileSystemWvDebugKotlin`、`testSystemWvDebugUnitTest --tests "*TranslationSupportTest*"`。
11. 回填 LOG-273；交付（不发布）。

## 6. 测试与验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01 | badging：minSdk 26；Aloha 包 minSdk 28 |
| TC-02 | AC-02 | apksigner verify：v2 true；证书与 1.0.7 一致 |
| TC-03 | AC-03 | `TranslationSupportTest`：26/27 无 Bergamot、28 有；因 systemWv 单测源集存在既有 Aloha-only 引用（`BrowserUaHints`、私有 `CLEAR_SELECTION_JS`），纯逻辑测试在 `testAlohaDebugUnitTest` 上执行 |
| TC-04 | AC-04 | 单测 + 静态检查：`get()` 与两个翻译入口均有 SDK 门禁 |
| TC-05 | AC-05 | `compileAlohaDebugKotlin` + `compileSystemWvDebugKotlin` 通过；28 的 provider 列表含 Bergamot |
| TC-06 | AC-06 | release 产物存在；确认未执行任何上传命令 |
| TC-07 | AC-07 | `adb devices` 为空；LOG 标未验证 |

## 7. 风险与回退

| 风险 | 处理 |
| --- | --- |
| 其他库也要求 minSdk >26 | 清单合并会报错；按库名补充 override 或改用 B 方案，不静默跳过 |
| Foxlet 类在 8 上被加载 | 已把纯函数拆走并把所有执行入口加门禁；真机若崩溃则改 B 方案 |
| 签名仍缺 v2 | apksigner 显式 `--v2-signing-enabled true --min-sdk-version 26`，verify 必查 |
| lint NewApi（28+ 调用） | 以 lint 结果为准逐个加版本判断，不用 baseline 压掉 |
| 无 Android 8 真机 | 只交付可安装包；AC-07 标未验证 |

回退：`git checkout --` 改动文件；删除本轮产物；版本文件恢复 1.0.8/9。
