package eu.kanade.tachiyomi.data.track.mangabaka

import io.kotest.matchers.shouldBe
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class MangaBakaSearchRequestTest {

    @Test
    fun `search includes novels instead of excluding them`() {
        val url = mangaBakaSearchUrl(
            "https://api.mangabaka.org/v1/series/search",
            "Apothecary Diaries",
        ).toHttpUrl()

        url.queryParameter("q") shouldBe "Apothecary Diaries"
        url.queryParameter("type_not") shouldBe null
        url.queryParameter("type") shouldBe null
        url.encodedPath shouldBe "/v1/series/search"
    }

    @Test
    fun `unicode and reserved characters survive the query`() {
        val url = mangaBakaSearchUrl(
            "https://api.mangabaka.org/v1/series/search",
            "薬屋のひとりごと & Kusuriya",
        ).toHttpUrl()

        url.queryParameter("q") shouldBe "薬屋のひとりごと & Kusuriya"
    }

    @Test
    fun `author search excludes novels with bare type_not when includeNovels is false`() {
        val raw = mangaBakaAuthorSearchUrl(
            baseUrl = "https://api.mangabaka.org/v1/series/search",
            authorName = "Kentaro Miura",
            includeNovels = false,
        )
        val url = raw.toHttpUrl()

        url.queryParameter("staff") shouldBe "Kentaro Miura"
        url.queryParameter("limit") shouldBe "25"
        url.queryParameterValues("type_not") shouldBe listOf("novel")
        url.queryParameter("type") shouldBe null
        url.queryParameter("type[]") shouldBe null
        url.queryParameter("type_not[]") shouldBe null
        url.encodedPath shouldBe "/v1/series/search"
    }

    @Test
    fun `author search omits type_not when includeNovels is true`() {
        val url = mangaBakaAuthorSearchUrl(
            baseUrl = "https://api.mangabaka.org/v1/series/search",
            authorName = "ONE",
            includeNovels = true,
            limit = 10,
        ).toHttpUrl()

        url.queryParameter("staff") shouldBe "ONE"
        url.queryParameter("limit") shouldBe "10"
        url.queryParameter("type_not") shouldBe null
        url.queryParameter("type_not[]") shouldBe null
        url.queryParameter("type") shouldBe null
        url.queryParameter("type[]") shouldBe null
    }
}
