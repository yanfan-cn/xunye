# SPEC-277：英文/繁体收口与阅读界面细节修复

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-277 |
| 状态 | In Progress（代码完成；Aloha debug 包已出；真机视觉验收待操作者） |
| 负责人 | AO |
| 目标阶段 | 多语言收口：引导页/关于页文档语言、Shelf 命名、AI 标题、净读底栏与阅读界面文案 |
| 需求依据 | 2026-11-29 聊天确认（4 条 bug + 3 项选择） |
| 对应 Plan | [`../plans/PLAN-277.md`](../plans/PLAN-277.md) |
| 关联 | SPEC-274、SPEC-275、SPEC-276，[`../../docs/多语言规范.md`](../../docs/多语言规范.md) |
| 最后更新 | 2026-11-29 |

## 1. 开工前需求确认

### 已调查事实

- 引导页文档来自 `assets/`（中文）与 `assets-en/`（英文），`LocalizedAssets` 只判断 `context.resources.configuration` 的语言是否为 `en`：
  - 该配置取的是系统/资源语言，切换应用内语言后不一定立即更新，导致文档内容「落后一次切换」；
  - 繁体没有对应的 assets 目录，只能回落到中文或英文。
- 关于页 `about_description`：英文已改 `Attention is all you need.`，简体为「巡览万页，自在阅览。」，**繁体仍是 Legado 旧介绍**。
- 英文 `Reading list` 在 `values/strings*.xml` 共 46 处（含 `Add to Reading list`、`Reading list Management` 等短语）。
- AI 新建会话标题来自 `AiChatGateway.createConversation(title: String = "新对话")` 的写死默认值；`AiChatViewModel` 调用时未传标题。
- 净读底栏 `ToolButtonItem`：标签 9sp、最多 2 行，但列高随行数变化，`Row` 垂直居中 → 图标上下不齐；系统字体缩放放大后换行更明显。
- 阅读界面文案：`read_config` = `Reading Interface Settings`、`read_config_global_theme` = `Global & Theme`、`read_config_menu_system` = `System & Menu`、`page_anim`/`book_page_anim` = `Flip Animation`。

### Agent 最终复述

1. 引导页文档语言必须跟随**应用内语言**：英文 → 英文文档；繁体 → 繁体文档；简体 → 简体文档；其他语言 → 英文。
2. 繁体「关于」页 slogan 改为「巡覽萬頁，自在閱覽。」。
3. 英文全局把 `Reading list` 改为 `Shelf`（含长句短语）；AI 助手新建会话默认标题改为 `New Conversation`。
4. 净读底栏各功能图标必须处于同一高度，不因某个名称换行而错位。
5. 阅读界面文案：`Reading Interface Settings` → `Reading Interface`；`Global & Theme` → `Global`；`System & Menu` → `Menu`；`Flip Animation` → `Flip`。

### 任务下达者确认

- 2026-11-29：「确认」，并选择：Flip 文案保留 **Flip**；繁体文档覆盖**全部 4 篇**（隐私政策、功能介绍、免责声明、存储帮助）；`Reading list` **全局替换**为 `Shelf`。

### 红色问题判定

- 不涉及产品定位、核心流程、技术架构、数据/隐私边界与外部发布；仅为文案与文档语言修复。
- 结论：非红色问题。

## 2. 本次范围

- `LocalizedAssets` 语言解析（应用内语言优先）+ 繁体文档资源。
- 英文 `Shelf` 全量替换；AI 默认标题本地化。
- 净读底栏图标对齐；阅读界面 4 条文案。

不做：不改中文/简体文案（`Shelf` 仅英文）、不改功能逻辑、不动调试页、不发布。

## 3. 产品规则

- 文档语言与界面语言必须一致；文档缺失时按「简中 → 英文」之外的语言统一回落英文。
- 繁体文档由简体转换生成，需过术语表（巡页/净读/净视/书源/书签）并抽查。
- 英文 `Shelf` 替代 `Reading list` 后语义不变，长句保持通顺。
- 净读底栏所有按钮的图标基线一致；标签最多 2 行，超出省略。

## 4. 验收标准

- [x] AC-01：引导页选 English 显示英文隐私政策与功能介绍；选繁體中文显示繁体文档；选简体显示简体文档。
- [x] AC-02：繁体「关于」页 slogan 为「巡覽萬頁，自在閱覽。」
- [x] AC-03：英文界面不再出现 `Reading list`（含长句）；出现 `Shelf`。
- [x] AC-04：AI 助手新建会话默认标题英文为 `New Conversation`，简/繁保持「新对话/新對話」。
- [ ] AC-05：净读底栏同一行按钮图标处于同一高度（含标签换行时）。
- [x] AC-06：阅读界面文案为 `Reading Interface` / `Global` / `Menu` / `Flip`。
- [x] AC-07：Aloha 编译通过；`i18n_keys.py`、`i18n_scan.py` 无问题（systemWv 按操作者要求本轮不构建）。
- [x] AC-08：产出 Aloha debug APK，包内可见 `assets-zh-rTW` / `assets-zh-rHK`。

## 5. 对话确认结果

- 2026-11-29：确认 5 条需求；Flip 取 `Flip`；繁体文档做 4 篇；Shelf 全局替换。
