# PLAN-301：首帧未绘制的像素级判定与可见性恢复

## 1. 现状证据

| 事实 | 位置/证据 |
| --- | --- |
| 黑屏时 DOM 有内容、布局尺寸正常 | 2026-12-03 19:05 `Diag123`：`dw/dh=360x652`，`img` 有 rect |
| 空白判定永远不命中 | `BrowserPageHealth.BLANK_PROBE_JS`：`text<8 && !media` 或 `body` 0×0 |
| 切到阅读界面再返回即恢复 | `specs/logs/adb-capture-300/after-back.png` |
| 轻量恢复缺可见性变化 | `AwContentsHostView.kickFrameLight()` 只有 `onPause/onResume` |
| 宿主窗口与视图像素可比对 | `AwContentsHostView.capturePreviewAsync()` 已用 PixelCopy |

## 2. 唯一方案

### 2.1 DOM 内容探针（新增 `BrowserPaintProbe`）

```js
(function(){try{var b=document.body;
var t=b?(b.innerText||'').trim():'';
var m=b?b.querySelector('img,video,canvas,svg,iframe'):null;
return JSON.stringify({r:document.readyState,sh:b?b.scrollHeight:0,t:t.length,m:m?1:0});}catch(e){return ''}})()
```

Kotlin 判定：`readyState !== 'loading'` 且（`sh >= 400` 或 `t >= 200` 或 `m == 1`）→ 有内容。

### 2.2 像素判定（`AwContentsHostView.sampleUniformAsync`）

- 复用 `capturePreviewAsync(maxWidthPx = 64)`；
- 遍历像素求 R/G/B 各自最小/最大值，并累加平均亮度；
- `max - min <= 2 && 平均亮度 <= 12` → 整块同色且接近纯黑（一帧都没上屏）。

### 2.3 触发与恢复（`BrowserSessionScreen`）

- 在 `onPageFinishedExtra` 里起一个 `scope.launch`：`delay(1200)` → 校验本次加载令牌 → 探针 → 采样 → 判定。
- 令牌：每次 `onPageFinishedExtra` 自增 `paintCheckToken`，异步回调只处理最新令牌。
- 前置条件（任一不满足即放弃）：`clientRef?.lastError == null`、`BrowserTabThumbnailStore.captureAllowed`
  （无标签页/我的 覆盖层）、宿主仍挂在窗口上、URL 仍是本次 URL、页面 `visibilityState` 非 hidden。
- 恢复级别（`paintKickCount` + `paintKickAt` 去抖 ≥1500ms）：
  - 0：`kickActiveFrame(deep = false)`；
  - 1：`kickActiveFrame(deep = true)`；
  - 2：`reload()` 一次（`paintRetryUrl` 记录，沿用 SPEC-282 的一次性限制）。
- 新页面开始加载时重置 `paintKickCount`/`paintRetryUrl`。

### 2.4 底层动作

- `AwContentsHostView.kickFrameLight()`：
  `viewMethods.onWindowVisibilityChanged(INVISIBLE)` → `onPause()` →
  `post { onWindowVisibilityChanged(VISIBLE); onResume(); postInvalidateOnAnimation() }`。
- `AwContentsHostView.kickFrameHeavy()`：在上面基础上再 `onAttachedToWindow()` + `requestLayout()`；
  `BrowserSessionHolder.kickActiveFrame(deep=true)` 负责摘下/挂回。

### 2.5 日志

`Diag301`：`paint stuck url=... sh=... t=... m=... level=0/1/2`、`paint recovered`、
`paint still stuck, reload`。

## 3. 数据合同

| 项 | 输入 | 输出 | 生命周期 |
| --- | --- | --- | --- |
| 内容探针 | 当前 URL | JSON | 每次页面完成一次 |
| 帧采样 | 宿主尺寸 | Bitmap(64px) | 同上，回调后回收 |
| 恢复计数 | 会话界面 | 0/1/2 | 新页面开始加载时重置 |
| 重载 | 第 3 级 | `reload()` | 每 URL 至多一次 |

## 4. 改动范围

- `app/src/main/java/io/legado/app/browser/engine/BrowserPaintProbe.kt`（新增）
- `app/src/main/java/io/legado/app/ui/browser/BrowserSessionScreen.kt`
- `app/src/aloha/java/io/legado/app/browser/engine/AwContentsHostView.kt`
- `app/src/systemWv/java/io/legado/app/browser/engine/AwContentsHostView.kt`（同签名空实现，保持两 flavor 可编译）

不新增依赖、不新增字符串。

## 5. 执行步骤

1. 新增 `BrowserPaintProbe`（探针 JS + 内容判定 + 单元测试）。
2. `AwContentsHostView` 增加 `sampleUniformAsync`，改写 `kickFrameLight/Heavy`。
3. `BrowserSessionScreen` 接入两阶段判定与三级恢复。
4. `:app:testAppDebugUnitTest --tests "*BrowserPaintProbe*"`。
5. 编译、构建、装机复现黑屏验证。
6. 回填 LOG-301。

## 6. 验证

```text
.\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache -Pksp.incremental=false
.\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache -Pksp.incremental=false
```

真机：复现黑屏后不切后台，观察是否 1.2～3 秒内自动出现内容；
`adb logcat -s Diag301` 确认判定输入与级别；正常页面确认不触发。

## 7. 回退

- 关掉触发点（`onPageFinishedExtra` 里的调度）即回到 SPEC-282 行为。
- 两个 `kickFrame*` 的可见性开关可单独回退，不影响其它调用方。

## 8. 风险

- PixelCopy 在极少数设备上可能失败；失败时按“未判定”处理，不做恢复。
- 整页同色的纯黑页面（例如全屏黑底播放器）可能与“未绘制”混淆；靠 DOM 内容 + 用户可见性条件收窄。
- 若卡住的是渲染进程本身，两级恢复可能仍无效，只能靠 reload 兜底。
