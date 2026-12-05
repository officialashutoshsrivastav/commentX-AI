package com.commentx.ai.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.commentx.ai.domain.model.HistoryItem
import com.commentx.ai.domain.model.UsageStats
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.overlay.OverlayService
import com.commentx.ai.ui.components.ConfirmDialog
import com.commentx.ai.ui.components.CxCard
import com.commentx.ai.ui.components.EmptyState
import com.commentx.ai.ui.components.PageHeader
import com.commentx.ai.ui.components.PrimaryButton
import com.commentx.ai.ui.components.ProgressRing
import com.commentx.ai.ui.components.SecondaryButton
import com.commentx.ai.ui.components.SectionHeader
import com.commentx.ai.ui.components.StatTile
import com.commentx.ai.ui.components.Tag
import com.commentx.ai.ui.components.canDrawOverlays
import com.commentx.ai.ui.components.openOverlaySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    profiles: ProfileRepository,
    private val history: HistoryRepository,
) : ViewModel() {
    private fun <T> kotlinx.coroutines.flow.Flow<T>.hot(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val profile = profiles.profile.hot(UserProfile())
    val stats = history.observeStats().hot(UsageStats())
    val recent = history.observeRecent(5).hot(emptyList<HistoryItem>())

    fun copied(commentId: Long) {
        viewModelScope.launch { history.markCopied(commentId) }
    }
}

@Composable
fun DashboardScreen(onOpenProfile: () -> Unit, onOpenSettings: () -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val running by OverlayService.running.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var askOverlay by remember { mutableStateOf(false) }
    var startAfterGrant by remember { mutableStateOf(false) }

    // Coming back from the system "Display over other apps" screen: finish what the user started.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (startAfterGrant && context.canDrawOverlays()) {
            startAfterGrant = false
            OverlayService.start(context)
        }
    }

    if (askOverlay) {
        ConfirmDialog(
            title = "Allow the floating bubble",
            body = "Android needs your OK to show CommentX AI over LinkedIn. You'll be taken to a system screen; switch on \"Allow display over other apps\", then come back.",
            confirmLabel = "Open settings",
            onConfirm = { askOverlay = false; startAfterGrant = true; context.openOverlaySettings() },
            onDismiss = { askOverlay = false },
        )
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Top) {
                PageHeader(
                    if (profile.fullName.isNotBlank()) "Hi, ${profile.fullName.substringBefore(' ')}" else "CommentX AI",
                    "Your LinkedIn comment assistant",
                    Modifier.weight(1f),
                )
                IconButton(onOpenSettings) { Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item {
            CxCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tag(if (running) "Assistant on" else "Assistant off")
                    }
                    Text(
                        if (running) "Open LinkedIn and tap the floating bubble on any post."
                        else "Turn the assistant on to show the floating bubble over LinkedIn.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (running) SecondaryButton("Stop assistant", { OverlayService.stop(context) }, Modifier.fillMaxWidth())
                    else PrimaryButton(
                        "Start assistant",
                        { if (context.canDrawOverlays()) OverlayService.start(context) else askOverlay = true },
                        Modifier.fillMaxWidth(), icon = Icons.Rounded.AutoAwesome,
                    )
                }
            }
        }
        item { StatsRow(stats) }
        if (profile.completion < 1f) {
            item {
                CxCard(Modifier.fillMaxWidth(), onClick = onOpenProfile) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ProgressRing(profile.completion)
                        Column(Modifier.weight(1f)) {
                            Text("Profile completion", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "The more the AI knows about your real experience, the more specific (and honest) your comments get.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item { SectionHeader("Recent comments") }
        if (recent.isEmpty()) {
            item {
                EmptyState(
                    Icons.Rounded.History, "Nothing yet",
                    "Comments you generate will show up here so you can copy them again.",
                )
            }
        } else {
            items(recent, key = { it.id }) { item ->
                val first = item.comments.firstOrNull()
                CxCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            item.author.ifBlank { "LinkedIn post" },
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (first != null) {
                            Text(first.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Tag(first.style.label)
                                Row(Modifier.weight(1f)) {}
                                IconButton({
                                    clipboard.setText(AnnotatedString(first.text))
                                    vm.copied(first.id)
                                }) { Icon(Icons.Rounded.ContentCopy, "Copy comment", tint = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsRow(stats: UsageStats) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("${stats.postsToday}", "Posts today", Modifier.weight(1f))
        StatTile("${stats.commentsToday}", "Comments", Modifier.weight(1f))
        StatTile("${stats.copiedToday}", "Copied", Modifier.weight(1f))
    }
}
