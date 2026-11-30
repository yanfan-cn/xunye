# PLAN-276：英文模式界面收口

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-276.md`](../features/SPEC-276.md) |
| 日期 | 2026-11-28 |
| 分支/提交 | `main`（工作区含 SPEC-270–275 未提交改动） |
| 结果目标 | 6 处英文界面适配 + 内置分组名本地化 + 英文主页字标 |

## 1. 现状证据

| 位置 | 现状 |
| --- | --- |
| `ui/main/MainScreen.kt:135` | `MainNavigationTabMinWidth = 76.dp`；底栏标签 `labelSmall` 11sp、`maxLines=1`、`Ellipsis` |
| `ui/main/MainScreen.kt:974` | 悬浮底栏标签；`:858` 横屏侧栏标签同款 |
| `data/entities/BookGroup.kt:52` | `getManageName()` 已有内置 id→`R.string.*` 映射，但未用于分组标题 |
| `ui/main/bookshelf/{BookGroupUi,BookshelfScreen,BookItem,GroupManageSheet}.kt` | 分组标题直接显示 `groupName`（数据库中文种子） |
| `ui/browser/BrowserBookmarksScreen.kt:1001` | 段标签始终带 `(n)` |
| `res/values/strings.xml:168` | 英文 `about_description` 为 Legado 旧句 |
| `res/values/strings_x_browser_a.xml:27,34-37` | `New incognito tab`、`Ad blocking · on/off`、`Eye protection · on/off` |
| `ui/browser/BrowserToolboxSheet.kt:554` | `ad_block` tint 恒为 `onSurface` |
| `ui/book/read/ReadBookMenuBarBottom.kt:262` | 工具键固定 40/48dp，文字 `wrapContentWidth(unbounded)`、`maxLines=1` |
| `res/drawable-xxhdpi/ic_ntp_logo.png` | 「巡页」书法字，所有语言共用 |

## 2. 方案

### 2.1 主底栏标签自适应（AC-01）

- `MainScreen` 抽出 `BottomBarLabel(text)`：`Text` + `onTextLayout`（`didOverflowWidth` 时 0.5sp 递减，下限 9sp），
  `maxLines=1`、`softWrap=false`、`textAlign=Center`、`Modifier.fillMaxWidth().padding(horizontal=2.dp)`、`overflow=Ellipsis` 兜底。
- 悬浮底栏与横屏侧栏两处统一使用。

### 2.2 内置分组名本地化（AC-02）

- `BookGroup.Companion` 新增 `builtInNameRes(groupId): Int?`（复用现有 `R.string.all/audio/local/...` 映射）；
  `getManageName()` 改为基于该函数；新增 `getDisplayName(context)`：内置分组取本地化名，用户分组取 `groupName`。
- `BookGroupUi` 增加 `nameRes: Int?`（由 `toBookGroupUi()` 填充）；新增 `@Composable BookGroupUi.displayName()`。
- 替换显示点：`BookshelfScreen`（分组页签、展开菜单、当前分组标题）、`BookItem`（分组卡片 3 处）、
  `MainScreen` 分组菜单、`GroupManageSheet`（内置分组标题用本地化名、不再重复显示副标题）。
- `BookshelfViewModel.buildTitle()` 用 `group.getDisplayName(context)`（VM 已有 `context`）。
- 用户自建分组（groupId > 0）不受影响。

### 2.3 收藏/书签切换控件（AC-03）

- `strings_x_browser_c.xml` 四语：`x_browser_c_segment_favorites`/`_bookmarks` 改为不带数字；
  新增 `x_browser_c_segment_favorites_count`/`_bookmarks_count`（`%1$d`）。
- `BrowserBookmarksScreen` 按 `selected` 选择带/不带数量的文案。

### 2.4 关于页 slogan（AC-04）

- `values/strings.xml` 的 `about_description` 改为 `Attention is all you need.`；`values-zh-rCN`/`rTW`/`rHK` 不动。

### 2.5 工具箱文案与广告拦截高亮（AC-05）

- `strings_x_browser_a.xml`（英文）：`x_browser_a_new_incognito` → `New incognito`；
  `ad_block_on/off` 同为 `Ad blocking`；`eye_protection_on/off` 同为 `Eye protection`（中文保持开/关）。
- `BrowserToolboxSheet`：`ad_block` 开启时 `tint = primary`、`iconFilled = true`，关闭恢复 `onSurface`。

### 2.6 净读底栏标签（AC-06）

- `ReadBookMenuBarBottom`：工具键由固定 `width(40/48dp)` 改为 `Modifier.weight(1f)`（每行等分，按钮本身仍 40/48dp 居中）。
- `ToolButtonItem`：标签 `Modifier.fillMaxWidth().padding(horizontal = 2.dp)`、`fontSize = 9.sp`、`lineHeight = 11.sp`、
  `maxLines = 2`、`textAlign = Center`、`overflow = Ellipsis`；按钮与标签整体居中。

### 2.7 主页英文字标（AC-07）

- 用 Calibri Bold（非衬线）生成透明底黑色 `Xunye` 字标 PNG（高 400px，保持原大小写），作为 `drawable-xxhdpi/ic_ntp_logo.png`。
- 原「巡页」PNG 复制到 `drawable-zh-xxhdpi/ic_ntp_logo.png`（简/繁中文均命中；繁中字标仍为简体字形，与改前一致，记入 Log 未完成项）。
- `BrowserNtpScreen` 逻辑不变（`ColorFilter.tint` 着色、显示/隐藏条件沿用）。

## 3. 改动范围

- `ui/main/MainScreen.kt`、`ui/main/bookshelf/{BookGroupUi,BookshelfScreen,BookItem,GroupManageSheet,BookshelfViewModel}.kt`
- `data/entities/BookGroup.kt`
- `ui/browser/{BrowserBookmarksScreen,BrowserToolboxSheet}.kt`
- `ui/book/read/{ReadBookMenuBarBottom,ReadBookMenuBarTool}.kt`
- `api/ShortCuts.kt`（快捷方式四语文案）
- `res/values/strings.xml`、`res/values/strings_x_browser_a.xml`、`res/values/strings_x_browser_c.xml`、`res/values/strings_x_misc.xml`（各 4 语言）
- `res/drawable-xxhdpi/ic_ntp_logo.png`、新增 `res/drawable-zh-xxhdpi/ic_ntp_logo.png`
- `app/build.gradle.kts`（debug `applicationIdSuffix = ".debug"`）
- `app/src/debug/res/values*/strings.xml`（Debug 桌面名）

### 3.1 桌面名与快捷方式（AC-10/11）

- 桌面名资源保持：`values/` = `Xunye`、`values-zh-rCN` = `巡页`、`values-zh-rTW/rHK` = `巡頁`；不做运行期替换（静态 label 无法跟随应用内语言）。
- `ShortCuts` 四个标签改 `context.getString(R.string.x_misc_shortcut_*)`；`MainActivity` 在 `onCreate`/`onConfigurationChanged` 已重建快捷方式，切语言后自动刷新。

### 3.2 Debug 包名（AC-12）

- `buildTypes.debug.applicationIdSuffix = ".debug"` → `com.xunye.app.debug`；FileProvider/authorities 均用 `${applicationId}` 占位，自动跟随；代码无硬编码包名。
- debug 源集覆盖 `app_name`：`Xunye Debug`（en）/`巡页 Debug`（zh-CN）/`巡頁 Debug`（zh-TW、zh-HK），分享接收器 label 同步。
- 代价：与现有 `com.xunye.app` debug 包不兼容，需先卸载旧 debug 包；数据独立。

## 4. 验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01 | 代码审查自适应逻辑 + 编译；真机待验 |
| TC-02 | AC-02 | 代码审查内置 id→资源映射；`grep` 确认显示点已替换；真机待验 |
| TC-03 | AC-03 | 资源值检查（四语）+ 代码分支审查 |
| TC-04 | AC-04 | `grep about_description` |
| TC-05 | AC-05 | 资源值 + 代码 tint 分支审查；真机待验 |
| TC-06 | AC-06 | 代码审查宽度/行数/字号；真机待验 |
| TC-07 | AC-07 | `aapt2 dump resources` 查两组 `ic_ntp_logo`；真机待验 |
| TC-08 | AC-08 | `compileAlohaDebugKotlin` + `compileSystemWvDebugKotlin`；`tools/i18n_scan.py`；`tools/i18n_keys.py` |
| TC-09 | AC-09 | `assembleAlohaDebug` 产出 APK 并检查 |

## 5. 风险与回退

| 风险 | 处理 |
| --- | --- |
| 底栏 9sp 仍偏小 | 记录实测；必要时改标签缩写（需再次确认） |
| 分组名变长导致页签滚动 | `AppTabRow` 本就可横向滚动，不裁字 |
| 净读底栏两行导致高度增加 | 仅菜单层高度自适应，正文布局不受影响 |
| 字标字体观感 | 资源图片可单独替换，不影响逻辑 |
| 无真机 | 只做编译/资源/单测级验证，视觉由操作者验收 |

回退：按文件 `git checkout -- <file>`；删除新增 `drawable-zh-xxhdpi` 目录即可恢复中文全语言字标。
