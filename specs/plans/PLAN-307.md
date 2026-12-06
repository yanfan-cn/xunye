# PLAN-307：修正简体中文文档的资产路径

## 1. 现状证据

- `LocalizedAssets`：
  ```kotlin
  private fun candidatePaths(fileName: String, directory: String?): List<String> =
      buildList {
          if (directory != null) add("$directory/$fileName")
          if (directory != null && directory != BASE) add("$BASE/$fileName")
          if (directory != EN) add("$EN/$fileName")
      }
  private const val BASE = "assets"
  ```
- 安装包内条目：`assets/privacyPolicy.md`、`assets/assets-en/privacyPolicy.md`、
  `assets/assets-zh-rTW/privacyPolicy.md`、`assets/assets-zh-rHK/privacyPolicy.md`。
  `AssetManager.open()` 的入参是「相对 assets 根的路径」，因此简体中文拼出的
  `assets/privacyPolicy.md` 实际去找 `assets/assets/privacyPolicy.md`，不存在 →
  回落到 `assets-en/privacyPolicy.md`（英文）。
- 繁体与英文的第一个候选路径本身正确；未知语言按设计只回落英文。
- 受影响调用方：引导页（`OnboardingViewModel` 传语言）、`AboutViewModel`、
  `FileAssociationActivity`。

## 2. 唯一方案

简体中文目录常量改为空串（资产根），路径拼接对空目录直接返回文件名：

```kotlin
private fun candidatePaths(fileName: String, directory: String?): List<String> =
    buildList {
        if (directory != null) add(path(directory, fileName))
        if (directory != null && directory != BASE) add(path(BASE, fileName))
        if (directory != EN) add("$EN/$fileName")
    }

private fun path(directory: String, fileName: String): String =
    if (directory.isEmpty()) fileName else "$directory/$fileName"

private const val BASE = ""
```

回落顺序保持：本语言 → 简体原文 → 英文。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `help/storage/LocalizedAssets.kt` | BASE 改为根目录 + 路径拼接 |
| `test/.../LocalizedAssetsTest.kt` | 更新简体目录断言；新增路径顺序断言 |
| `test/.../LocalizedAssetsAssetTest.kt`（新） | Robolectric 读真实资产，断言四种语言正文 |

## 4. 数据合同

资产路径契约（内部）：

| 语言 | 目录 | 例 |
| --- | --- | --- |
| 简体中文 | `""`（根） | `privacyPolicy.md` |
| 英文 | `assets-en` | `assets-en/privacyPolicy.md` |
| 繁体（台） | `assets-zh-rTW` | `assets-zh-rTW/privacyPolicy.md` |
| 繁体（港） | `assets-zh-rHK` | `assets-zh-rHK/privacyPolicy.md` |

## 5. 执行步骤

1. 修改 `LocalizedAssets`（BASE、`path()`）。
2. 更新 `LocalizedAssetsTest.simplifiedChineseUsesBaseAssets` 期望值，新增
   `candidatePaths` 顺序断言（简体 / 繁体 / 英文 / 未知）。
3. 新增 Robolectric 用例：`readText(app, "privacyPolicy.md", "zh"/"tw"/"hk"/"en")`
   分别以各自语言首行开头。
4. 编译并跑测试。

## 6. 测试与回退

- 命令：
  ```text
  .\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.help.storage.LocalizedAssetsTest" --tests "io.legado.app.help.storage.LocalizedAssetsAssetTest" --no-configuration-cache -Pksp.incremental=false
  ```
- 真机：`@Config` 之外的「跟随系统」由设备验证（清数据后首启，系统简体中文）。
- 回退：`BASE` 改回 `"assets"` 并把 `path()` 还原。
