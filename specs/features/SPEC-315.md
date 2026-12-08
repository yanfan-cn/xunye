# SPEC-315 工具箱调整顺序崩溃修复

## 问题
工具箱 →「调整顺序」→ 长按拖动功能格，崩溃：
`IndexOutOfBoundsException: Index 17 out of bounds for length 14`
（`ArrayList.remove` ← `add(to.index, removeAt(from.index))`）。

## 根因
网格前 4 格是固定的书签/历史/下载/设置，拖拽回调的 `from/to.index` 是网格下标（含这 4 格），
而 `order` 只有 14 个功能 id；直接当 order 下标使用就越界。

## 产品规则
1. 拖拽只在功能格之间生效，固定 4 格不参与排序。
2. 越界/落在固定区的拖拽直接忽略，不改变顺序、不崩溃。
3. 调整后的顺序仍持久化到 `BrowserToolboxPrefs`。

## 验收
- AC1：编辑态拖动任意功能格，顺序正确变化并保存。
- AC2：把功能格拖到固定 4 格区域，不崩溃、顺序保持。
- AC3：新增单测覆盖下标换算（网格下标 - 4）。
