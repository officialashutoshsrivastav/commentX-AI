@file:OptIn(ExperimentalFoundationApi::class)

package com.commentx.ai.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.domain.repository.SettingsRepository
import com.commentx.ai.ui.components.ChoiceRow
import com.commentx.ai.ui.components.CxCard
import com.commentx.ai.ui.components.CxTextField
import com.commentx.ai.ui.components.PrimaryButton
import com.commentx.ai.ui.components.SecondaryButton
import com.commentx.ai.ui.components.TagEditor
import com.commentx.ai.ui.components.canDrawOverlays
import com.commentx.ai.ui.components.openOverlaySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _draft = MutableStateFlow(UserProfile())
    val draft: StateFlow<UserProfile> = _draft.asStateFlow()

    init {
        viewModelScope.launch { _draft.value = profiles.profile.first() }
    }

    fun edit(transform: (UserProfile) -> UserProfile) = _draft.update(transform)

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            profiles.save(_draft.value)
            settings.update { it.copy(onboardingDone = true) }
            onDone()
        }
    }
}

private const val PAGES = 5

@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = hiltViewModel()) {
    val pager = rememberPagerState(pageCount = { PAGES })
    val scope = rememberCoroutineScope()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val last = pager.currentPage == PAGES - 1

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
        HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = false) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                when (page) {
                    0 -> InfoPage(
                        Icons.Rounded.AutoAwesome, "Your assistant, one tap away",
                        "CommentX AI floats above LinkedIn. Tap the bubble on a post and get five thoughtful comment ideas written in your voice, without leaving the app.",
                        listOf("You always copy and post comments yourself.", "Nothing is ever liked, commented or shared for you."),
                    )
                    1 -> InfoPage(
                        Icons.Rounded.Screenshot, "How it reads a post",
                        "When you tap Capture, Android shows its own screen-capture prompt. One screenshot is read on your phone to find the post text. You review the text before anything is sent.",
                        listOf("Permission is asked every time.", "The screenshot is never saved or uploaded.", "Prefer not to capture? Paste the text instead."),
                    )
                    2 -> PermissionsPage()
                    3 -> InfoPage(
                        Icons.Rounded.Lock, "Privacy, plainly",
                        "Only the post text you approve and your profile details are sent to generate comments. We don't collect your LinkedIn login, and history stays on this device.",
                        listOf("Delete all stored data anytime in Settings.", "You can stop sending profile details in Settings → Privacy."),
                    )
                    else -> ProfilePage(draft, vm::edit)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PAGES) { i ->
                    Box(
                        Modifier.height(6.dp).width(if (i == pager.currentPage) 22.dp else 6.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    )
                }
            }
            if (pager.currentPage > 0) TextButton({ scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) { Text("Back") }
            PrimaryButton(
                if (last) "Finish" else "Next",
                { if (last) vm.finish(onDone) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            )
        }
    }
}

@Composable
private fun InfoPage(icon: ImageVector, title: String, body: String, points: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        points.forEach { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text(p, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun PermissionsPage() {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(context.canDrawOverlays()) }
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsGranted = it }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { overlayGranted = context.canDrawOverlays() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.TouchApp, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text("Two quick permissions", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Both are optional right now. You can grant them later when you first start the assistant.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PermissionCard(
            "Display over other apps", "Lets the floating bubble appear on top of LinkedIn.",
            overlayGranted, "Allow",
        ) { context.openOverlaySettings() }
        if (Build.VERSION.SDK_INT >= 33) {
            PermissionCard(
                "Notifications", "Shows the \"assistant is running\" notice with a Stop button.",
                notificationsGranted, "Allow",
            ) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

@Composable
private fun PermissionCard(title: String, body: String, granted: Boolean, actionLabel: String, onClick: () -> Unit) {
    CxCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (granted) Icon(Icons.Rounded.Check, "Granted", tint = MaterialTheme.colorScheme.primary)
            else SecondaryButton(actionLabel, onClick)
        }
    }
}

@Composable
private fun ProfilePage(draft: UserProfile, edit: ((UserProfile) -> UserProfile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Make it sound like you", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "A few basics are enough to start. Comments only ever mention skills you list here. Add more later in the Profile tab.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CxTextField(draft.fullName, { v -> edit { it.copy(fullName = v) } }, "Full name", singleLine = true)
        CxTextField(draft.headline, { v -> edit { it.copy(headline = v) } }, "Professional headline", singleLine = true)
        TagEditor("Skills", draft.skills, { v -> edit { it.copy(skills = v) } }, placeholder = "e.g. Android, System design")
        Text("Comment language", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        ChoiceRow(CommentLanguage.entries, draft.preferredLanguage, { v -> edit { it.copy(preferredLanguage = v) } }, { it.label })
        Text("Tone", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        ChoiceRow(WritingTone.entries, draft.tone, { v -> edit { it.copy(tone = v) } }, { it.label })
    }
}
