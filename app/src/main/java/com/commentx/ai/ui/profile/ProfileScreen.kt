package com.commentx.ai.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.commentx.ai.domain.model.CommentLanguage
import com.commentx.ai.domain.model.CommentLength
import com.commentx.ai.domain.model.Education
import com.commentx.ai.domain.model.Experience
import com.commentx.ai.domain.model.ExpertiseLevel
import com.commentx.ai.domain.model.Formality
import com.commentx.ai.domain.model.Project
import com.commentx.ai.domain.model.UserProfile
import com.commentx.ai.domain.model.WritingTone
import com.commentx.ai.domain.repository.ProfileRepository
import com.commentx.ai.ui.components.ChoiceRow
import com.commentx.ai.ui.components.CxCard
import com.commentx.ai.ui.components.CxTextField
import com.commentx.ai.ui.components.FormDialog
import com.commentx.ai.ui.components.PageHeader
import com.commentx.ai.ui.components.PrimaryButton
import com.commentx.ai.ui.components.SectionHeader
import com.commentx.ai.ui.components.TagEditor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(private val repo: ProfileRepository) : ViewModel() {
    private var saved = UserProfile()
    private val _draft = MutableStateFlow<UserProfile?>(null)
    val draft: StateFlow<UserProfile?> = _draft.asStateFlow()
    private val _dirty = MutableStateFlow(false)
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    init {
        viewModelScope.launch {
            saved = repo.profile.first()
            _draft.value = saved
        }
    }

    fun edit(transform: (UserProfile) -> UserProfile) {
        _draft.update { it?.let(transform) }
        _dirty.value = _draft.value != saved
    }

    fun save() {
        val current = _draft.value ?: return
        viewModelScope.launch {
            repo.save(current)
            saved = current
            _dirty.value = false
        }
    }
}

@Composable
fun ProfileScreen(vm: ProfileViewModel = hiltViewModel()) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val dirty by vm.dirty.collectAsStateWithLifecycle()
    val p = draft ?: return

    var dialog by remember { mutableStateOf<String?>(null) }
    when (dialog) {
        "project" -> FormDialog("Add project", listOf("Name" to false, "What it does / your role" to true), {
            vm.edit { pr -> pr.copy(projects = pr.projects + Project(it[0].trim(), it[1].trim())) }; dialog = null
        }, { dialog = null })
        "experience" -> FormDialog("Add experience", listOf("Role" to false, "Company" to false, "What you did" to true), {
            vm.edit { pr -> pr.copy(experience = pr.experience + Experience(it[0].trim(), it[1].trim(), it[2].trim())) }; dialog = null
        }, { dialog = null })
        "education" -> FormDialog("Add education", listOf("Degree" to false, "Institution" to false), {
            vm.edit { pr -> pr.copy(education = pr.education + Education(it[0].trim(), it[1].trim())) }; dialog = null
        }, { dialog = null })
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PageHeader("AI profile", "Comments are written from this. Only list what's true.", Modifier.weight(1f))
            }
        }
        item {
            PrimaryButton("Save changes", vm::save, Modifier.fillMaxWidth(), enabled = dirty)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader("About you")
                CxTextField(p.fullName, { v -> vm.edit { it.copy(fullName = v) } }, "Full name", singleLine = true)
                CxTextField(p.headline, { v -> vm.edit { it.copy(headline = v) } }, "Professional headline", singleLine = true)
                CxTextField(p.about, { v -> vm.edit { it.copy(about = v.take(600)) } }, "About", minLines = 3, maxLines = 6, supportingText = "${p.about.length}/600")
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionHeader("Expertise")
                TagEditor("Skills", p.skills, { v -> vm.edit { it.copy(skills = v) } })
                TagEditor("Programming languages", p.programmingLanguages, { v -> vm.edit { it.copy(programmingLanguages = v) } })
                TagEditor("Frameworks", p.frameworks, { v -> vm.edit { it.copy(frameworks = v) } })
                TagEditor("Technologies", p.technologies, { v -> vm.edit { it.copy(technologies = v) } })
                TagEditor("Interests", p.interests, { v -> vm.edit { it.copy(interests = v) } })
            }
        }
        item {
            ListSection("Projects", onAdd = { dialog = "project" }) {
                p.projects.forEachIndexed { i, pr ->
                    EntryCard(pr.name, pr.description) { vm.edit { it.copy(projects = it.projects.filterIndexed { j, _ -> j != i }) } }
                }
            }
        }
        item {
            ListSection("Work experience", onAdd = { dialog = "experience" }) {
                p.experience.forEachIndexed { i, e ->
                    EntryCard("${e.role}${if (e.company.isNotBlank()) " · ${e.company}" else ""}", e.summary) {
                        vm.edit { it.copy(experience = it.experience.filterIndexed { j, _ -> j != i }) }
                    }
                }
            }
        }
        item {
            ListSection("Education", onAdd = { dialog = "education" }) {
                p.education.forEachIndexed { i, e ->
                    EntryCard(e.degree, e.institution) { vm.edit { it.copy(education = it.education.filterIndexed { j, _ -> j != i }) } }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader("Writing style")
                LabeledChoice("Comment language") { ChoiceRow(CommentLanguage.entries, p.preferredLanguage, { v -> vm.edit { it.copy(preferredLanguage = v) } }, { it.label }) }
                LabeledChoice("Tone") { ChoiceRow(WritingTone.entries, p.tone, { v -> vm.edit { it.copy(tone = v) } }, { it.label }) }
                LabeledChoice("Technical expertise") { ChoiceRow(ExpertiseLevel.entries, p.expertise, { v -> vm.edit { it.copy(expertise = v) } }, { it.label }) }
                LabeledChoice("Formality") { ChoiceRow(Formality.entries, p.formality, { v -> vm.edit { it.copy(formality = v) } }, { it.label }) }
                LabeledChoice("Comment length") { ChoiceRow(CommentLength.entries, p.commentLength, { v -> vm.edit { it.copy(commentLength = v) } }, { it.label }) }
                CxTextField(
                    p.personality, { v -> vm.edit { it.copy(personality = v.take(200)) } }, "Writing personality",
                    placeholder = "e.g. direct, curious, dry humour, no exclamation marks", minLines = 2, maxLines = 4,
                )
            }
        }
    }
}

@Composable
private fun LabeledChoice(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        content()
    }
}

@Composable
private fun ListSection(title: String, onAdd: () -> Unit, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title) {
            IconButton(onAdd) { Icon(Icons.Rounded.Add, "Add ${title.lowercase()}", tint = MaterialTheme.colorScheme.primary) }
        }
        content()
    }
}

@Composable
private fun EntryCard(title: String, body: String, onRemove: () -> Unit) {
    CxCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                if (body.isNotBlank()) Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onRemove) { Icon(Icons.Rounded.Delete, "Remove $title", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
