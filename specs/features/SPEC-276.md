# SPEC-276：英文模式界面收口（底栏、分组、切换控件、工具箱、净读底栏、Logo）

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-276 |
| 状态 | In Progress（代码完成；真机视觉验收待操作者） |
| 负责人 | AO |
| 目标阶段 | 多语言收口：英文模式下 6 处界面适配 + 内置分组名本地化 |
| 需求依据 | 2026-11-28 聊天确认（7 条界面问题 + 字体决策） |
| 对应 Plan | [`../plans/PLAN-276.md`](../plans/PLAN-276.md) |
| 关联 | SPEC-274、SPEC-275，[`../../docs/多语言规范.md`](../../docs/多语言规范.md) |
| 最后更新 | 2026-11-28 |

## 1. 开工前需求确认

### 已调查事实

- 主界面悬浮底栏（`FloatingBottomBar`）按目标数等分宽度，单格最小 76dp；标签用 `MaterialTheme.typography.labelSmall`（11sp）、`maxLines=1`、`Ellipsis`。当前操作者底栏为 **3 格**，英文 `Reading list` 仍溢出。
- 阅读列表分组名来自 `book_groups` 表：内置分组为中文种子数据（全部/本地/音频/未读/已读/连载已读/完本已读/本地未分组/网络未分组/更新失败/在读…），英文界面照旧显示中文。`BookGroup.getManageName()` 已有 id→字符串资源映射（`R.string.all` 等，四语齐备），只是没有用于分组标题。
- 收藏/书签切换控件：`x_browser_c_segment_favorites` / `_bookmarks` 始终带数量，英文 `Favourites (12)` 过长。
- 关于页英文文案为 Legado 旧句（`This is an open source reading software newly developed by Kotlin…`），中文为「巡览万页，自在阅览。」。
- 工具箱：`x_browser_a_new_incognito` = `New incognito tab`；`x_browser_a_ad_block_on/off`、`x_browser_a_eye_protection_on/off` 英文带 on/off；`ad_block` 图标始终 `onSurface` 色。
- 净读（阅读页）底栏：每个工具键固定 40dp（玻璃 48dp）宽，标签 `wrapContentWidth(unbounded=true)` + `maxLines=1`，英文长词压到相邻键。
- 主页字标为 `drawable-xxhdpi/ic_ntp_logo.png`（「巡页」二字书法），所有语言共用。

### Agent 最终复述

1. 阅读列表底栏：长标签自动缩小字号（11sp→最低 9sp），单行完整显示，左右留边距；胶囊/指示器/滑动不变。
2. 阅读列表内置分组名按当前语言显示（英文 All/Local/Audio/Unread/Read…）；用户自建分组保持原名。
3. 收藏/书签切换控件：未选中只显示名称，选中才显示 `(n)`；四语同步。
4. 关于页英文 slogan 改为 `Attention is all you need.`；简体/繁体保留原句。
5. 工具箱英文改为 `New incognito` / `Eye protection` / `Ad blocking`（去掉 tab 与 on/off）；广告拦截开启时图标变强调色；中文文案不动。
6. 净读底栏工具文字：限制在各自格宽内、左右 2dp、字号 9sp、最多 2 行，不溢出；底栏高度随内容增长。
7. 主页字标：英文显示**非衬线**字标 **Xunye**（保持原大小写，最终采用 Calibri Bold，不描边）；简体/繁体仍显示「巡页/巡頁」；深浅色与隐藏规则不变。
8. 桌面应用名保持「英文 Xunye / 简体 巡页 / 繁体 巡頁」（现状即正确，不改为全语言固定）。
9. 长按快捷方式四个文案改为四语资源；英文为 `Bookmarks` / `New tab` / `Scan QR code` / `Reading list`。
10. Debug 包改为独立包名 `com.xunye.app.debug`，桌面名 `Xunye Debug` / `巡页 Debug` / `巡頁 Debug`，可与正式包同时安装。

### 任务下达者确认

- 2026-11-28：「确认。但是主页字体，改用更加稳重的英文字体」

### 红色问题判定

- 不涉及产品定位、核心流程、技术架构、数据/隐私、外部发布；仅为界面文案与布局收敛。
- 结论：非红色问题，由任务下达者当场确认。

## 2. 为什么做

英文文案普遍比中文长；上一轮只修了 5 处，实际走查仍发现底栏截断、分组名未翻译、切换控件拥挤、工具箱与净读底栏文字溢出、主页仍是中文字标等问题，需要一次性收口。

## 3. 本次范围

- 上述 1–10 项的布局与文案调整；内置分组名本地化；快捷方式本地化；debug 包名分离。
- 新增英文主页字标图片资源；中文资源移入中文限定目录。

不做：不改功能逻辑、不改中文/繁体文案（第 3 项除外，属结构性调整）、不翻译用户自建分组、不碰调试页、不发布。

## 4. 产品规则

- 任何语言下控件文字不得压到相邻控件或被截断；必要时缩小字号而不是裁字。
- 内置分组名视为界面文案（四语）；用户创建的分组名视为用户数据，永不翻译。
- 语言资源四份 key 必须一致（英/简/繁 TW/繁 HK），沿用 `docs/多语言规范.md`。
- 字标属品牌资产：英文 `Xunye`、中文「巡页 / 巡頁」，不得在中文界面显示拉丁字标。

## 5. 验收标准

- [ ] AC-01：英文阅读列表页底栏 `Reading list` 完整显示，不截断、不贴相邻格；字号不小于 9sp。
- [ ] AC-02：英文界面阅读列表分组标签显示 `All` / `Unread` / `Finished` 等本地化名称；用户自建分组仍显示原名；中文界面不变。
- [ ] AC-03：收藏/书签切换控件未选中只显示 `Favorites` / `Bookmarks`，选中显示 `Favorites (n)` / `Bookmarks (n)`；四语资源齐备。
- [x] AC-04：关于页英文 slogan 为 `Attention is all you need.`；简体保持「巡览万页，自在阅览。」，繁体保持原值（历史遗留，本次未改）。
- [ ] AC-05：工具箱英文显示 `New incognito` / `Eye protection` / `Ad blocking`，无 on/off、无 tab；广告拦截开启时图标为强调色，关闭恢复普通色。
- [ ] AC-06：净读底栏英文标签在各自格内换行（≤2 行）、不压相邻格、不被裁切；中文标签显示不变差。
- [ ] AC-07：英文主页显示 `Xunye` 字标；简/繁主页仍显示「巡页/巡頁」；深浅色着色、壁纸/横屏隐藏规则与改前一致。
- [x] AC-08：Aloha 与 systemWv 编译通过；`i18n_scan.py` FINDINGS=0；`i18n_keys.py` FILES_WITH_ISSUES=0。
- [x] AC-09：产出 Aloha debug APK，包内可查到英文/中文两组字标与新增字符串。
- [x] AC-10：桌面应用名英文为 `Xunye`、简体 `巡页`、繁体 `巡頁`（资源无改动；debug 包另加 Debug 后缀，见 AC-12）。
- [ ] AC-11：长按快捷方式文案随应用语言切换；英文为 `Bookmarks` / `New tab` / `Scan QR code` / `Reading list`，中文/繁体保持原有译法。
- [x] AC-12：debug 构建 `applicationId = com.xunye.app.debug`，桌面名带 Debug 后缀，可与正式包共存（不覆盖安装）。

## 6. 对话确认结果

- 2026-11-28：确认 7 条需求；主页字标字体要求改为「更加稳重」，经三轮候选后定为**非衬线 Calibri Bold**（保持 `Xunye` 原大小写，不改全大写），中文/繁体保留原字标。
- 2026-11-28 补充确认：桌面名保持「英文 Xunye / 中文巡页」；debug 包名 `com.xunye.app.debug`；debug 桌面名加 Debug 后缀；快捷方式英文用 `Bookmarks / New tab / Scan QR code / Reading list`。
