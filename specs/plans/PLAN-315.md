# PLAN-315

## 现状证据
- `BrowserToolboxSheet` 编辑态 `rememberReorderableLazyGridState` 回调直接把网格下标用于 `order`；
  网格固定前置 4 格（`ToolboxShortcutCells`）。

## 方案
1. 常量 `ToolboxFixedLeadingCells = 4`；回调先减去该偏移，越界即忽略。
2. 单测：下标换算（0..3 → 忽略；4..17 → 0..13）。

## 验证
- 编译 + 单测 + 构建；真机拖动功能格与拖到固定区。
