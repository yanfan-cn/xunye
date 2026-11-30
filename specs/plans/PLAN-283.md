# PLAN-283：净视重嗅探、听视频、第三方播放器与截图修复实施计划

## 1. 基本信息

| 项目 | 内容 |
| --- | --- |
| Plan ID | PLAN-283 |
| 对应 Spec | [`../features/SPEC-283.md`] |
| 状态 | Ready |
| 执行人 | AO |
| 工作分支 | main |
| 基线提交 | `50fb022`（工作区含未提交 SPEC-272~281 改动） |
| 对应 Log | [`../logs/LOG-283.md`] |
| 最后更新 | 2026-11-30 |

## 2. 现状与证据

- 当前入口：`BrowserVideoOfferBus.publish`（`BrowserVideoOffer.kt:42-101`）；`onMainFrameLoadStarted` 清空（`BrowserSessionScreen.kt:2079-2092`）；`onPageFinishedExtra` 注入视频钩子（`:2320-2327`）；播放器更多菜单（`BrowserVideoPlayerScreen.kt:902-1034`）；截图（`:1094-1124`）。
- 可复用能力：`BrowserVideoOfferBus.clear/classifyPlayableUrl`、`BrowserVideoPlaybackService.startAudio`（已有 headless 音频）、`ImageSaveUtils.saveImageToGallery`、Media3 `DefaultDataSource` 支持 content/file。
- 当前缺口：无页面代次、选集不过滤、无“听视频”、播放器未导出、截图 PixelCopy 目标是全屏 SurfaceView 尺寸且直写公共 Pictures。
- 已验证命令：`adb devices -l` 无设备；未运行 Gradle。
- 未验证：真机外部 chooser、截图比例、相册即时性、后台音频锁屏。

## 3. 方案与边界

开工授权继承自 Spec：2026-11-30 操作者回复“确认”；导出别名/听视频离开豁免已按 SPEC-283 红色问题记录批准；不扩大范围。

采用方案：OfferBus 增加 `beginPage(sessionKey,pageUrl)` 代次与 `publish(offer, sessionKey)` 归属校验；Session 在加载开始/完成/SPA URL 变化时推进代次并重扫 `<video>/<source>`；所有列表按当前页过滤。播放器菜单新增“听视频”，调用现有音频服务并带当前进度；Activity 生命周期在 `audioOnlyActive` 时跳过 stop。新增导出 `activity-alias` 与 URI 解析，复用同一播放器；`onNewIntent` 通过 Compose state + `key(url)` 重建。截图改为按当前选中视频轨的编码尺寸/旋转生成 dest bitmap，PixelCopy 后按需旋转，再后台压缩并用 `ImageSaveUtils` 写 MediaStore。

改动范围：

| 模块或目录 | 计划改动 | 保持不变 |
| --- | --- | --- |
| `BrowserVideoOffer.kt` | 页面代次/归属/publish 重载 | 去重/rank/分类 |
| `BrowserSessionScreen.kt` | 清空/重扫/过滤/SPA | 播放器胶囊样式、通知 |
| `BrowserAwContentsClient`（两 flavor） | `doUpdateVisitedHistory` 回调 | 现有 pageStarted/Finished |
| `BrowserVideoPlayerScreen.kt` | 听视频菜单、选中轨尺寸、截图调用 | 手势/清晰度/下载/投屏 |
| `BrowserVideoPlaybackService.kt` | 起始进度、无音轨、通知文案 | 现有音频/暂停/±15s |
| `BrowserVideoPlayerActivity.kt` | 外部 intent、onNewIntent、生命周期守卫 | 内部 extras 入口 |
| `BrowserVideoCapture.kt` | 比例/旋转/后台相册 | 失败提示 |
| `AndroidManifest.xml` | 导出 alias + filters | 内部 Activity exported=false |
| 字符串 | 4 locale 新文案 | 现有文案 |

关键合同：

- `beginPage` 清空并递增 `generation`；`publish` 携带生成号，非当前代次/会话丢弃。
- 重扫只读 DOM，不上传；最多扫描 200 个节点。
- 外部 URI 白名单 `http/https/content/file`；MIME/后缀判定；不导出内部 Activity。
- 听视频起始位置 `Long`，0 表示从头；服务在 prepare 后 seek。
- 截图：`captureWidth/Height` 为编码尺寸，`rotationDegrees` 0/90/180/270；长边 ≤2560；输出 JPEG 质量 92。
- 安全：外部 intent 不读取任意 extras 头；不把媒体 URL 当 Referer；content URI 只依赖调用方授权。

明确不做：不改网页 HTML5 播放器；不做通用浏览器；不改投屏/下载。

## 4. 执行步骤

| 步骤 | 目标结果 | 涉及模块 | 前置依赖 | 完成证据 |
| --- | --- | --- | --- | --- |
| 1 | OfferBus 代次/归属 + 单测 | Offer.kt/Test | 无 | 单测 |
| 2 | Session 清空/重扫/过滤/SPA | Session + 两 Client | 1 | 编译 |
| 3 | 听视频服务/菜单/生命周期 | Screen/Service/Activity | 无 | 编译/人工 |
| 4 | 外部 alias/解析/onNewIntent | Manifest/Activity | 3 | `am start`（无设备则记录） |
| 5 | 截图比例/旋转/MediaStore | Capture/Screen/ImageSaveUtils | 无 | 单测/编译 |
| 6 | 文案四语 | strings_x_browser_d* | 3-5 | i18n 检查 |
| 7 | 回归与构建 | 全模块 | 1-6 | 单测、assembleAlohaDebug |

并行策略：1→2 串行；3/5 可并行；4 依赖 3；6 随代码。

## 5. 测试与验收计划

| ID | 对应 AC/风险 | 验证方法与命令 | 通过标准 | 失败时用户看到什么 |
| --- | --- | --- | --- | --- |
| TC-01 | AC-01/02 | OfferBus 单测 + 人工 | 旧代次丢弃、同站不同页隔离 | 不显示旧视频 |
| TC-02 | AC-03/04 | 编译 + 人工 | 听视频从当前进度、后台不停 | 无音轨提示 |
| TC-03 | AC-05/06 | `adb shell am start -a VIEW ...` | chooser/直达、替换不叠加 | 明确失败提示 |
| TC-04 | AC-07/08/09/10 | 单测比例函数 + 真机相册 | 比例正确、1 秒内可见 | 截图失败提示 |
| TC-05 | 回归 | `compileAlohaDebugKotlin` + 人工 | 原播放/下载/投屏不变 | 记录未验证 |

人工需真机；无设备时 AC-01~10 真机部分标未验证。

## 6. 风险、回退与停止条件

| 风险 | 触发信号 | 预防/处理 | 回退方式 |
| --- | --- | --- | --- |
| 过滤过严无视频 | 正常页面胶囊消失 | 代次只挡旧发布；归属保留 host 兼容 | 回退过滤 |
| 外部 Activity 被滥用 | 任意 App 调起 | 白名单 scheme/后缀、不导出内部 | 移除 alias filter |
| 听视频被生命周期杀掉 | 刚点就停 | `isAudioOnlyActive` 守卫 + 单测/人工 | 关闭入口 |
| 截图仍变形 | 输出比例不符 | 编码尺寸 dest + 旋转 + 单测 | 保留旧截图路径 |
| MediaStore 失败 | 相册无图 | 明确失败；不写 0 字节 | 回退文件写入+扫描 |

出现红色问题/需求变化/方案不可行时暂停上报。

## 7. 完成门禁

- [ ] 步骤有证据；未完成项明确；
- [ ] AC 有 TC；
- [ ] 失败不静默；
- [ ] 自动测试/人工验证已定义；
- [ ] 回退可执行；
- [ ] 不确定性已确认；
- [ ] Spec 已记录确认与批准；
- [ ] Log 已建立并持续更新。

## 8. 实际偏差（实施后回填）

- 与计划不同：截图 PixelCopy 目标改为编码宽高并在复制后旋转（避免竖拍二次变形）；外部播放使用导出 `activity-alias` 而非导出内部 Activity。
- 原因与影响：更符合 ExoMedia 的 SurfaceView view-scale 实现；攻击面更小。
- 是否影响 Spec/AC：不影响，细化 AC-07/AC-05 实现。
- 最终提交：未提交；Aloha debug `巡页2.7.0-beta.apk`（code 312）已构建。
