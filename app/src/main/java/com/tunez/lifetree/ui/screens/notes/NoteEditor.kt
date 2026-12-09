package com.tunez.lifetree.ui.screens.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tunez.lifetree.viewmodel.notes.NoteEditorState
import com.tunez.lifetree.viewmodel.notes.NotesUiState
import com.tunez.lifetree.viewmodel.notes.NotesViewModel
import com.tunez.lifetree.ui.components.FormFieldShape

@Composable
internal fun NoteEditor(state: NotesUiState, editor: NoteEditorState, model: NotesViewModel, onSignIn: () -> Unit) {
    val draft = editor.draft
    if (draft == null) {
        Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            if (state.loading && !state.refreshing) CircularProgressIndicator()
            else NotesErrorMessage(state.error, onSignIn, onRetry = model::reload)
        }
        return
    }

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var createTag by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val colorScheme = MaterialTheme.colorScheme
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surfaceContainerLow,
        unfocusedContainerColor = colorScheme.surfaceContainerLow,
        unfocusedBorderColor = colorScheme.outlineVariant
    )
    Column(
        Modifier.widthIn(max = 820.dp).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!createTag && !showPicker) NotesErrorMessage(state.error, onSignIn)
        if (state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedTextField(
            value = draft.title,
            onValueChange = { model.changeDraft { current -> current.copy(title = it) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Заголовок") },
            textStyle = MaterialTheme.typography.titleMedium,
            shape = FormFieldShape,
            colors = fieldColors,
            singleLine = true,
            enabled = !state.busy,
            isError = draft.title.isNotEmpty() && !draft.validTitle,
            supportingText = {
                if (draft.title.isNotEmpty() && !draft.validTitle) Text("Введите заголовок длиной до 200 символов")
            }
        )
        OutlinedTextField(
            value = draft.content,
            onValueChange = { model.changeDraft { current -> current.copy(content = it) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Содержимое") },
            shape = FormFieldShape,
            colors = fieldColors,
            enabled = !state.busy,
            minLines = 8,
            maxLines = 18
        )
        Surface(shape = shape, color = colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Закрепить заметку", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(
                    checked = draft.pinned,
                    onCheckedChange = { model.changeDraft { current -> current.copy(pinned = it) } },
                    enabled = !state.busy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colorScheme.onPrimary,
                        checkedTrackColor = colorScheme.primary,
                        uncheckedThumbColor = colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = colorScheme.surfaceContainerHighest,
                        uncheckedBorderColor = colorScheme.outline
                    )
                )
            }
        }
        Surface(shape = shape, color = colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val attached = state.tags.filter { it.id in draft.tagIds }
                if (attached.isEmpty()) {
                    Text("Теги не выбраны", style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                } else {
                    NoteTagStrip(attached)
                }
                TextButton(onClick = { showPicker = true }, enabled = !state.busy) {
                    Text("Добавить или убрать теги")
                }
            }
        }
    }

    if (createTag) {
        TagEditorDialog(
            tag = null,
            busy = state.saving,
            error = state.error,
            onSignIn = onSignIn,
            onDismiss = {
                createTag = false
                model.clearError()
            },
            onSave = { name, color ->
                model.saveTag(null, name, color, attach = true) { createTag = false }
            }
        )
    } else if (showPicker) {
        TagPickerDialog(
            tags = state.tags,
            chosen = draft.tagIds,
            onToggle = { id ->
                model.changeDraft { current ->
                    val updated = if (id in current.tagIds) current.tagIds - id else current.tagIds + id
                    current.copy(tagIds = updated)
                }
            },
            onCreate = {
                model.clearError()
                createTag = true
            },
            onDismiss = { showPicker = false }
        )
    }
}
