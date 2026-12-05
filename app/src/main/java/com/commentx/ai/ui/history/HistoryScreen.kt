package com.commentx.ai.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.commentx.ai.domain.model.CommentStyle
import com.commentx.ai.domain.model.HistoryItem
import com.commentx.ai.domain.repository.HistoryRepository
import com.commentx.ai.ui.components.ChoiceChip
import com.commentx.ai.ui.components.ConfirmDialog
import com.commentx.ai.ui.components.CxCard
import com.commentx.ai.ui.components.CxTextField
import com.commentx.ai.ui.components.EmptyState
import com.commentx.ai.ui.components.PageHeader
import com.commentx.ai.ui.components.Tag
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(private val history: HistoryRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val style = MutableStateFlow<CommentStyle?>(null)

    val items: StateFlow<List<HistoryItem>?> =
        combine(query.debounce(250), style) { q, s -> q to s }
            .flatMapLatest { (q, s) -> history.observe(q, s) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun copied(commentId: Long) {
        viewModelScope.launch { history.markCopied(commentId) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { history.delete(id) }
    }
}

@Composable
fun HistoryScreen(vm: HistoryViewModel = hiltViewModel()) {
    val query by vm.query.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val entries by vm.items.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var deleting by remember { mutableStateOf<HistoryItem?>(null) }

    deleting?.let { item ->
        ConfirmDialog(
            "Delete this entry?", "The post and its comments will be removed from this device.", "Delete",
            onConfirm = { vm.delete(item.id); deleting = null }, onDismiss = { deleting = null },
        )
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("History", "Posts you've analysed and the comments you got") }
        item {
            CxTextField(query, { vm.query.value = it }, "Search posts and comments", singleLine = true)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().then(Modifier)) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { ChoiceChip("All", style == null, { vm.style.value = null }) }
                    items(CommentStyle.entries) { s -> ChoiceChip(s.label, style == s, { vm.style.value = if (style == s) null else s }) }
                }
            }
        }
        val list = entries
        when {
            list == null -> Unit
            list.isEmpty() -> item {
                EmptyState(
                    if (query.isNotBlank() || style != null) Icons.Rounded.Search else Icons.Rounded.History,
                    if (query.isNotBlank() || style != null) "No matches" else "No history yet",
                    if (query.isNotBlank() || style != null) "Try a different word or clear the filter."
                    else "Analysed posts will appear here. History stays on this device, and you can turn it off in Settings.",
                )
            }
            else -> items(list, key = { it.id }) { item ->
                var expanded by remember { mutableStateOf(false) }
                CxCard(Modifier.fillMaxWidth(), onClick = { expanded = !expanded }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.author.ifBlank { "LinkedIn post" }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    android.text.format.DateUtils.getRelativeTimeSpanString(item.createdAt).toString(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton({ deleting = item }) { Icon(Icons.Rounded.Delete, "Delete entry", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Text(
                            item.postText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        )
                        AnimatedVisibility(expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                item.comments.forEach { c ->
                                    Column(
                                        Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Tag(c.style.label)
                                            Row(Modifier.weight(1f)) {}
                                            IconButton({ clipboard.setText(AnnotatedString(c.text)); vm.copied(c.id) }) {
                                                Icon(Icons.Rounded.ContentCopy, "Copy ${c.style.label} comment", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Text(c.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
