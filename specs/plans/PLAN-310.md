# PLAN-310：浏览器设置说明精简与文案调整

## 1. 现状证据

`BrowserConfigScreen.kt` 的 5 个 `SwitchSettingItem` 都带 `description`；
其中搜索记录小字为 `x_settings_show_search_history_desc`，四语言各一份。

## 2. 唯一方案

- 删除 4 个 `description = stringResource(...)` 参数：
  `x_settings_hide_browser_bar_on_scroll`、`x_settings_restore_last_page`、
  `x_settings_continue_last_page`、`x_settings_video_player_prompt`。
- 修改 4 个语言目录里的 `x_settings_show_search_history_desc`：
  - values-zh：搜索栏显示最近5条记录
  - values-zh-rTW / values-zh-rHK：搜尋欄顯示最近 5 條記錄
  - values：Show the last 5 records in the search bar
- 相关旧字符串保留（release 资源压缩会剔除未引用项）。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/config/browserConfig/BrowserConfigScreen.kt` | 去掉 4 处 description |
| `res/values/strings_x_settings.xml` | 英文新文案 |
| `res/values-zh/strings_x_settings.xml` | 简中新文案 |
| `res/values-zh-rTW/strings_x_settings.xml` | 繁中新文案 |
| `res/values-zh-rHK/strings_x_settings.xml` | 繁中新文案 |
| `specs/logs/LOG-310.md` | 实施记录 |

## 4. 数据合同

无（仅展示文案）。

## 5. 执行步骤

1. 改设置页 4 处。
2. 改 4 个语言资源。
3. 编译；出包后三语目视。

## 6. 测试与回退

- 编译与出包见 PLAN-311。
- 真机：简/繁/英设置页确认小字消失、搜索记录文案正确、开关可切换。
- 回退：恢复 description 与旧文案。
