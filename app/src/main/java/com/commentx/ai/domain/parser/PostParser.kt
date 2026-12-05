package com.commentx.ai.domain.parser

import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.PostSource

/** One line of text with its on-screen bounds (from ML Kit OCR or from accessibility nodes). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Int get() = (top + bottom) / 2
}

/**
 * Pulls the main LinkedIn post out of everything visible on screen.
 *
 * Heuristics (all pure Kotlin so they are unit-testable):
 *  1. drop the status bar / bottom navigation bands,
 *  2. find the post header (name • 2nd, headline, "3h •") and take the author from it,
 *  3. keep text below the header and above the reaction/comment footer,
 *  4. discard UI chrome ("Like", "Repost", counters…),
 *  5. choose the first substantial run of closely spaced lines, rebuild paragraphs from line gaps.
 */
object PostParser {
    private const val TOP_CHROME = 0.045   // status bar
    private const val BOTTOM_CHROME = 0.075 // gesture / bottom navigation
    private const val MAX_HASHTAGS = 10
    private const val MAX_TERMS = 12
    private const val SUBSTANTIAL_CHARS = 60

    private val DEGREE = Regex("""\s*[•·]\s*(1st|2nd|3rd\+?)\b.*""", RegexOption.IGNORE_CASE)
    private val TIME_META = Regex("""^\d{1,2}\s?(s|m|min|h|hr|d|w|wk|mo|y|yr)\b\s*(?:[•·].*)?$""", RegexOption.IGNORE_CASE)
    private val FOOTER = Regex(
        """^(?:\d[\d,.]*\s?[kKmM]?\s*(?:reactions?|likes?)|.*\b\d[\d,.]*\s?[kKmM]?\s*(?:comments?|reposts?)\b.*|like|comment|repost|send|share)$""",
        RegexOption.IGNORE_CASE,
    )
    private val NOISE = Regex(
        """^(?:like|comment|repost|send|share|follow|following|\+\s?follow|connect|home|my network|post|notifications|jobs|search|promoted|more|translate|see translation|edited|premium|message|messaging|reply|most relevant|\d[\d,.]*\s?[kKmM]?|\d{1,2}:\d{2}.*|visible to anyone.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val TRUNCATION = Regex("""\s*(?:\.{2,3}|…)\s*(?:see\s+)?more\s*$""", RegexOption.IGNORE_CASE)
    private val HASHTAG = Regex("""#[\p{L}\p{N}_]{2,}""")

    fun parse(raw: List<OcrLine>, screenHeight: Int, source: PostSource): ExtractedPost {
        val usable = raw
            // collapse spaces/tabs but keep newlines: accessibility nodes carry the author's own paragraph breaks
            .map { it.copy(text = it.text.replace(Regex("[ \\t\\u00A0]+"), " ").trim()) }
            .filter { it.text.isNotEmpty() }
            .filter {
                screenHeight <= 0 ||
                    (it.centerY > screenHeight * TOP_CHROME && it.centerY < screenHeight * (1 - BOTTOM_CHROME))
            }
            .sortedWith(compareBy({ it.top }, { it.left }))

        val degreeIdx = usable.indexOfFirst { DEGREE.containsMatchIn(it.text) }
        val timeIdx = usable.indexOfFirst { TIME_META.matches(it.text) }

        var author = ""
        var headerEnd = -1
        if (degreeIdx >= 0) {
            val before = DEGREE.replace(usable[degreeIdx].text, "").trim().trimEnd('•', '·', ' ')
            author = if (before.length >= 2) before else usable.getOrNull(degreeIdx - 1)?.text.orEmpty()
            headerEnd = if (timeIdx > degreeIdx) timeIdx else minOf(degreeIdx + 1, usable.lastIndex)
        } else if (timeIdx >= 1) {
            author = usable[(timeIdx - 2).coerceAtLeast(0)].text
            headerEnd = timeIdx
        }
        author = cleanAuthor(author)

        var body = usable.drop(headerEnd + 1)
        val footerIdx = body.indexOfFirst { FOOTER.matches(it.text) }
        if (footerIdx >= 0) body = body.take(footerIdx)
        body = body.filterNot { NOISE.matches(it.text) }

        var truncated = false
        val cleaned = body.map { line ->
            if (TRUNCATION.containsMatchIn(line.text)) {
                truncated = true
                line.copy(text = TRUNCATION.replace(line.text, "").trim())
            } else line
        }.filter { it.text.isNotEmpty() }

        val chosen = pickCluster(cleaned)
        val text = buildParagraphs(chosen)
        return buildPost(author, text, source, truncated)
    }

    fun buildPost(author: String, text: String, source: PostSource, truncated: Boolean = false): ExtractedPost {
        val t = text.trim()
        return ExtractedPost(
            author = author.trim(),
            text = t,
            hashtags = hashtags(t),
            techTerms = techTerms(t),
            source = source,
            truncated = truncated,
        )
    }

    fun hashtags(text: String): List<String> =
        HASHTAG.findAll(text).map { it.value }.distinctBy { it.lowercase() }.take(MAX_HASHTAGS).toList()

    fun techTerms(text: String): List<String> =
        TECH_TERMS.filter { term -> matchesTerm(text, term) }.take(MAX_TERMS)

    // ---------------------------------------------------------------- internals

    private fun cleanAuthor(raw: String): String =
        raw.replace(DEGREE, "")
            .replace(Regex("""\b(Verified|Following|Follow|Premium)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[•·]\s*(You)?\s*$"""), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(60)

    /**
     * The post body starts at the first substantial run of closely spaced lines and continues to the
     * footer (already cut off above), so later paragraphs and hashtags separated by wide gaps survive.
     * If nothing is substantial (very short post) fall back to the largest single run.
     */
    private fun pickCluster(lines: List<OcrLine>): List<OcrLine> {
        if (lines.isEmpty()) return emptyList()
        val medianHeight = lines.map { it.height }.sorted()[lines.size / 2]
        val starts = mutableListOf(0)
        for (i in 1 until lines.size) {
            if (lines[i].top - lines[i - 1].bottom > medianHeight * 2.6) starts.add(i)
        }
        val ranges = starts.mapIndexed { n, s -> s until (starts.getOrNull(n + 1) ?: lines.size) }
        val firstSubstantial = ranges.firstOrNull { r -> r.sumOf { lines[it].text.length } >= SUBSTANTIAL_CHARS }
        if (firstSubstantial != null) return lines.subList(firstSubstantial.first, lines.size)
        return lines.slice(ranges.maxBy { r -> r.sumOf { lines[it].text.length } })
    }

    private fun buildParagraphs(lines: List<OcrLine>): String {
        if (lines.isEmpty()) return ""
        val medianHeight = lines.map { it.height }.sorted()[lines.size / 2]
        val sb = StringBuilder(lines.first().text)
        for (i in 1 until lines.size) {
            val gap = lines[i].top - lines[i - 1].bottom
            sb.append(if (gap > medianHeight * 1.1 && lines[i - 1].text.last() in ".!?:)\"”") "\n\n" else " ")
            sb.append(lines[i].text)
        }
        return sb.toString().trim()
    }

    private fun matchesTerm(text: String, term: String): Boolean {
        val caseSensitive = term.length <= 4 && term.any { it.isUpperCase() }
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}(?![\p{L}\p{N}])""", options).containsMatchIn(text)
    }

    private val TECH_TERMS = listOf(
        "Kotlin", "Java", "Python", "JavaScript", "TypeScript", "Swift", "Rust", "C++", "PHP", "SQL",
        "React", "Angular", "Vue", "Next.js", "Node.js", "Flutter", "Jetpack Compose", "Android", "iOS",
        "Spring Boot", "Django", "FastAPI", "Flask", "Laravel", "GraphQL", "REST", "API", "gRPC",
        "AWS", "Azure", "GCP", "Docker", "Kubernetes", "Terraform", "CI/CD", "DevOps", "Linux", "Git",
        "PostgreSQL", "MySQL", "MongoDB", "Redis", "Kafka",
        "machine learning", "deep learning", "LLM", "GPT", "RAG", "NLP", "generative AI", "AI", "data science",
        "TensorFlow", "PyTorch", "microservices", "system design", "scalability", "observability",
        "cybersecurity", "blockchain", "open source", "agile", "scrum", "serverless", "HTML", "CSS", "Tailwind",
    )
}
