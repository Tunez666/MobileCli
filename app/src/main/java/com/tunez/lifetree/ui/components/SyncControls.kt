package com.tunez.lifetree.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.tunez.lifetree.data.sync.EntityKind
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.data.sync.SyncPhase
import com.tunez.lifetree.data.sync.SyncProblem
import com.tunez.lifetree.data.sync.SyncStatus
import com.tunez.lifetree.data.sync.string
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private fun SyncStatus.label(): String = when {
    phase == SyncPhase.SignIn -> "Для синхронизации нужно войти снова"
    problems.any { !it.rejected } -> "Требуется разрешить конфликт"
    problems.isNotEmpty() -> "Сервер отклонил изменения"
    !online -> "Автономный режим"
    phase == SyncPhase.Syncing -> "Синхронизация…"
    phase == SyncPhase.Error -> "Не удалось синхронизировать данные"
    pending > 0 -> "Есть несинхронизированные изменения"
    !ready -> "Ожидается первая загрузка данных"
    else -> "Все изменения синхронизированы"
}

@Composable
internal fun SyncStatusLine(status: SyncStatus, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val label = status.label()
    val color = when {
        status.problems.isNotEmpty() || status.phase == SyncPhase.Error -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        if (status.pending > 0) "$label · Операций: ${status.pending}" else label,
        modifier = modifier,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
internal fun SyncControls(status: SyncStatus, runtime: OfflineRuntime, onSignIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<String?>(null) }
    var resolving by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SyncStatusLine(status)
        if (status.phase == SyncPhase.SignIn) {
            Button(onClick = onSignIn) { Text("Войти снова") }
        } else {
            Button(
                onClick = {
                    if (!refreshing) {
                        refreshing = true
                        scope.launch {
                            try {
                                runtime.refreshFromServer()
                            } finally {
                                refreshing = false
                            }
                        }
                    }
                },
                enabled = status.online && !refreshing && status.phase != SyncPhase.Syncing
            ) {
                Text("Синхронизировать")
            }
        }
        status.problems.forEach { problem ->
            val title = problem.local?.string("title") ?: problem.local?.string("name") ?: problem.kind.label()
            TextButton(onClick = { selected = problem.operationId; error = false }) {
                Text(if (problem.rejected) "Отклонено: $title" else "Конфликт: $title")
            }
        }
    }

    val problem = status.problems.firstOrNull { it.operationId == selected }
    if (problem != null) {
        fun resolve(keepLocal: Boolean) {
            if (resolving) return
            resolving = true
            error = false
            scope.launch {
                try {
                    runtime.resolve(problem.operationId, keepLocal)
                    selected = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = true
                } finally {
                    resolving = false
                }
            }
        }
        ConflictDialog(
            problem = problem,
            busy = resolving,
            error = error,
            onDismiss = { if (!resolving) selected = null },
            onKeepLocal = { resolve(true) },
            onUseServer = { resolve(false) }
        )
    }
}

@Composable
private fun ConflictDialog(
    problem: SyncProblem,
    busy: Boolean,
    error: Boolean,
    onDismiss: () -> Unit,
    onKeepLocal: () -> Unit,
    onUseServer: () -> Unit
) {
    AlertDialog(
        shape = FormDialogShape,
        onDismissRequest = onDismiss,
        title = { Text(if (problem.rejected) "Изменение отклонено" else "Конфликт синхронизации") },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (problem.rejected) Text(problem.explanation())
                Text("Локальная версия", style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Text(if (problem.operation == "delete") "Запись помечена на удаление\n${problem.local.summary()}"
                    else problem.local.summary())
                }
                Text("Серверная версия", style = MaterialTheme.typography.titleSmall)
                SelectionContainer { Text(problem.server.summary()) }
                if (!problem.canKeepLocal) Text("Запись недоступна на сервере. Локальный текст можно скопировать и сохранить отдельно.")
                if (error) Text("Не удалось применить решение", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Column {
                if (problem.canKeepLocal) {
                    TextButton(onClick = onKeepLocal, enabled = !busy) {
                        Text(if (problem.rejected) "Отправить исправление" else "Использовать локальную")
                    }
                }
                TextButton(onClick = onUseServer, enabled = !busy) { Text("Использовать серверную") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Позже") } }
    )
}

private fun SyncProblem.explanation(): String = when (code) {
    "CONSTRAINT_VIOLATION" -> "Сервер отклонил изменение из-за ограничения данных. Проверьте название и связи записи."
    "PARENT_UNAVAILABLE", "ENTITY_NOT_FOUND" -> "Связанная запись недоступна."
    "PAYLOAD_TOO_LARGE" -> "Изменение превышает допустимый размер."
    else -> "Сохранённые локальные данные доступны ниже."
}

private fun JsonObject?.summary(): String {
    if (this == null) return "Запись отсутствует"
    return listOfNotNull(
        string("name"), string("title"), string("description"), string("content"), string("color"),
        string("status")?.let { status ->
            when (status) {
                "todo" -> "К выполнению"
                "in_progress" -> "В процессе"
                "done" -> "Выполнена"
                else -> null
            }
        },
        string("start_date")?.let { "Начало: ${it.take(10)}" },
        string("due_date")?.let { "Срок: ${it.take(10)}" },
        string("isPinned")?.let { if (it == "true") "Закреплена" else "Не закреплена" }
    ).filter(String::isNotEmpty).joinToString("\n").ifBlank { "Связь заметки с тегом" }
}

private fun EntityKind.label(): String = when (this) {
    EntityKind.Workspace -> "Пространство"
    EntityKind.Task -> "Задача"
    EntityKind.Note -> "Заметка"
    EntityKind.Tag -> "Тег"
    EntityKind.NoteTag -> "Связь заметки и тега"
}

