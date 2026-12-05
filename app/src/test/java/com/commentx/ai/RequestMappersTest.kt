package com.commentx.ai

import com.commentx.ai.core.ErrorKind
import com.commentx.ai.core.NotConfiguredException
import com.commentx.ai.data.remote.GUARDRAILS
import com.commentx.ai.data.remote.Limits
import com.commentx.ai.data.remote.toAppException
import com.commentx.ai.data.remote.toDto
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GenerationPreferences
import com.commentx.ai.domain.model.GenerationRequest
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.CommentLength
import com.commentx.ai.domain.model.ExpertiseLevel
import com.commentx.ai.domain.model.Formality
import com.commentx.ai.domain.model.WritingTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class RequestMappersTest {
    private val prefs = GenerationPreferences(
        CommentLanguage.ENGLISH, WritingTone.FRIENDLY, ExpertiseLevel.ADVANCED, Formality.BALANCED, CommentLength.SHORT, "dry",
    )

    @Test fun `request asks for all five styles and carries the guardrails`() {
        val dto = GenerationRequest(ExtractedPost("A", "Some post text that is long enough"), null, prefs).toDto()
        assertEquals(CommentStyle.entries.map { it.apiKey }, dto.styles)
        assertEquals(GUARDRAILS, dto.rules)
        assertNull(dto.profile)
    }

    @Test fun `profile lists are trimmed, deduplicated and capped`() {
        val profile = UserProfile(
            skills = List(100) { "skill $it " } + "skill 1",
            about = "a".repeat(5000),
        )
        val dto = profile.toDto()
        assertEquals(Limits.LIST_ITEMS, dto.skills.size)
        assertEquals(dto.skills.distinct(), dto.skills)
        assertEquals(Limits.ABOUT, dto.about.length)
    }

    @Test fun `errors map to user-safe kinds`() {
        assertEquals(ErrorKind.TIMEOUT, SocketTimeoutException().toAppException().kind)
        assertEquals(ErrorKind.NETWORK, IOException("boom").toAppException().kind)
        assertEquals(ErrorKind.NOT_CONFIGURED, NotConfiguredException().toAppException().kind)
        assertTrue(!IOException("secret internal detail").toAppException().message.contains("secret"))
    }
}
