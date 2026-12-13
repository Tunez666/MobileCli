package com.tunez.lifetree.ui.screens.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tunez.lifetree.data.model.note.Tag
import com.tunez.lifetree.ui.components.NavigationIcon
import com.tunez.lifetree.ui.components.NavigationSymbol
import com.tunez.lifetree.viewmodel.notes.NotesError
import com.tunez.lifetree.viewmodel.notes.NotesUiState
import com.tunez.lifetree.viewmodel.notes.NotesViewModel
import com.tunez.lifetree.ui.components.FormFieldShape
import com.tunez.lifetree.ui.components.FormDialogShape

private val tagPalette = listOf(
    null to "Без цвета",
    "#3498DB" to "Синий",
    "#27AE60" to "Зелёный",
    "#F39C12" to "Оранжевый",
    "#E74C3C" to "Красный",
    "#9B59B6" to "Фиолетовый",
    "#16A085" to "Бирюзовый"
)

@Composable
internal fun NoteTagStrip(tags: List<Tag>) {
    if (tags.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tags.forEach { tag ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                TagLabel(tag, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
internal fun TagLabel(tag: Tag, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ColorDot(tag.color)
        Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ColorDot(hex: String?) {
    val color = parseTagColor(hex) ?: MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(12.dp)) { drawCircle(color) }
}

private fun parseTagColor(hex: String?): Color? {
    val raw = hex?.removePrefix("#") ?: return null
    val expanded = if (raw.length == 3 || raw.length == 4) raw.map { "$it$it" }.joinToString("") else raw
    val argb = when (expanded.length) {
        6 -> "FF$expanded"
        8 -> expanded.takeLast(2) + expanded.take(6)
        else -> return null
    }
    return argb.toLongOrNull(16)?.let { Color(it.toInt()) }
}

@Composable
internal fun TagPickerDialog(
    tags: List<Tag>,
    chosen: Set<Int>,
    onToggle: (Int) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        shape = FormDialogShape,
        title = { Text("Теги заметки") },
        text = {
            if (tags.isEmpty()) Text("В этом пространстве пока нет тегов")
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(tags, key = { it.id }) { tag ->
                    val checked = tag.id in chosen
                    Row(
                        Modifier.fillMaxWidth().toggleable(
                            value = checked,
                            role = Role.Checkbox,
                            onValueChange = { onToggle(tag.id) }
                        ).padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked, onCheckedChange = null)
                        TagLabel(tag)
                    }
                }
            }
        },
        onDismissRequest = onDismiss,
        dismissButton = { TextButton(onClick = onCreate) { Text("Новый тег") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } }
    )
}

@Composable
internal fun ManageTagsDialog(state: NotesUiState, model: NotesViewModel, onSignIn: () -> Unit, onDismiss: () -> Unit) {
    var create by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Int?>(null) }
    val editing = state.tags.find { it.id == editId }
    val deleting = state.tags.find { it.id == deleteId }

    when {
        create || editing != null -> TagEditorDialog(
            tag = editing,
            busy = state.saving,
            error = state.error,
            onSignIn = onSignIn,
            onDismiss = {
                create = false
                editId = null
                model.clearError()
            },
            onSave = { name, color, version ->
                model.saveTag(editId, name, color, attach = false, version = version) {
                    create = false
                    editId = null
                }
            }
        )
        deleting != null -> ConfirmNotesAction(
            title = "Удалить тег?",
            message = "Тег «${deleting.name}» будет удалён из пространства. Связанные заметки сохранятся.",
            confirmLabel = "Удалить",
            busy = state.busy,
            error = state.error,
            onSignIn = onSignIn,
            onDismiss = {
                deleteId = null
                model.clearError()
            },
            onConfirm = { model.deleteTag(deleting.id) { deleteId = null } }
        )
        else -> AlertDialog(
            shape = FormDialogShape,
            title = { Text("Управление тегами") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotesErrorMessage(state.error, onSignIn, onRetry = model::reload)
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (state.tags.isEmpty()) Text("В этом пространстве пока нет тегов")
                    else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                        items(state.tags, key = { it.id }) { tag ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                TagLabel(tag)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        enabled = !state.busy,
                                        onClick = {
                                            model.clearError()
                                            editId = tag.id
                                        }
                                    ) { Text("Изменить") }
                                    TextButton(
                                        enabled = !state.busy,
                                        onClick = {
                                            model.clearError()
                                            deleteId = tag.id
                                        }
                                    ) { Text("Удалить", color = if (state.busy) Color.Unspecified else MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            },
            onDismissRequest = { if (!state.busy) onDismiss() },
            dismissButton = { TextButton(onClick = onDismiss, enabled = !state.busy) { Text("Закрыть") } },
            confirmButton = {
                TextButton(
                    enabled = !state.busy,
                    onClick = {
                        model.clearError()
                        create = true
                    }
                ) { Text("Новый тег") }
            }
        )
    }
}

@Composable
internal fun TagEditorDialog(
    tag: Tag?,
    busy: Boolean,
    error: NotesError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String?, Int?) -> Unit
) {
    val version by rememberSaveable(tag?.id) { mutableStateOf(tag?.version) }
    var name by rememberSaveable(tag?.id) { mutableStateOf(tag?.name.orEmpty()) }
    var color by rememberSaveable(tag?.id) { mutableStateOf(tag?.color) }
    val trimmed = name.trim()
    val valid = trimmed.isNotEmpty() && Character.codePointCount(trimmed, 0, trimmed.length) <= 50
    val palette = if (tag?.color != null && tagPalette.none { it.first.equals(tag.color, ignoreCase = true) }) {
        tagPalette + (tag.color to "Текущий цвет")
    } else tagPalette

    AlertDialog(
        shape = FormDialogShape,
        title = { Text(if (tag == null) "Новый тег" else "Изменить тег") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    shape = FormFieldShape,
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    enabled = !busy,
                    isError = name.isNotEmpty() && !valid,
                    supportingText = {
                        if (name.isNotEmpty() && !valid) Text("От 1 до 50 символов")
                    }
                )
                Text("Цвет", style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    palette.forEach { (hex, label) ->
                        val selected = hex.equals(color, ignoreCase = true)
                        val colors = MaterialTheme.colorScheme
                        FilterChip(
                            selected = selected,
                            enabled = !busy,
                            onClick = { color = hex },
                            leadingIcon = { ColorDot(hex) },
                            trailingIcon = if (selected) {
                                { NavigationIcon(NavigationSymbol.Check, colors.onPrimaryContainer) }
                            } else null,
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.onPrimaryContainer
                            ),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) colors.primary else colors.outlineVariant
                            )
                        )
                    }
                }
                NotesErrorMessage(error, onSignIn)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        onDismissRequest = { if (!busy) onDismiss() },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") } },
        confirmButton = {
            TextButton(onClick = { onSave(name, color, version) }, enabled = valid && !busy) { Text("Сохранить") }
        }
    )
}
