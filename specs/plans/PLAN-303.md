# PLAN-303：标签页缩略图按截图像素比例绘制

## 1. 现状证据

| 事实 | 位置/证据 |
| --- | --- |
| 缩略图位图为 360×652（比例 0.552） | 设备 `files/tab_thumbs/*.webp`；`Diag124` 记录 `1080x1956 -> 360x652` |
| 卡片固定 0.75 比例 | `BrowserTabsScreen.kt` `aspectRatio(thumbAspect)`，手机竖屏 `0.75f` |
| 图片被裁切 | 同文件 `contentScale = ContentScale.Crop` |
| 缩放链路本身等比 | `AwContentsHostView.downscaleOrNull` 按宽度等比 |

## 2. 唯一方案

- 卡片内先取 `preview`，按位图计算 `bitmapAspect = width / height`；
- 合法范围 `0.3f..3f`，超出或没有位图时回退到现有 `thumbAspect`（手机竖屏 0.75 / 平板与横屏按屏幕比例）；
- 缩略图区域 `aspectRatio(effectiveAspect)`，`ContentScale.Crop` 保留（此时比例已一致，不产生裁切）。

## 3. 数据合同

| 项 | 输入 | 输出 | 生命周期 |
| --- | --- | --- | --- |
| 卡片比例 | `preview` 位图尺寸 | `0.3f..3f` 或回退值 | 组合期计算 |

无持久化变化。

## 4. 改动范围

- `app/src/main/java/io/legado/app/ui/browser/BrowserTabsScreen.kt`（`BrowserTabCard` 一处比例计算）

## 5. 执行步骤

1. 在 `BrowserTabCard` 内计算 `effectiveAspect`。
2. 用 `effectiveAspect` 替换 `aspectRatio(thumbAspect)`。
3. 编译、构建、装机看普通/无痕两个分段。

## 6. 验证

```text
.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
```

真机：标签页里对比卡片预览与页面截图，比例一致、无上下裁切。

## 7. 回退

改回固定 `thumbAspect` 即可。

## 8. 风险

- 有图卡片会比无图卡片更高，网格会出现高度不一致；这是为“不裁切”付出的代价。
