# PLAN-293：平板标签页无转场与 1.0.8 双 release

## 1. 现状证据

- `TabletBrowserChrome` 当前用 `TabletTabsSlide`（布局 offset 180ms）包住 `BrowserTabsScreen`；用户反馈仍卡。
- `version-release.properties` = `1.0.8 / code 9`。
- Gradle 规定 release 版本用 `version-release.properties`；同次构建两个 release flavor 会共用同一版本并在配置期 bump 一次。
- Gradle 未配置 `RELEASE_STORE_FILE`；既往 release 用本机 debug.keystore 签名。

## 2. 唯一方案

1. `TabletBrowserChrome`：
   - 删除 `TabletTabsSlide` 函数；
   - 标签页恢复为 `if (sidePanel == TabletSidePanel.Tabs) { Box { BrowserTabsScreen } }`；
   - 删除仅该函数使用的 `Animatable/FastOutSlowInEasing/LaunchedEffect/offset/IntOffset/roundToInt` 导入。
2. 构建：
   - 同一次 Gradle 调用：`:app:assembleAlohaRelease :app:assembleSystemWvRelease`；
   - 签名属性使用 `C:\Users\32082\.android\debug.keystore`，alias `androiddebugkey`，密码 `android`；
   - 不混入 debug assemble。
3. 产物：
   - `aloha/release/巡页1.0.8.apk`
   - `systemWv/release/巡页1.0.8-systemwv.apk`
   - `apksigner verify` 两包；`aapt2 dump badging` 核对 package/version/minSdk；核对 release 版本文件进位。

## 3. 数据合同

- 不改标签页数据结构。
- 不手改 release 版本文件；由 Gradle 配置期从 1.0.8 进位到 1.0.9。
- 不改签名证书。

## 4. 执行步骤

1. 修改 `TabletBrowserChrome` 移除标签页转场。
2. 运行 `:app:compileAlohaReleaseKotlin`（如需要）。
3. 同次构建 Aloha/systemWv release。
4. 验签、badging、哈希、版本文件。
5. 更新 LOG-293、docs。

## 5. 测试与证据

- 构建：`.\gradlew.bat :app:assembleAlohaRelease :app:assembleSystemWvRelease --no-configuration-cache --console=plain -PRELEASE_STORE_FILE=... -PRELEASE_STORE_PASSWORD=... -PRELEASE_KEY_ALIAS=... -PRELEASE_KEY_PASSWORD=...`
- 验签：`apksigner verify --verbose` 两包。
- 元数据：`aapt2 dump badging`（ASCII 临时路径）。
- SHA-256：`Get-FileHash`。
- 无设备：真机 AC 标记未验证。

## 6. 回退

- 标签页可恢复 `TabletTabsSlide`；但当前判定无动画最稳。
- release 版本文件由构建自动进位；若需重出 1.0.8，需临时钉回 1.0.8 / code 9。
