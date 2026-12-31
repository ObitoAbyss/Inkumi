package eu.kanade.tachiyomi.data.track

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class TrackerAuthorQueryParserTest {

    @Test
    fun `single author with null artist`() {
        TrackerAuthorQueryParser.extractCandidates("Eiichiro Oda", null) shouldBe listOf("Eiichiro Oda")
    }

    @Test
    fun `single comma surname given name is preserved`() {
        TrackerAuthorQueryParser.extractCandidates("Miura, Kentaro", null) shouldBe listOf("Miura, Kentaro")
    }

    @Test
    fun `single comma between multi word names splits into separate authors`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Masashi Kishimoto, Mikio Ikemoto",
            null,
        ) shouldBe listOf("Masashi Kishimoto", "Mikio Ikemoto")
    }

    @Test
    fun `single comma with pen name or multi word coauthor splits cleanly`() {
        TrackerAuthorQueryParser.extractCandidates(
            "ONE, Yusuke Murata",
            null,
        ) shouldBe listOf("ONE", "Yusuke Murata")
        TrackerAuthorQueryParser.extractCandidates(
            "Fuse, Taiki Kawakami",
            null,
        ) shouldBe listOf("Fuse", "Taiki Kawakami")
    }

    @Test
    fun `single comma with all caps studio or matching standalone input splits cleanly`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Chugong, DUBU",
            null,
        ) shouldBe listOf("Chugong", "DUBU")
        TrackerAuthorQueryParser.extractCandidates(
            "chugong, dubu",
            "dubu",
        ) shouldBe listOf("chugong", "dubu")
    }

    @Test
    fun `multiplication sign splits coauthors cleanly`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Author A × Author B",
            null,
        ) shouldBe listOf("Author A", "Author B")
    }

    @Test
    fun `semicolon separates comma formatted coauthors`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Oda, Eiichiro; Murata, Yusuke",
            null,
        ) shouldBe listOf("Oda, Eiichiro", "Murata, Yusuke")
    }

    @Test
    fun `role prefixes keep comma formatted names intact`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Story: Ohba, Tsugumi, Art: Obata, Takeshi",
            null,
        ) shouldBe listOf("Ohba, Tsugumi", "Obata, Takeshi")
    }

    @Test
    fun `author and illustrator role prefixes split cleanly`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Author: Kugane Maruyama, Illustrator: so-bin",
            null,
        ) shouldBe listOf("Kugane Maruyama", "so-bin")
    }

    @Test
    fun `combines distinct author and artist fields`() {
        TrackerAuthorQueryParser.extractCandidates("ONE", "Yusuke Murata") shouldBe listOf("ONE", "Yusuke Murata")
    }

    @Test
    fun `deduplicates author and artist case insensitively preserving first casing`() {
        TrackerAuthorQueryParser.extractCandidates("Kentaro Miura", "kentaro miura") shouldBe listOf("Kentaro Miura")
    }

    @Test
    fun `blank and null inputs return empty list`() {
        TrackerAuthorQueryParser.extractCandidates(null, null) shouldBe emptyList()
        TrackerAuthorQueryParser.extractCandidates("", "   ") shouldBe emptyList()
    }

    @Test
    fun `two or more commas split plain author lists`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Eiichiro Oda, Yusuke Murata, ONE",
            null,
        ) shouldBe listOf("Eiichiro Oda", "Yusuke Murata", "ONE")
    }

    @Test
    fun `story and art prefix is not split on ampersand`() {
        TrackerAuthorQueryParser.extractCandidates(
            "Story & Art: Oda, Eiichiro",
            null,
        ) shouldBe listOf("Oda, Eiichiro")
    }

    @Test
    fun `cjk role prefixes and ideographic comma split cleanly`() {
        TrackerAuthorQueryParser.extractCandidates(
            "原作：大場つぐみ、作画：小畑健",
            null,
        ) shouldBe listOf("大場つぐみ", "小畑健")
    }

    @Test
    fun `name starting with art without colon is preserved`() {
        TrackerAuthorQueryParser.extractCandidates("Art Garfunkel", null) shouldBe listOf("Art Garfunkel")
    }

    @Test
    fun `empty value after role prefix is dropped without breaking earlier names`() {
        TrackerAuthorQueryParser.extractCandidates("Story: ", null) shouldBe emptyList()
        TrackerAuthorQueryParser.extractCandidates(
            "Story: Ohba, Tsugumi, Art:",
            null,
        ) shouldBe listOf("Ohba, Tsugumi")
    }
}
