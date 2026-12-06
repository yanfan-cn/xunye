# PLAN-308：净读底栏短标签单行

## 1. 现状证据

`ReadBookMenuBarTool.kt`：`ToolButtonItem` 的标签 `fontSize=9.sp`、`maxLines=5`、
`softWrap=true`，宽度来自父级 `Modifier.width(48dp/40dp)` 减去左右 2dp；4 字标签在放大字体下
刚好超过可用宽度而折行。

## 2. 唯一方案

`ToolButtonItem` 内按标签字符数分支：

```kotlin
val compactLabel = button.description.length <= 4
Text(
    ...
    maxLines = if (compactLabel) 1 else 5,
    softWrap = !compactLabel,
    overflow = if (compactLabel) TextOverflow.Visible else TextOverflow.Ellipsis,
)
```

字号、行高、按键宽度、间距全部不动；单行标签居中，必要时向两侧空隙轻微溢出。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/book/read/ReadBookMenuBarTool.kt` | 标签单行策略 |
| `specs/logs/LOG-308.md` | 实施与验证记录 |

## 4. 数据合同

无。

## 5. 执行步骤

1. 加 `compactLabel` 判定与三个参数分支。
2. 编译；装 1.1 release 包后目视 10 个标签。

## 6. 测试与回退

- 编译：`assembleAlohaRelease` + `assembleSystemWvRelease`（本轮统一 release 构建）。
- 真机：开任意书 → 底栏 10 个标签单行；切英文长标签仍多行。
- 回退：删除分支，恢复 `maxLines=5`。
