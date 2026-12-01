# PLAN-291：修复 PDF 漫画页没有 Fetcher

## 1. 现状证据

- `PdfMangaPages.pdfMangaPageUrl()` 生成 `pdf-page://N`。
- `CoverInterceptor` 对该 scheme 直接 `chain.proceed()`。
- `CoverFetcher.fetch()` 有 `pdfMangaPageIndex(url)` + `PdfFile.getImage` 分支。
- `CoverFetcher.Factory.create()` 只允许 `http` / `https` / `data`，`pdf-page` 返回 null；Coil `StringMapper` 会把字符串转成 `coil3.Uri`，所以工厂一定收到 `pdf-page` 并拒绝。

## 2. 唯一方案

1. 在 `CoverFetcher.kt` 提取纯函数：
   ```kotlin
   internal fun isCoverFetcherSchemeSupported(scheme: String?): Boolean =
       scheme == "http" || scheme == "https" ||
           scheme == "data" || scheme == "pdf-page"
   ```
   `Factory.create()` 使用该函数判断。
2. `CoverFetcher.fetch()` 把 PDF 分支改为显式：
   ```kotlin
   val pdfPage = pdfMangaPageIndex(url)
   if (pdfPage != null) {
       if (!isManga) throw IOException(...)
       val book = mangaBook ?: throw IOException(...)
       val bytes = withContext(Dispatchers.IO) {
           PdfFile.getImage(book, pdfPage.toString())?.use { it.readBytes() }
       } ?: throw IOException("PDF page $pdfPage")
       return SourceFetchResult(...)
   }
   ```
   去掉原来 `isManga && pdfPage != null && mangaBook != null` 不满足时继续走 HTTP 的路径。
3. 新增 JVM 测试 `CoverFetcherSchemeTest`，断言 `pdf-page`、http、https、data 为 true，空/未知为 false。

## 3. 数据合同

- 不改 `pdf-page://` 地址格式。
- 不改 `PdfFile`、`MangaReaderDataRepository` 的章节/页数据。
- 仅改 Coil fetcher 选择与缺失参数错误。

## 4. 执行步骤

1. 修改 `CoverFetcher.kt`。
2. 新增 `CoverFetcherSchemeTest`。
3. 运行 `:app:compileAlohaDebugKotlin`。
4. 运行 `:app:testAlohaDebugUnitTest --tests "io.legado.app.help.coil.CoverFetcherSchemeTest" --tests "io.legado.app.model.localBook.PdfMangaPagesTest"`。
5. 更新 LOG-291；不构建 APK。

## 5. 测试与证据

- 纯函数单测：scheme 白名单。
- 既有 PDF 页地址/路由单测：`PdfMangaPagesTest`。
- 编译：`GRADLE_USER_HOME=D:\cursor\.gradle-home .\gradlew.bat :app:compileAlohaDebugKotlin --no-configuration-cache --console=plain`。
- 不运行 `assembleAlohaDebug`。

## 6. 回退

- 单点回退 `isCoverFetcherSchemeSupported` 与 `Factory` 判断即可恢复旧行为。
- PDF 页分支的显式错误不影响非 PDF 请求。
