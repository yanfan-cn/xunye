# PLAN-275：多语言显示适配与语言入口

| 项目 | 内容 |
| --- | --- |
| Spec | [`../features/SPEC-275.md`](../features/SPEC-275.md) |
| 日期 | 2026-11-28 |
| 分支/提交 | `main` @ `50fb022`（工作区含 SPEC-270–274 未提交改动） |
| 结果目标 | 英文模式下 5 处界面适配 + 引导页语言入口 + 默认语言验证 |

## 1. 现状证据

| 位置 | 现状 |
| --- | --- |
| `ui/browser/BrowserNtpScreen.kt:1026` | 两组控件，左组 `weight(1f)`，组间 0 间距 |
| `ui/browser/BrowserNtpScreen.kt:1957` | `NtpActionChip` 高 32dp |
| `ui/browser/BrowserNtpScreen.kt:1577` | `NtpGlassIcon` 用 `ControlMedium`=36dp，图标 22dp |
| `ui/browser/BrowserBookmarksScreen.kt:1038` | 段字号 13sp，`maxLines=1` |
| `ui/browser/BrowserToolboxSheet.kt:844` | 标签 `maxLines=2` + `Ellipsis`，格高固定 `ToolboxCellHeight` |
| `ui/browser/BrowserTabsScreen.kt:270` | 分段控件 `fillMaxWidth(0.5f)`，字号 13sp |
| `ui/browser/BrowserReaderModeMenu.kt:82` | 英文 `Auto-open clean-read mode` |
| `feature/onboarding/OnboardingScreen.kt:97` | 底部仅右下「下一步」 |
| `data/repository/AppLocaleRepository.kt` | auto/zh/tw/en 已实现，默认 `auto` |

## 2. 方案

### 2.1 主页四键（AC-01/02）

- `BrowserNtpScreen`：搜索框下改为单一 `Row`，`horizontalArrangement = Arrangement.spacedBy(4.dp)`；
  - AI/无痕芯片保持 `NtpActionChip`，高 32dp；
  - 扫码/搜索改为 32dp 圆形（`ControlSmall`/显式 32.dp），图标 18dp；
  - 左组 `Modifier.weight(1f, fill = false)` + `padding(end = 4.dp)`，保证任何语言下与右组至少 4dp。
- 结果：四键同高 32dp，相邻 ≥4dp。

### 2.2 书签切换控件（AC-03）

- `BookmarksModeSegmentedControl`：段字号 13sp → 12sp，`softWrap=false`、`maxLines=1`，并用
  `Text` + `onTextLayout` 自适应降字号（最低 10sp）保证 `Favourites (12)` 不溢出。

### 2.3 工具箱（AC-04）

- `ToolboxCell`：去掉 `maxLines`/`Ellipsis`，改为允许换行的 `Text`（`maxLines = 3`，`softWrap = true`），
  单元格高由固定 `ToolboxCellHeight` 改为 `heightIn(min = ToolboxCellHeight)`，让网格行随内容增高。

### 2.4 净读菜单文案（AC-05）

- `values/strings_x_browser_c.xml` 的 `x_browser_c_auto_reader_mode` 英文改为 `Auto mode`；中文不动。

### 2.5 标签页顶部控件（AC-06）

- `BrowserTabsScreen`：宽度 50% → 内容自适应（`widthIn(max = 260.dp)`，`fillMaxWidth(0.6f)` 取舍），
  字号保持 13sp，`maxLines=1`；确保两个分段不溢出。

### 2.6 引导页语言入口（AC-07）

- `OnboardingContract`：`OnboardingUiState` 增加 `language`；新增 `OnboardingIntent.SetLanguage(value)`；
  `OnboardingEffect.RecreateUi`（语言变了需要重建 Activity）。
- `OnboardingViewModel`：注入 `AppLocaleGateway`，观察 `language`；`SetLanguage` 调 `setLanguage`，
  并发出重建信号（沿用 `MainActivity`/`BaseComposeActivity` 既有的 locale 变化处理）。
- `OnboardingScreen`：底部行改为 `SpaceBetween`，左侧 `Language` 文本按钮 + 弹 `AppAlertDialog`/底部面板
  四项；**只在第 1 页显示**。
- 标签固定字面量 `Language`（不翻译）。

### 2.7 默认语言验证（AC-08）

- 新增单测 `AppLocaleRepositoryTest`：`auto` → 空 LocaleList；`languageForLocaleList(空)` = `auto`；
  `en` → `Locale.ENGLISH`；`tw` → `Locale.TRADITIONAL_CHINESE`；非中文系统 locale（`Locale.JAPANESE`）→ `auto`
  且资源回退英文。

### 2.8 长期规范（AC-09）

- 新建 `docs/多语言规范.md`；SPEC-274/275 引用。

## 3. 改动范围

- `app/src/main/java/io/legado/app/ui/browser/{BrowserNtpScreen,BrowserBookmarksScreen,BrowserToolboxSheet,BrowserTabsScreen,BrowserReaderModeMenu}.kt`
- `app/src/main/java/io/legado/app/feature/onboarding/{OnboardingScreen,OnboardingViewModel,OnboardingContract}.kt`
- `app/src/main/res/values/strings_x_browser_c.xml`（`Auto mode`）
- 新增 `app/src/test/java/io/legado/app/data/repository/AppLocaleRepositoryTest.kt`
- `docs/多语言规范.md`

## 4. 验证

| 编号 | 对应 AC | 方法 |
| --- | --- | --- |
| TC-01 | AC-01/02 | 代码审查：四键高度 32dp、`spacedBy(4.dp)`；`compileAlohaDebugKotlin` 通过 |
| TC-02 | AC-03 | 代码审查 + 英文长标签 `Favourites (12)` 自适应逻辑；真机待验 |
| TC-03 | AC-04 | 代码审查：无 `Ellipsis`、`heightIn(min=...)`；真机待验 |
| TC-04 | AC-05 | `grep` 资源值 + 扫描；真机待验 |
| TC-05 | AC-06 | 代码审查控件宽度；真机待验 |
| TC-06 | AC-07 | 编译 + 真机待验（语言切换需设备） |
| TC-07 | AC-08 | `testAlohaDebugUnitTest --tests AppLocaleRepositoryTest` |
| TC-08 | AC-09 | 文件存在 + 引用 |
| TC-09 | AC-10 | `assembleAlohaDebug` 产出 APK |

## 5. 风险与回退

| 风险 | 处理 |
| --- | --- |
| 引导页语言切换需要 Activity 重建 | 用现有 locale 变化链路；最坏回退为「重启后生效」并记录未验证 |
| 四键改 32dp 后点击热区变小 | 保持 ≥32dp 且不改变触控逻辑；真机手感由操作者验收 |
| 工具箱行高变化影响滚动位置 | 仅高度自适应，不改排序/编辑逻辑 |
| 无真机 | 只做编译 + 单测；视觉验收由操作者完成 |

回退：按文件 `git checkout -- <file>`；删除新增单测与文档。
