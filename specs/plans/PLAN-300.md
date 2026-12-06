# PLAN-300：页面首帧卡住的主动恢复

## 1. 现状证据

| 事实 | 位置/证据 |
| --- | --- |
| 空白页标题已更新、资源已加载 | 2026-12-03 18:22 / 18:31 / 18:44 抓取 |
| 切后台再回前台即恢复 | 同上，两次复现 |
| 刷新无效 | 18:31 点刷新后仍黑屏 |
| 空白探针只在非 historyNav 注入 | `BrowserSessionScreen.kt:2418` 位于 `else` 分支 |
| 空白探针 1.2s 触发，未等 `readyState=complete` | `BrowserPageHealth.BLANK_PROBE_JS` |
| 恢复只有 invalidate | `AwContentsHostView.onHostResume()` |
| 探测到空白后只做一次 reload | `BrowserSessionScreen.onBlankPage` |

## 2. 唯一方案

### 2.1 判定

`BrowserPageHealth.BLANK_PROBE_JS` 改为：

- 延迟 2200ms；
- 要求 `document.readyState === 'complete'`；
- `document.visibilityState !== 'hidden'`；
- 文本 < 8 且无 `img/video/canvas/svg/iframe`，或 `body` 尺寸为 0；
- 仍通过 `BROWSESTH_BLANK:` console 前缀上报。

探针在页面完成时**无论是否前进/后退都注入**（只读，不改 DOM、不恢复滚动位置）。

### 2.2 恢复

- `AwContentsHostView.kickFrameLight()`：`onPause()` → `post { onResume(); invalidate() }`。
- `AwContentsHostView.kickFrameHeavy()`：`viewMethods.onDetachedFromWindow()` →
  `viewMethods.onAttachedToWindow()` → `onWindowVisibilityChanged(VISIBLE)` →
  `onPause()` → `post { onResume(); requestLayout(); invalidate() }`。
- `BrowserSessionHolder.kickActiveFrame(deep: Boolean)`：
  - `deep=false` 调轻量；
  - `deep=true` 先把 host 从 parent 摘下再按原 LayoutParams 挂回，再调重型。
- `BrowserSessionScreen.onBlankPage`：
  - 记录 `blankKickCount`（每个会话界面一份）；
  - `lastError == null` 且距离上次判定 > 1s；
  - 第 1 次：轻量踢帧；
  - 第 2 次：深度重建；
  - 第 3 次及以后：沿用 `shouldAutoReload` 的一次重载。

### 2.3 日志

- `Diag300`：`blank detect url=... body=... level=light|heavy`、`blank kick ...`、`blank still empty, reload`。

## 3. 数据合同

| 项 | 输入 | 输出 | 生命周期 |
| --- | --- | --- | --- |
| 空白判定 | 页面完成 + 探针 | `onBlankPage(url)` 回调 | 每次页面完成一次 |
| 恢复计数 | 当前会话界面 | 0/1/2 | 离开会话界面即重置 |
| 重载 | 第 3 次判定 | `reload()` | 每 URL 最多一次（SPEC-282） |

## 4. 改动范围

- `app/src/main/java/io/legado/app/browser/engine/BrowserPageHealth.kt`
- `app/src/main/aloha/java/io/legado/app/browser/engine/AwContentsHostView.kt`
- `app/src/main/java/io/legado/app/browser/engine/BrowserSessionHolder.kt`
- `app/src/main/java/io/legado/app/ui/browser/BrowserSessionScreen.kt`

不新增依赖、不新增字符串。

## 5. 执行步骤

1. 探针改造（延迟、readyState、body 尺寸）。
2. 探针在 historyNav 分支也注入。
3. `kickFrameLight/Heavy` + `kickActiveFrame`。
4. `onBlankPage` 改为三级恢复。
5. 编译 `:app:compileAlohaDebugKotlin`。
6. 构建 `:app:assembleAlohaDebug` 并安装自测。
7. 回填 LOG-300。

## 6. 验证

```text
.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
```

真机：复现黑屏后观察 2～3 秒内是否自动恢复；`adb logcat -s Diag300` 观察日志。

## 7. 回退

- 三个恢复方法互不依赖；把 `onBlankPage` 改回 `reload` 即回到 SPEC-282 行为。
- 探针改动只影响判定时机。

## 8. 风险

- 深度踢帧会短暂移除 WebView 视图，可能引起一次闪烁；仅在已判定空白时触发。
- 慢站点可能在 2.2 秒时仍无内容被误判；重载保底会让它重新加载一次。
- 若卡住的是渲染进程本身，踢帧可能仍无效；届时需要重启渲染进程（本轮不做）。
