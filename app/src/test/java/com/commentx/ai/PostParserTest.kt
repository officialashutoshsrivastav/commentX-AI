package com.commentx.ai

import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.parser.OcrLine
import com.commentx.ai.domain.parser.PostParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostParserTest {
    private val screenH = 2400

    /** Builds lines top-to-bottom; `gap` > 0 inserts extra space before the line (a paragraph break). */
    private fun screen(vararg rows: Pair<String, Int>): List<OcrLine> {
        var y = 200
        return rows.map { (text, gap) ->
            y += 56 + gap
            OcrLine(text, 40, y, 1000, y + 40).also { y += 40 }
        }
    }

    private val typicalFeed = screen(
        "Search" to 0,
        "Priya Sharma • 2nd" to 120,
        "Senior Android Engineer at Acme" to 0,
        "3h • Edited" to 0,
        "We cut our app startup time from 4.1s to 1.8s." to 30,
        "The biggest win was deferring Hilt component init" to 0,
        "and moving a blocking disk read off the main thread." to 0,
        "Measure first. Baseline profiles did the rest." to 60,
        "#Android #Performance" to 60,
        "128 reactions" to 40,
        "Like" to 40,
        "Comment" to 0,
        "Repost" to 0,
        "Send" to 0,
    )

    @Test fun `extracts author and body, drops chrome`() {
        val post = PostParser.parse(typicalFeed, screenH, PostSource.SCREENSHOT)
        assertEquals("Priya Sharma", post.author)
        assertTrue(post.text.startsWith("We cut our app startup time"))
        assertTrue(post.text.contains("Baseline profiles did the rest"))
        assertFalse(post.text.contains("Like"))
        assertFalse(post.text.contains("reactions"))
        assertFalse(post.text.contains("Senior Android Engineer"))
    }

    @Test fun `finds hashtags and technical terms`() {
        val post = PostParser.parse(typicalFeed, screenH, PostSource.SCREENSHOT)
        assertEquals(listOf("#Android", "#Performance"), post.hashtags)
        assertTrue("Android" in post.techTerms || "Hilt" in post.text)
    }

    @Test fun `flags a post cut off by more`() {
        val lines = screen(
            "Asha Rao • 1st" to 100,
            "Engineer" to 0,
            "1d •" to 0,
            "Hiring is a two-way street and most teams forget the second way entirely …more" to 30,
        )
        val post = PostParser.parse(lines, screenH, PostSource.SCREENSHOT)
        assertTrue(post.truncated)
        assertFalse(post.text.contains("more"))
    }

    @Test fun `ignores status bar and bottom navigation bands`() {
        val lines = listOf(
            OcrLine("12:45", 40, 20, 200, 60),
            OcrLine("Meera Iyer • 3rd+", 40, 400, 900, 440),
            OcrLine("Designer", 40, 450, 900, 490),
            OcrLine("5h •", 40, 500, 300, 540),
            OcrLine("Design systems are a product, not a project, and need an owner.", 40, 560, 1000, 600),
            OcrLine("Home", 40, 2300, 200, 2340),
        )
        val post = PostParser.parse(lines, screenH, PostSource.SCREENSHOT)
        assertEquals("Meera Iyer", post.author)
        assertEquals("Design systems are a product, not a project, and need an owner.", post.text)
    }

    @Test fun `empty or chrome-only screens give blank text`() {
        assertEquals("", PostParser.parse(emptyList(), screenH, PostSource.SCREENSHOT).text)
        val chrome = screen("Home" to 0, "My Network" to 0, "Jobs" to 0, "Like" to 0)
        assertEquals("", PostParser.parse(chrome, screenH, PostSource.SCREENSHOT).text)
    }

    @Test fun `short ambiguous terms only match with exact case`() {
        assertTrue("REST" in PostParser.techTerms("We exposed a REST API"))
        assertFalse("REST" in PostParser.techTerms("Take a rest, you earned it"))
        assertTrue("Kotlin" in PostParser.techTerms("loving kotlin lately"))
    }

    @Test fun `hashtags are deduplicated case-insensitively`() {
        assertEquals(listOf("#AI"), PostParser.hashtags("#AI and #ai and #Ai"))
    }
}
