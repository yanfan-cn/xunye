# PLAN-277：英文/繁体收口与阅读界面细节修复

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-277.md`](../features/SPEC-277.md) |
| 日期 | 2026-11-29 |
| 分支/提交 | `main` @ `50fb022`（工作区含 SPEC-270–276 未提交改动） |
| 结果目标 | 文档语言跟随应用语言 + 繁体文档 + Shelf 命名 + AI 标题 + 净读底栏对齐 + 阅读界面 4 条文案 |

## 1. 现状证据

| 位置 | 现状 |
| --- | --- |
| `help/storage/LocalizedAssets.kt:26` | `context.resources.configuration` 判断 `en`；无繁体目录 |
| `app/src/main/assets/` | 仅 `assets/`（简中）与 `assets-en/`（英） |
| `values-zh-rTW/strings.xml` / `values-zh-rHK/strings.xml` | `about_description` 仍为 Legado 旧介绍 |
| `values/strings*.xml` | 46 处 `Reading list` |
| `domain/gateway/AiChatGateway.kt:14` | 默认标题写死 `"新对话"` |
| `ui/book/read/ReadBookMenuBarTool.kt:364` | 标签高度随行数变化 → 图标不齐 |
| `values/strings.xml` | `read_config`/`read_config_global_theme`/`read_config_menu_system`/`page_anim`/`book_page_anim` |

## 2. 方案

### 2.1 文档语言（AC-01）

- 新增 `tools/zh_hant_assets.py`：用 OpenCC `s2twp` / `s2hk` + 术语表，把 `assets/{privacyPolicy,onboardingFeatures,disclaimer,storageHelp}.md`
  转成 `assets-zh-rTW/` 与 `assets-zh-rHK/`。
- `LocalizedAssets`：
  - 语言优先取 `AppCompatDelegate.getApplicationLocales()`（应用内语言，切换后同步生效），为空再取系统 locale；
  - `en` → `assets-en/`；`zh-Hant`（TW/HK/Hant）→ `assets-zh-rTW` 或 `assets-zh-rHK`；其他（含非中文）→ `assets-en/`；简中 → `assets/`；
  - 找不到对应目录时回落 `assets/`（现状兜底），仍缺则英文。

### 2.2 繁体 slogan（AC-02）

- `values-zh-rTW`、`values-zh-rHK` 的 `about_description` 改为「巡覽萬頁，自在閱覽。」。

### 2.3 Shelf 与 AI 标题（AC-03/04）

- 仅改英文 `values/` 资源：`Reading list`/`reading list`/`Reading List` → `Shelf`/`shelf`；
  逐条修正受影响长句（如 `when scroll the Shelf` → `while scrolling the Shelf`）。
- `ai_default_chat_title`（英文）改为 `New Conversation`；`AiChatGateway.createConversation(title)` 改为必填，
  `AiChatViewModel` 用 `appCtx.getString(R.string.ai_default_chat_title)` 传入。

### 2.4 净读底栏对齐（AC-05）

- `ToolButtonItem`：标签外包固定高度容器（`2 * lineHeight`，按 `sp.toDp()` 换算以兼容系统字体缩放），
  文本顶部对齐、`maxLines=2`、`Ellipsis`；整列高度一致后 `Row` 居中即同一基线。

### 2.5 阅读界面文案（AC-06）

- `read_config` → `Reading Interface`
- `read_config_global_theme` → `Global`
- `read_config_menu_system` → `Menu`
- `page_anim` → `Flip`、`book_page_anim` → `Flip`

## 3. 改动范围

- `help/storage/LocalizedAssets.kt`
- `assets-zh-rTW/`、`assets-zh-rHK/`（各 4 篇 md）+ `tools/zh_hant_assets.py`
- `res/values/strings.xml`、`res/values/strings_x_*.xml`（英文 Shelf 替换 + 阅读界面文案）
- `res/values-zh-rTW/strings.xml`、`res/values-zh-rHK/strings.xml`（slogan）
- `domain/gateway/AiChatGateway.kt`、`data/repository/AiChatRepository.kt`、`ui/ai/chat/AiChatViewModel.kt`
- `ui/book/read/ReadBookMenuBarTool.kt`

## 4. 验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01 | 临时脚本：模拟 en / zh-TW / zh-HK / zh / ja 断言候选路径；APK 内 `unzip -l` 确认 assets 目录存在；真机待验 |
| TC-02 | AC-02 | `aapt2 dump resources` 查 `about_description` 繁体值 |
| TC-03 | AC-03 | `grep` 英文资源无 `Reading list`；`aapt2` 抽查 `bookshelf` |
| TC-04 | AC-04 | `aapt2` 查 `ai_default_chat_title` 三语值 + 代码审查 |
| TC-05 | AC-05 | 代码审查固定高度；真机待验 |
| TC-06 | AC-06 | `aapt2` 查 4 条字符串英文值 |
| TC-07 | AC-07 | `compileAlohaDebugKotlin` + `compileSystemWvDebugKotlin`；`i18n_keys.py`；`i18n_scan.py` |
| TC-08 | AC-08 | `assembleAlohaDebug` + APK 检查 |

## 5. 风险与回退

| 风险 | 处理 |
| --- | --- |
| 繁体文档为转换稿 | 术语表 + 抽查；发现措辞问题可单独修 md |
| Shelf 替换影响长句通顺 | 逐条检查 46 处，必要时手工调整 |
| 固定高度在超大字体下仍可能裁字 | 上限 2 行 + 省略号；记录未验证 |
| 无真机 | 编译/资源/脚本级验证，视觉由操作者验收 |

回退：删除新增 assets 目录与脚本；`git checkout -- <file>` 恢复资源与代码。
