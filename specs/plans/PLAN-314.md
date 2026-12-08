# PLAN-314

## 现状证据
- `BrowseStoreBackup.MAX_BOOKMARKS = 1000`，`BrowseStore` 写入 `take(MAX_BOOKMARKS)`、
  `capacityLeft()` 按 1000 计算。
- 分段控件在选中项显示 `x_browser_c_segment_*_count`。

## 方案
1. `MAX_BOOKMARKS = Int.MAX_VALUE`，写入不再截断；`capacityLeft()` 恒为可用。
2. 导入 sink 保持写入 `BrowseStore`（收藏树），不触碰阅读书签。
3. 分段控件固定用无数量文案。

## 验证
- 单测：`BrowserBookmarkHtmlImport*` 既有用例；编译 + 构建。
- 真机：导入 ≥1000 条文件检查条数与收藏列表。
