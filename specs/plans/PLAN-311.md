# PLAN-311：release 版本号 0.1 递增与双 flavor 交付

## 1. 现状证据

- `app/build.gradle.kts`：release 版本名 `$major.$minor.$patch`，bump 走 `odometerBump`；
- `app/version-release.properties`：1.0.9 / code 10；
- 无 `RELEASE_STORE_FILE` → release 产物 unsigned；
- 既往惯例（PLAN-244/272/293）：`apksigner` + `%USERPROFILE%\.android\debug.keystore`
  （alias `androiddebugkey`，store/key 口令 `android`），删除 unsigned 与 `.idsig`。

## 2. 唯一方案

- 版本名：release → `"$major.$minor"`；debug 不变。
- bump：release 分支 `minor+1`（>9 时 `major+1, minor=0`），`patch=0`，`code+1`；
  debug 分支继续 `odometerBump`。
- `version-release.properties` 预置为 1.1 / patch 0 / code 10。
- 一次 Gradle 调用构建两个 release flavor；
- 构建后用 apksigner 签两个包，删除 unsigned 与 `.idsig`，`apksigner verify` 校验。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `app/build.gradle.kts` | release 版本名与递进规则 |
| `app/version-release.properties` | 1.1 / 0 / code 10 |
| `docs/会话状态交接.md` | 版本规则说明 |
| `specs/logs/LOG-311.md` | 构建与签名证据 |

## 4. 数据合同

`version-release.properties` 字段语义：

| 字段 | 含义 |
| --- | --- |
| VERSION_MAJOR / VERSION_MINOR | 发布版本（显示为 MAJOR.MINOR） |
| VERSION_PATCH | 固定 0，不再显示 |
| VERSION_CODE | Android 版本码，每次构建 +1 |

## 5. 执行步骤

1. 改 build.gradle.kts 的版本名与 bump 分支。
2. 预置 version-release.properties。
3. 运行
   `.\\gradlew.bat :app:assembleAlohaRelease :app:assembleSystemWvRelease --no-configuration-cache -Pksp.incremental=false`
4. 用 apksigner 签名两个产物，删除 unsigned/.idsig，verify 并记录 sha256。
5. 更新文档与 Log。

## 6. 测试与回退

- 构建成功 + verify 通过 + 两包 versionName=1.1 为验收。
- 回退：版本名恢复 `MAJOR.MINOR.PATCH`、bump 恢复 odometer、version-release 回 1.0.9。
