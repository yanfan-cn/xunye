# PLAN-322：README 多语言版本

对应 Spec：[`../features/SPEC-322.md`](../features/SPEC-322.md)

## 1. 现状证据

- `README.md`（172 行）：简体中文，结构为 H1 标题 → 居中图标 `<p align="center"><img ... width="160">` → 简介段落 → 要点列表 → 实机截图（手机 / 平板，多个表格）→ 技术底座（表格）→ 主要功能（7 个 H3 小节）→ 本机构建与安装（代码块）→ 下载 → 开源许可 → 免责声明 → 开发文档入口（表格 + 开发流程代码块）→ 状态。
- 所有截图使用仓库内相对路径 `docs/readme-shots/...`，只要新文件位于仓库根目录即可复用，无需复制图片。
- GitHub 不执行 README 中的 JavaScript，无法原地切换语言；业界通行做法是多个 README 文件互链。GitHub 默认只展示 `README.md`。
- 工具链：`python` 3.12 + OpenCC 已可用（`tools/zh_hant.py` 与 `tools/zh_hant_assets.py` 依赖），可用于繁体初稿转换与后续校对。
- 术语来源：`docs/多语言规范.md` 第 5 节术语表与 `upstream/Xunye/app/src/main/res/values*/strings_x_*.xml` 现有英文用词（`Video capsule`、`Novel reader` 等）。

## 2. 方案（唯一方案）

1. 在 `README.md` 图标 `<p align="center">` 块之后新增一行居中切换入口：

   ```html
   <p align="center">
     <b>简体中文</b> | <a href="README.zh-TW.md">繁體中文</a> | <a href="README.en.md">English</a>
   </p>
   ```

   不新增文件、不引入图片徽章，保持纯文本外观与原排版一致。

2. 新建 `README.zh-TW.md`：以 `README.md` 为唯一来源逐段翻译，标题、表格、图片、链接位置一一对应；切换行中「繁體中文」为加粗纯文本。转换策略：
   - 先用 OpenCC `s2twp` 生成初稿（脚本一次性调用，不写入仓库工具链）；
   - 逐条对照术语表：巡頁、淨讀、淨視、書籤、章節；
   - 人工检查常见简体字残留与转换器误改（如「軟件/軟體」「設置/設定」「後台/背景」等），按台湾用语修正。

3. 新建 `README.en.md`：人工逐段翻译。固定术语：净读 = **Reader mode**，净视 = **Video capsule**，巡页 = **Xunye**，净视胶囊 = **Video capsule**。代码块、命令、URL、APK 文件名、`com.xunye.app` 等保持原样。

4. 三份文件保持同一锚点顺序，图片 alt 文案随语言翻译，路径不变。

## 3. 改动范围

| 文件 | 动作 |
| --- | --- |
| `README.md` | 仅在图标块后新增一行切换入口 |
| `README.zh-TW.md` | 新建 |
| `README.en.md` | 新建 |
| `specs/features/SPEC-322.md` | 新建（Spec） |
| `specs/plans/PLAN-322.md` | 新建（本文件） |
| `specs/logs/LOG-322.md` | 实施后新建回填 |

不改：应用代码、资源、`docs/` 其他文档、版本号、构建配置；不提交、不推送。

## 4. 数据与检查规则

- 语言切换行：三份文件各一处，均为居中的 `<p>`，顺序固定「简体中文 | 繁體中文 | English」，当前语言 `<b>` 包裹、其余两项 `<a href>` 指向对应文件（`README.md` / `README.zh-TW.md` / `README.en.md`）。
- 结构一致性：H1 数量 = 1；H2 / H3 数量与顺序一致；表格数量一致；`![](...)` 图片引用顺序一致。
- 链接完整性：三份文件中所有非 `http(s)` 链接与图片路径在仓库根目录解析后必须存在。
- 术语一致性：`README.en.md` 不出现「净读 / 净视」中文字样，出现位置分别为 `Reader mode` / `Video capsule`；`README.zh-TW.md` 不出现简体字集合（读、视、页、签、录、设、图、软、应、这、个、时、内、开、关、长、书、种、为、对、发、进、实）的命中（代码块、URL、专有名词除外，按行人工复核）。

## 5. 执行步骤

1. 备份原 `README.md` 到临时路径并记录 `git diff` 基线。
2. 在 `README.md` 插入切换行。
3. 用 OpenCC 生成繁中初稿，写入 `README.zh-TW.md`，再逐节校对术语与用语。
4. 人工翻译写入 `README.en.md`。
5. 运行第 4 节的检查脚本（标题/表格/图片数量、相对链接存在性、术语与简体字、未翻译中文句子）。
6. 修正差异，回填 `LOG-322.md`，输出验证证据。

## 6. 验证命令

```powershell
# 结构一致性：标题/表格/图片数量与顺序
python tools/readme_lang_check.py

# 仅看 README.md 的改动范围
git diff --stat -- README.md
git diff -- README.md
```

`tools/readme_lang_check.py` 为本任务新增的只读检查脚本（不进入产品代码），检查：切换行存在与顺序、H2/H3 序列一致、表格数量一致、图片顺序一致、相对链接存在、术语命中、繁中简体字残留、英文版残留中文整句。

## 7. 回退

- 删除 `README.zh-TW.md`、`README.en.md`，撤销 `README.md` 新增的一行，即恢复原状。
- 所有改动为纯文档，无数据与代码影响。
