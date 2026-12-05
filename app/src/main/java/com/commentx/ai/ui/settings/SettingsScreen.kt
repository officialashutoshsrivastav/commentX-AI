package com.commentx.ai.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.commentx.ai.BuildConfig
import com.commentx.ai.accessibility.PostReaderAccessibilityService
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.BubbleSize
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.ThemeMode
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import com.commentx.ai.ui.components.ChoiceRow
import com.commentx.ai.ui.components.ConfirmDialog
import com.commentx.ai.ui.components.CxCard
import com.commentx.ai.ui.components.CxTextField
import com.commentx.ai.ui.components.PageHeader
import com.commentx.ai.ui.components.PrimaryButton
import com.commentx.ai.ui.components.SecondaryButton
import com.commentx.ai.ui.components.SectionHeader
import com.commentx.ai.ui.components.SwitchRow
import com.commentx.ai.ui.components.openAccessibilitySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val profileRepo: ProfileRepository,
    private val history: HistoryRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val profile: StateFlow<UserProfile> =
        profileRepo.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserProfile())

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun updateProfile(transform: (UserProfile) -> UserProfile) {
        viewModelScope.launch { profileRepo.save(transform(profile.value)) }
    }

    /** Wipes profile and history. Backend URL, access key and theme are app configuration, not personal data. */
    fun deleteAllData() {
        viewModelScope.launch {
            history.clear()
            profileRepo.clear()
            settingsRepo.update { it.copy(bubbleOnRight = true, bubbleYFraction = 0.35f) }
        }
    }

    fun resetBubble() = update { it.copy(bubbleOnRight = true, bubbleYFraction = 0.35f) }

    companion object {
        /** https anywhere; plain http only for local development hosts. */
        fun isValidBackendUrl(raw: String): Boolean {
            if (raw.isBlank()) return true
            val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
            val host = uri.host ?: return false
            return when (uri.scheme) {
                "https" -> true
                "http" -> host == "10.0.2.2" || host == "localhost"
                else -> false
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val readerOn by PostReaderAccessibilityService.connected.collectAsStateWithLifecycle()

    var confirmDelete by remember { mutableStateOf(false) }
    var showA11yDisclosure by remember { mutableStateOf(false) }

    if (confirmDelete) {
        ConfirmDialog(
            "Delete all my data?",
            "This removes your AI profile and all saved posts and comments from this device. It can't be undone.",
            "Delete everything",
            onConfirm = { vm.deleteAllData(); confirmDelete = false },
            onDismiss = { confirmDelete = false },
        )
    }
    if (showA11yDisclosure) {
        ConfirmDialog(
            "About the optional post reader",
            "This uses Android's Accessibility service. When you tap \"Read Post\" in the bubble, it reads the text visible in the LinkedIn app so it can be suggested comments for. " +
                "It only runs for LinkedIn, never taps, types, scrolls or posts anything, ignores text fields, and sends nothing until you review the text and tap Generate. " +
                "You can turn it off in Android settings at any time. Screenshot and paste modes work without it.",
            "I understand, open settings",
            onConfirm = { showA11yDisclosure = false; context.openAccessibilitySettings() },
            onDismiss = { showA11yDisclosure = false },
        )
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { PageHeader("Settings") }

        item {
            Group("Floating bubble") {
                Label("Size")
                ChoiceRow(BubbleSize.entries, s.bubbleSize, { v -> vm.update { it.copy(bubbleSize = v) } }, { it.label })
                SwitchRow("Idle pulse", "A soft halo while the bubble is waiting.", s.bubblePulse, { v -> vm.update { it.copy(bubblePulse = v) } })
                Text(
                    "Drag the bubble anywhere. It snaps to the nearest edge.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton("Reset position", vm::resetBubble)
            }
        }
        item {
            Group("Appearance") {
                ChoiceRow(ThemeMode.entries, s.themeMode, { v -> vm.update { it.copy(themeMode = v) } }, { it.label })
            }
        }
        item {
            Group("Writing defaults") {
                Label("Default comment language")
                ChoiceRow(CommentLanguage.entries, profile.preferredLanguage, { v -> vm.updateProfile { it.copy(preferredLanguage = v) } }, { it.label })
                Label("Default tone")
                ChoiceRow(WritingTone.entries, profile.tone, { v -> vm.updateProfile { it.copy(tone = v) } }, { it.label })
                Text(
                    "More style options live in the Profile tab.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { BackendGroup(s, vm) }
        item {
            Group("Privacy") {
                SwitchRow(
                    "Send profile details", "Include your skills and experience in AI requests. Off = only your tone and length preferences are sent.",
                    s.sendProfileDetails, { v -> vm.update { it.copy(sendProfileDetails = v) } },
                )
                SwitchRow(
                    "Save history on this device", "Keep analysed posts and generated comments. Stored locally only.",
                    s.saveHistory, { v -> vm.update { it.copy(saveHistory = v) } },
                )
                Text(
                    "Screenshots are read on your phone and never saved or uploaded. Only the post text you review is sent to generate comments, and the app never likes, comments or shares for you.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton("Delete all my data", { confirmDelete = true }, Modifier.fillMaxWidth())
            }
        }
        item {
            Group("Optional post reader") {
                Text(
                    if (readerOn) "Enabled. \"Read Post\" appears in the bubble menu when you're in LinkedIn."
                    else "Off. Lets the bubble read the visible LinkedIn text instead of taking a screenshot.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                )
                SecondaryButton(if (readerOn) "Manage in Android settings" else "Learn more and enable", { showA11yDisclosure = true })
            }
        }
        item {
            Group("About") {
                Text("CommentX AI ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "You stay in control: nothing is posted until you paste and publish it yourself.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton("Contact support", {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${BuildConfig.SUPPORT_EMAIL}"))
                            .putExtra(Intent.EXTRA_SUBJECT, "CommentX AI ${BuildConfig.VERSION_NAME} support")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                })
            }
        }
    }
}

@Composable
private fun BackendGroup(s: AppSettings, vm: SettingsViewModel) {
    var url by remember(s.baseUrlOverride) { mutableStateOf(s.baseUrlOverride) }
    var key by remember(s.accessToken) { mutableStateOf(s.accessToken) }
    var saved by remember { mutableStateOf(false) }
    val valid = SettingsViewModel.isValidBackendUrl(url)
    LaunchedEffect(url, key) { saved = false }

    Group("AI backend") {
        CxTextField(
            url, { url = it }, "Backend URL", singleLine = true,
            placeholder = "Leave blank to use the build default",
            isError = !valid,
            supportingText = if (valid) "Requests go to your CommentX server. No AI key is stored in this app." else "Use https:// (http is allowed only for 10.0.2.2 or localhost).",
        )
        CxTextField(key, { key = it }, "Access key", singleLine = true, password = true, supportingText = "Stored encrypted with the Android Keystore.")
        PrimaryButton(
            if (saved) "Saved" else "Save backend settings",
            { vm.update { it.copy(baseUrlOverride = url.trim(), accessToken = key.trim()) }; saved = true },
            enabled = valid && !saved,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title)
        CxCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
}
