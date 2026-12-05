@file:OptIn(ExperimentalLayoutApi::class)

package com.commentx.ai.ui.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.commentx.ai.domain.model.AdjustAction
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.CommentLength
import com.commentx.ai.domain.model.ExtractedPost
import com.commentx.ai.domain.model.GenerationOverrides
import com.commentx.ai.domain.model.PostSource
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.usecase.MAX_POST_CHARS
import com.commentx.ai.domain.usecase.MIN_POST_CHARS
import com.commentx.ai.overlay.PanelState
import com.commentx.ai.overlay.SuggestionUi
import com.commentx.ai.ui.components.ChoiceRow
import com.commentx.ai.ui.components.CxTextField
import com.commentx.ai.ui.components.GlassSurface
import com.commentx.ai.ui.components.PrimaryButton
import com.commentx.ai.ui.components.SecondaryButton
import com.commentx.ai.ui.components.SkeletonBlock
import com.commentx.ai.ui.components.SparkleMark
import com.commentx.ai.ui.components.Tag
import com.commentx.ai.ui.theme.Cx
import com.commentx.ai.ui.theme.success

/** Everything the panel can ask the host (the overlay service) to do. */
interface PanelActions {
    fun onCapture()
    fun onReadPost()
    fun onManual()
    fun onSubmit(author: String, text: String, source: PostSource)
    fun onPasteFromClipboard(): String?
    fun onCopy(key: String, text: String)
    fun onRegenerateAll(overrides: GenerationOverrides)
    fun onAdjust(key: String, action: AdjustAction, tone: WritingTone?)
    fun onRetry()
    fun onBackToMenu()
    fun onMinimize()
    fun onClose()
    fun onHideAssistant()
}

/**
 * The floating bottom sheet. Stateless: render [state], report intent through [actions].
 * Height is capped (default 60% of the screen) so the post stays visible above it.
 */
@Composable
fun AssistantPanel(
    state: PanelState,
    actions: PanelActions,
    readPostAvailable: Boolean,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    GlassSurface(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Column(Modifier.heightIn(max = maxHeight).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            PanelHeader(state, actions)
            Spacer(Modifier.size(8.dp))
            AnimatedContent(
                targetState = state,
                contentKey = { it::class },
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "panelContent",
            ) { s ->
                when (s) {
                    is PanelState.Menu -> MenuContent(s, readPostAvailable, actions)
                    PanelState.Capturing -> StatusContent(
                        "Waiting for screen-capture permission",
                        "Approve Android's prompt. One screenshot is read on this device, then discarded.",
                    )
                    is PanelState.Review -> ReviewContent(s, actions)
                    is PanelState.Generating -> GeneratingContent(s.post)
                    is PanelState.Results -> ResultsContent(s, actions)
                    is PanelState.Failed -> FailedContent(s, actions)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------- header

@Composable
private fun PanelHeader(state: PanelState, actions: PanelActions) {
    val subtitle = when (state) {
        is PanelState.Menu -> "Ready when you are"
        PanelState.Capturing -> "Capturing…"
        is PanelState.Review -> "Review before sending"
        is PanelState.Generating -> "Writing your comments…"
        is PanelState.Results -> "5 suggestions"
        is PanelState.Failed -> "Something went wrong"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Cx.accent), contentAlignment = Alignment.Center) {
            SparkleMark(size = 16.dp)
        }
        Column(Modifier.weight(1f)) {
            Text("CommentX AI", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconAction(Icons.Rounded.KeyboardArrowDown, "Minimise panel", actions::onMinimize)
        IconAction(Icons.Rounded.Close, "Close panel", actions::onClose)
    }
}

@Composable
private fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

// ---------------------------------------------------------------------------------------- menu

@Composable
private fun MenuContent(state: PanelState.Menu, readPostAvailable: Boolean, actions: PanelActions) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.notice?.let { Notice(it) }
        ActionRow(Icons.Rounded.Screenshot, "Capture screen", "Read the LinkedIn post on screen. Asks permission every time.", actions::onCapture)
        if (readPostAvailable) {
            ActionRow(Icons.Rounded.Visibility, "Read post", "Use the optional reader instead of a screenshot.", actions::onReadPost)
        }
        ActionRow(Icons.Rounded.ContentPaste, "Paste text", "Type or paste the post yourself.", actions::onManual)
        TextButton(onClick = actions::onHideAssistant, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Hide assistant", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.errorContainerSoft())
            .padding(12.dp),
    )
}

@Composable
private fun androidx.compose.material3.ColorScheme.errorContainerSoft(): Color = error.copy(alpha = 0.14f)

// ---------------------------------------------------------------------------------------- status / generating / failed

@Composable
private fun StatusContent(title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GeneratingContent(post: ExtractedPost) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PostPreview(post, summary = "")
        repeat(3) { SkeletonBlock(Modifier.fillMaxWidth().heightIn(min = 84.dp)) }
        Text(
            "Reading the post and writing in your voice…",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FailedContent(state: PanelState.Failed, actions: PanelActions) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.post != null) PrimaryButton("Try again", actions::onRetry, icon = Icons.Rounded.Refresh)
            SecondaryButton("Back", actions::onBackToMenu)
        }
    }
}

// ---------------------------------------------------------------------------------------- review

@Composable
private fun ReviewContent(state: PanelState.Review, actions: PanelActions) {
    var author by remember(state) { mutableStateOf(state.author) }
    var text by remember(state) { mutableStateOf(state.text) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.source != PostSource.MANUAL) {
            Text(
                "Check the text below. Fix anything the scan got wrong, then generate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.truncated) {
            Notice("This post looks cut off (\"…more\"). For best results expand it in LinkedIn and capture again, or paste the full text.")
        }
        CxTextField(author, { author = it.take(80) }, "Author (optional)", singleLine = true)
        CxTextField(
            text, { text = it.take(MAX_POST_CHARS) }, "Post text",
            minLines = 4, maxLines = 8,
            supportingText = "${text.trim().length}/$MAX_POST_CHARS" +
                if (text.trim().length < MIN_POST_CHARS) "  ·  add a little more" else "",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.source == PostSource.MANUAL) {
                SecondaryButton("Paste", { actions.onPasteFromClipboard()?.let { text = it.take(MAX_POST_CHARS) } }, icon = Icons.Rounded.ContentPaste)
            }
            SecondaryButton("Back", actions::onBackToMenu, icon = Icons.AutoMirrored.Rounded.ArrowBack)
            PrimaryButton(
                "Generate comments",
                { actions.onSubmit(author, text, state.source) },
                enabled = text.trim().length >= MIN_POST_CHARS,
                icon = Icons.Rounded.AutoAwesome,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------- results

@Composable
private fun ResultsContent(state: PanelState.Results, actions: PanelActions) {
    var customizing by remember { mutableStateOf(false) }
    var toneFor by remember { mutableStateOf<String?>(null) }
    var draft by remember(state.overrides) { mutableStateOf(state.overrides) }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.regenerating) LinearProgressIndicator(Modifier.fillMaxWidth())
        PostPreview(state.post, state.summary)
        state.items.forEach { item ->
            SuggestionCard(
                item = item,
                dimmed = state.regenerating,
                toneOpen = toneFor == item.comment.key,
                onToggleTone = { toneFor = if (toneFor == item.comment.key) null else item.comment.key },
                actions = actions,
            )
        }
        state.notice?.let { Notice(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Regenerate", { actions.onRegenerateAll(draft) }, enabled = !state.regenerating, icon = Icons.Rounded.Refresh)
            SecondaryButton("Customize", { customizing = !customizing }, icon = Icons.Rounded.Tune)
            SecondaryButton("New post", actions::onBackToMenu)
        }
        AnimatedVisibility(customizing) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceRow(CommentLanguage.entries, draft.language, { draft = draft.copy(language = if (draft.language == it) null else it) }, { it.label })
                Text("Tone", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceRow(WritingTone.entries, draft.tone, { draft = draft.copy(tone = if (draft.tone == it) null else it) }, { it.label })
                Text("Length", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceRow(CommentLength.entries, draft.length, { draft = draft.copy(length = if (draft.length == it) null else it) }, { it.label })
                PrimaryButton("Apply and regenerate", { actions.onRegenerateAll(draft); customizing = false }, enabled = !state.regenerating)
                Text(
                    "Nothing selected means your profile defaults.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PostPreview(post: ExtractedPost, summary: String) {
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (post.author.isNotBlank()) {
            Text(post.author, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(post.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (summary.isNotBlank()) {
            Text(summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val chips = (post.hashtags + post.techTerms).distinct().take(4)
        if (chips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { Tag(it) }
            }
        }
    }
}

@Composable
fun SuggestionCard(
    item: SuggestionUi,
    dimmed: Boolean,
    toneOpen: Boolean,
    onToggleTone: () -> Unit,
    actions: PanelActions,
) {
    val shape = MaterialTheme.shapes.medium
    val key = item.comment.key
    val enabled = !item.busy && !dimmed
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(item.comment.style.label)
            Spacer(Modifier.weight(1f))
            if (item.busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("${item.comment.text.length}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            item.comment.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.alpha(if (item.busy || dimmed) 0.45f else 1f),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CopyButton(item.copied) { actions.onCopy(key, item.comment.text) }
            PillAction("Shorter", enabled) { actions.onAdjust(key, AdjustAction.SHORTEN, null) }
            PillAction("Longer", enabled) { actions.onAdjust(key, AdjustAction.EXPAND, null) }
            PillAction("Tone", enabled, onClick = onToggleTone)
            PillAction("Retry", enabled) { actions.onAdjust(key, AdjustAction.REGENERATE, null) }
        }
        AnimatedVisibility(toneOpen) {
            ChoiceRow(WritingTone.entries, null, { actions.onAdjust(key, AdjustAction.CHANGE_TONE, it) }, { it.label })
        }
    }
}

/** Turns green with a check mark for two seconds after copying: the visual confirmation. */
@Composable
private fun CopyButton(copied: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        if (copied) MaterialTheme.success else MaterialTheme.colorScheme.primary,
        tween(200), label = "copyBg",
    )
    Row(
        Modifier.heightIn(min = 44.dp).clip(CircleShape).background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (copied) "Copied" else "Copy comment" }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy, null, Modifier.size(18.dp), tint = Color.White)
        Text(if (copied) "Copied" else "Copy", style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun PillAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface) }
}
