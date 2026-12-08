# PLAN-318

## 现状证据
- `visibleTabs = tabs.filter { ... }`（管理器按创建顺序追加，旧的在前）。
- `TabCard` 的 `effectiveAspect` 优先取位图自身比例（SPEC-303），否则按屏幕比例（SPEC-081/182）。

## 方案
1. `visibleTabs` 使用 `asReversed()`。
2. `effectiveAspect` 改为四形态固定值；删除预览比例分支，图片保持 `ContentScale.Crop`。

## 验证
- 编译 + 构建；真机四种形态比例与排序。
