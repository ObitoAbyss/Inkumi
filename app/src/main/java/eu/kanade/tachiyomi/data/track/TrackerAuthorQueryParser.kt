package eu.kanade.tachiyomi.data.track

import java.util.Locale

// INKUMI -->
object TrackerAuthorQueryParser {

    private const val MULTI_WORD_ASCII_ROLE_GROUP =
        "Story\\s*&\\s*Art|Story\\s+and\\s+Art|Original\\s+Creator|Original\\s+Story|Character\\s+Design"
    private const val SINGLE_WORD_ASCII_ROLE_GROUP = "Story|Art|Author|Writer|Illustrator"
    private const val CJK_ROLE_GROUP = "原作|作画|原案|イラスト|著者"

    // Split on role-prefix boundaries first so comma-formatted names like
    // "Story: Ohba, Tsugumi, Art: Obata, Takeshi" stay intact per person, and so '&' inside
    // "Story & Art:" does not split the role prefix itself.
    private val ROLE_PREFIX_BOUNDARY_REGEX = Regex(
        """(?:^|[,;；、/|&\n]+\s*|\s+)(?:(?:$MULTI_WORD_ASCII_ROLE_GROUP)(?:\s*[:：]|\s+)|(?:$SINGLE_WORD_ASCII_ROLE_GROUP)\s*[:：]|(?:$CJK_ROLE_GROUP)(?:\s*[:：]|\s+))(?=\s*[^:\s：]|\s*$)""",
        RegexOption.IGNORE_CASE,
    )

    private val LEADING_ROLE_PREFIX_REGEX = Regex(
        """^(?:(?:$MULTI_WORD_ASCII_ROLE_GROUP)(?:\s*[:：]|\s+|$)|(?:$SINGLE_WORD_ASCII_ROLE_GROUP)\s*[:：]|(?:$CJK_ROLE_GROUP)(?:\s*[:：]|\s+|$))""",
        RegexOption.IGNORE_CASE,
    )

    private val UNAMBIGUOUS_DELIMITER_REGEX = Regex("""[;；、\n|/&×+]+|\s+·\s+""")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val TRIM_PUNCTUATION_CHARS = charArrayOf(
        ' ',
        '\t',
        '\r',
        '\n',
        ',',
        ';',
        '；',
        '、',
        '/',
        '|',
        '&',
        ':',
        '：',
    )

    fun extractCandidates(author: String?, artist: String?): List<String> {
        val inputs = listOfNotNull(author, artist).filter { it.isNotBlank() }
        if (inputs.isEmpty()) return emptyList()

        val seen = LinkedHashSet<String>()
        val candidates = mutableListOf<String>()
        val standaloneInputs = inputs
            .map { it.trim(*TRIM_PUNCTUATION_CHARS).lowercase(Locale.ROOT) }
            .toSet()

        for (rawInput in inputs) {
            val roleSegments = ROLE_PREFIX_BOUNDARY_REGEX.split(rawInput)
            for (roleSegment in roleSegments) {
                val delimitedSegments = UNAMBIGUOUS_DELIMITER_REGEX.split(roleSegment)
                for (segment in delimitedSegments) {
                    val commaParts = splitCommasSafely(segment, standaloneInputs)
                    for (part in commaParts) {
                        val cleaned = part
                            .trim(*TRIM_PUNCTUATION_CHARS)
                            .replace(LEADING_ROLE_PREFIX_REGEX, "")
                            .trim(*TRIM_PUNCTUATION_CHARS)
                        if (cleaned.isEmpty()) continue
                        if (seen.add(cleaned.lowercase(Locale.ROOT))) {
                            candidates.add(cleaned)
                        }
                    }
                }
            }
        }

        return candidates
    }

    private fun splitCommasSafely(
        rawSegment: String,
        standaloneInputs: Set<String>,
    ): List<String> {
        val segment = rawSegment.trim(*TRIM_PUNCTUATION_CHARS)
        if (segment.isEmpty()) return emptyList()

        val commaCount = segment.count { it == ',' }
        return when {
            commaCount >= 2 -> segment.split(',')
            commaCount == 1 -> {
                val parts = segment.split(',')
                val left = parts[0].trim()
                val right = parts[1].trim()
                val leftWords = countWords(left)
                val rightWords = countWords(right)
                val keepCombined = leftWords == 1 &&
                    rightWords == 1 &&
                    !looksLikeHandleOrStudio(left) &&
                    !looksLikeHandleOrStudio(right) &&
                    left.lowercase(Locale.ROOT) !in standaloneInputs &&
                    right.lowercase(Locale.ROOT) !in standaloneInputs
                if (keepCombined) {
                    listOf(segment)
                } else {
                    parts
                }
            }
            else -> listOf(segment)
        }
    }

    private fun looksLikeHandleOrStudio(part: String): Boolean {
        if (part.any(Char::isDigit)) return true
        val letters = part.filter(Char::isLetter)
        return letters.length >= 2 && letters.all(Char::isUpperCase)
    }

    private fun countWords(text: String): Int =
        text.trim().split(WHITESPACE_REGEX).count { it.isNotEmpty() }
}
// INKUMI <--
