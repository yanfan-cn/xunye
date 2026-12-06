# PLAN-305：屏蔽三键栏按机型/方向取宽度

## 1. 现状证据

- `BrowserSessionScreen` 屏蔽栏外层：
  ```kotlin
  Column(
      modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth(BrowserUiTokens.PickBarWidthFraction)   // 0.30
          .padding(bottom = floatingBottomPad)
          .padding(top = floatingChromeTopGap),
  )
  ```
  手机与平板共用，没有方向/机型分支。
- 1.0.7 版本该处为 `.fillMaxWidth().padding(horizontal = PagePaddingH).padding(bottom/top)`。
- 同文件已有 `phoneSplitChrome = !tabletEmbedded && phoneUsesSplitWebChrome(portrait)`，
  可直接作为「手机竖屏」判据，无需新增状态。

## 2. 唯一方案

在屏蔽栏外层按 `phoneSplitChrome` 二选一：

- 真（手机竖屏）：`fillMaxWidth()` + 左右 `PagePaddingH`（16dp）；
- 假（手机横屏 / 平板）：`fillMaxWidth(PickBarWidthFraction)`（30%）。

高度、`padding(bottom/top)`、`pickBarReserve` 不变。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `ui/browser/BrowserSessionScreen.kt` | 屏蔽栏宽度按 `phoneSplitChrome` 分支 |

不改 `BrowserUiTokens.PickBarWidthFraction`，不改 `pickBarReserve`。

## 4. 数据合同

无。纯布局。

## 5. 执行步骤

1. 在 `if (pickMode)` 块内定义宽度 modifier（竖屏铺满 + 16dp；否则 30%）。
2. 替换原 `.fillMaxWidth(PickBarWidthFraction)`。
3. 编译；真机横竖屏、手机/平板目视三键栏与底部留白。

## 6. 测试与回退

- 命令：
  ```text
  .\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
  .\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
  ```
- 真机：手机竖屏/横屏、平板各进一次多选屏蔽（SPEC-305 §8）。
- 回退：恢复 `.fillMaxWidth(PickBarWidthFraction)` 单行。
