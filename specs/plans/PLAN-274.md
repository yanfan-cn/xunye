# PLAN-274：全面英语支持（分批）

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-274.md`](../features/SPEC-274.md) |
| 日期 | 2026-11-28 |
| 分支/提交 | `main` @ `50fb022`（工作区含 SPEC-272/273 未提交改动） |
| 结果目标 | 英文 UI 全覆盖，分 3 批；每批可构建验收 |

## 1. 现状证据

- `values/strings.xml` 英文 3417 条；`values-zh-rCN` 3386 条；`values-zh-rHK/TW` 为繁中。
- 硬编码中文：346 个 Kotlin 文件、1972 条不同字面量；UI 层约 1217 条 / 162 文件。扫描明细在临时目录（不入库）。
- 只有 189 条能复用现有资源，1783 条需新建。
- 用户可见资产 5 份仅中文；帮助文档 18 篇不在本次范围。
- 语言切换已存在（auto/zh/tw/en）；英文设备当前走 `values/`。

## 2. 约定（所有批次统一）

### 2.1 资源文件

- 新英文文案：`res/values/strings_x_<area>.xml`
- 新中文回退：`res/values-zh/strings_x_<area>.xml`（新建目录；简体，供所有中文 locale 回退）
- key 前缀 `x_<area>_`，全小写下划线；同一文案多处复用时只建一个 key。
- 已有资源可复用时优先复用（如 `R.string.browser_favorite_added`）。

### 2.2 代码写法

| 场景 | 写法 |
| --- | --- |
| Compose | `stringResource(R.string.x_...)`；带参 `stringResource(R.string.x_..., arg)` |
| 有 `Context` 的类/函数 | `context.getString(R.string.x_..., args)` |
| 无 Context 的 ViewModel/UseCase/Repo | `appCtx.getString(...)`（`import splitties.init.appCtx`） |
| 异常/Result 文案 | 同上；仅用户可见的异常才迁移 |
| 字符串插值 | 改为位置参数 `%1$s` / `%1$d`，调用处传参 |
| 数字/时间 | 第 2 批统一改本地化格式；本批不改逻辑，避免范围膨胀 |

- 注释、日志、正则、JS 注入、资源数据不动。
- 不迁移 Web API controller、帮助文档、默认数据。

### 2.3 白名单（扫描门禁）

- 品牌：`巡页/巡頁/Xunye`
- 数据/正则/JS/日志（路径或上下文白名单）
- 白名单文件：`tools/i18n-allowlist.txt`

## 3. 批次

### 第 1 批（本批）

| 子项 | 文件/范围 | 约字符串 |
| --- | --- | --- |
| 1.1 基础设施 | 资源文件约定、`LocalizedAssets`、扫描脚本、品牌名 | — |
| 1.2 浏览器 UI | `ui/browser/*.kt`（24 个文件，含 NTP/标签/工具箱/收藏/历史/下载/清数据/隐私/视频屏） | ~500 |
| 1.3 浏览器引擎文案 | `browser/engine/*`（搜索引擎名、新闻源、下载/清数据提示） | ~90 |
| 1.4 设置 | `ui/config/**`、`ui/widget/**`、`ui/main/**` | ~150 |
| 1.5 法务/引导 | 5 份资产的英文版 + 读取 helper；`app_name`/`ai_default_chat_title` | 5 文件 |

### 第 2+3 批（合并执行，2026-11-28 确认）

一次交付，按区域切成可并行的工作切片（每个切片独占自己的资源文件，避免合并冲突）：

| 切片 | 范围 | 约字面量 |
| --- | --- | --- |
| 2.1 书籍详情/书架 | `ui/book/info/**`、`ui/book/manage/**`、`ui/book/group/**`、`ui/book/bookmark/**` | ~200 |
| 2.2 阅读器 | `feature/reader/**`、`ui/book/read/**`、`ui/book/readRecord/**`、`ui/book/toc/**`、`ui/book/audio/**`、`ui/book/manga/**` | ~200 |
| 2.3 导入/缓存/书源 | `ui/book/import/**`、`ui/book/cache/**`、`ui/book/source/**`、`ui/book/searchContent/**`、`ui/book/changesource/**`、`ui/book/explore/**` | ~180 |
| 2.4 RSS/AI | `ui/rss/**`、`ui/ai/**`、`model/rss/**` | ~120 |
| 2.5 听书/TTS | `help/readaloud/**`、`ui/book/readaloud/**`、`service/*ReadAloud*` | ~120 |
| 2.6 基础设施/备份/更新 | `help/book`、`help/storage`、`help/config`、`help/update`、`lib/webdav`、`help/AppWebDav`、`model/localBook`、`model/remote`、`utils/**`、`data/**`、`web/socket`、`service/**`、`base/**`、`receiver/**`、`domain/**`、`ui/replace`、`ui/login` | ~200 |
| 2.7 浏览器残余 | `ui/browser/**`、`browser/reader/**`、`browser/manga/**` 剩余中文 | ~80 |

约束：

- 调试/日志输出（`AppLog`、书源调试日志、`┌└◇≡⇒` 结构行）保持中文，不迁。
- 中文功能数据（站点正则、停用词表、发给模型的中文示例）不迁。
- 每个切片新增 `values/strings_x_<area>.xml`、`values-zh/strings_x_<area>.xml`、
  `values-zh-rTW/strings_x_<area>.xml`、`values-zh-rHK/strings_x_<area>.xml` 四份同名文件。
- 繁中由 `tools/zh_hant.py`（OpenCC `s2twp` / `s2hk`）生成；既有 530 key 同样补齐。

### 繁中补齐（AC-08）

1. 新增 `tools/zh_hant.py`：读取 `values-zh/strings_x_*.xml`，生成 `values-zh-rTW`、`values-zh-rHK` 同名文件；
   保留产品术语（净读/净视/巡页/书源/书签等）的既有繁体写法。
2. 先补齐第 1 批 9 组 530 key，再逐切片补齐新 key。
3. `tools/i18n_keys.py`（新增）校验四向 key 一致。

## 4. 第 1 批执行步骤

1. **资源骨架**：新建 `values/strings_x_browser.xml`、`values-zh/strings_x_browser.xml`、`values/strings_x_settings.xml`、`values-zh/strings_x_settings.xml`。
2. **品牌与漏网英文**：`values/strings.xml` 的 `app_name` → `Xunye`；`ai_default_chat_title` → `New chat`。
3. **资产本地化**：
   - 新建 `assets-en/privacyPolicy.md`、`disclaimer.md`、`onboardingFeatures.md`、`updateLog.md`、`storageHelp.md`（英文，法务含 “Chinese version prevails”）。
   - 新增 `help/storage/LocalizedAssets.kt`：按应用语言优先 `assets-en/`，否则 `assets/`。
   - `OnboardingViewModel.readAsset`、`AboutScreen`、`FileAssociationActivity` 改走 helper。
4. **逐文件迁移**：按 1.2–1.4 清单，先 Compose 后非 Compose；每完成一个目录跑一次 `compileAlohaDebugKotlin`。
5. **扫描门禁**：新增 `tools/i18n_scan.py` + allowlist；支持 `--scope` 只扫本批路径。
6. **构建**：`assembleAlohaDebug`；systemWv `compileSystemWvDebugKotlin`。
7. **验收**：英文模式走查第 1 批屏幕；中文模式回归。

## 5. 验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01 | 英文模式走查浏览器/设置/引导；关键屏截图 |
| TC-02 | AC-02 | `python tools/i18n_scan.py --scope batch1` 返回 0 |
| TC-03 | AC-03 | 英文 `app_name`/关于页显示 Xunye；中文显示巡页 |
| TC-04 | AC-04 | 英文隐私/免责含 “Chinese version prevails” |
| TC-05 | AC-05 | 中文模式同屏对比 |
| TC-06 | AC-06 | Aloha debug 构建；systemWv 编译 |

## 6. 风险与回退

| 风险 | 处理 |
| --- | --- |
| 字符串插值改错 | 每目录编译；带参资源优先 |
| Compose 非 Composable 上下文误用 `stringResource` | 仅 Composable 内使用；否则 `appCtx` |
| 资源 key 冲突 | 前缀 + 每区独立文件；构建期 aapt 报错即修 |
| 中文繁中新文案回退简体 | 已知；后续单独补繁中 |
| 法务译文偏差 | 页脚注明中文为准；不改变中文原文 |
| 无真机 | 只构建，人工走查由操作者完成 |

回退：按文件 `git checkout --`；删除新增资源文件与 `assets-en`。
