# PLAN-304：恢复「新建标签」判定

## 1. 现状证据

- `BrowserTabManager.shouldOpenUserUrlInNewTab()` 当前实现：
  ```kotlin
  if (active.showHome) return false
  val soleBlankHome = tabs.size == 1 && active.url.isNullOrBlank()
  return !soleBlankHome
  ```
  即「停在主页」一律复用，且丢掉了 `showHome` 与 `url` 的联合判断。
- 调用方：`openUserUrl()`（唯一用户发起入口），平板经 `reuseActiveTab = true` 提前返回，
  手机走上述判定。
- 现有单测 `BrowserTabManagerTest` 已覆盖「网页 A → 搜索 B 新开」「唯一空白主页复用」
  「空白主页 + 其它标签新开」，但没有覆盖「恢复后停在主页、仍带旧网址」这一条。

## 2. 唯一方案

删除 `showHome` 早退，判定恢复为 SPEC-282 §6：

```kotlin
val soleBlankHome = tabs.size == 1 && active.showHome && active.url.isNullOrBlank()
return !soleBlankHome
```

理由：这是被确认过的既有产品规则；平板的 `reuseActiveTab` 分支在判定之前，不受影响。

### 2.1 连带修正：「继续浏览」

`BrowserNtpScreen` 的「继续浏览」原来复用 `onOpenUrl`（即 `openUserUrl`）。恢复 SPEC-282 判定后，
重启恢复的标签都「停在主页但保留旧网址」，点「继续浏览」会变成新开第 N+1 个标签，
违反 SPEC-302 AC-02。改为在 `onContinue` 里直接调
`BrowserTabManager.openUrlInActive(page.url, omniboxLabel = page.title)`：
在当前标签打开、标签数不变。该按钮不属于「用户发起打开」，不适用本轮新规则。

## 3. 改动范围

| 文件 | 改动 |
| --- | --- |
| `browser/engine/BrowserTabManager.kt` | `shouldOpenUserUrlInNewTab` 判定恢复 |
| `ui/browser/BrowserNtpScreen.kt` | 「继续浏览」改为 `openUrlInActive`（当前标签打开） |
| `test/.../BrowserTabManagerTest.kt` | 新增「恢复后停在主页且有旧网址 → 新建」用例 |
| `specs/features/SPEC-302.md` | §6/§7 删除「停在主页复用」条目，注明由 SPEC-304 修正 |
| `specs/logs/LOG-302.md` | 追加一行：该行为已被 SPEC-304 撤销 |

## 4. 数据合同

无新增数据。`openUserUrl` 入参（url/incognito/omniboxLabel）与 `openNewTab` 行为不变；
新标签继续继承当前标签的无痕模式与搜索词标签。

## 5. 执行步骤

1. 修改 `shouldOpenUserUrlInNewTab`，注释指向 SPEC-282/304。
2. 新增单测：`openUrlInActive("https://a.example/read")` → `clearActiveToNtp()`（模拟恢复后停在主页）
   → `openUserUrl("https://b.example/")` → 断言标签数 2、旧标签 `url` 仍为 A、新标签为 B。
3. 修正 SPEC-302 / LOG-302 中已被撤销的描述。
4. 运行 `BrowserTabManagerTest`，再跑全量单测与编译。

## 6. 测试与回退

- 命令：
  ```text
  .\gradlew.bat :app:testAlohaDebugUnitTest --tests "io.legado.app.browser.engine.BrowserTabManagerTest" --no-configuration-cache -Pksp.incremental=false
  ```
- 真机：手机/平板分别按 SPEC-304 §8 操作。
- 回退：还原一行判定即可回到 SPEC-302 行为（无数据迁移）。
