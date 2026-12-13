package com.tunez.lifetree.data.sync

import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.data.model.note.NoteTag
import com.tunez.lifetree.data.model.note.Tag
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.local.SessionCredentials
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class OfflineData(private val runtime: OfflineRuntime) {
    private val boundAccount = AtomicReference<Int?>(null)
    private val workspaceSelections = Mutex()
    val changes get() = runtime.store.changes

    suspend fun refreshFromServer() = runtime.refreshFromServer()

    suspend fun selectedWorkspaceId(): Int? {
        val account = session().accountId
        val uuid = try {
            runtime.tokens.selectedWorkspace(account)
        } catch (_: IOException) {
            null
        } ?: return null
        return runtime.store.read(account) { projection().get(EntityKind.Workspace, uuid)?.alias }
    }

    suspend fun rememberWorkspace(id: Int) = workspaceSelections.withLock {
        val account = session().accountId
        val uuid = runtime.store.read(account) {
            projection().raw(EntityKind.Workspace, id)?.takeIf { it.data != null }?.key?.uuid
        } ?: return@withLock
        try {
            runtime.tokens.selectWorkspace(account, uuid)
        } catch (_: IOException) {
            // The screen can still use the current selection in memory.
        }
    }

    suspend fun <T> read(block: Projection.() -> T): T =
        runtime.store.read(session().accountId) { projection().block() }

    suspend fun <T> edit(block: AccountTransaction.() -> T): T {
        val result = runtime.edit(session(), block)
        runtime.requestSync()
        return result
    }

    private suspend fun session(): SessionCredentials {
        val session = runtime.tokens.credentials() ?: throw IllegalStateException("Войдите в аккаунт.")
        boundAccount.compareAndSet(null, session.accountId)
        check(boundAccount.get() == session.accountId) { "Аккаунт изменился." }
        return session
    }
}

internal fun Record.workspace() = data!!.let {
    Workspace(alias, it.required("name"), it.string("description"), null, it.required("createdAt"), it.required("updatedAt"), version)
}

internal fun Projection.task(record: Record) = record.data!!.let {
    Task(
        id = record.alias,
        name = it.required("name"),
        description = it.string("description"),
        status = it.required("status"),
        start_date = it.string("start_date"),
        all_day = it.flag("all_day"),
        due_date = it.string("due_date"),
        createdAt = it.required("createdAt"),
        updatedAt = it.required("updatedAt"),
        workspaceId = get(EntityKind.Workspace, it.required("workspaceId"))?.alias,
        version = record.version
    )
}

internal fun Projection.tag(record: Record) = record.data!!.let {
    Tag(record.alias, checkNotNull(get(EntityKind.Workspace, it.required("workspaceId"))).alias, it.required("name"), it.string("color"), record.version)
}

internal fun Projection.note(record: Record) = record.data!!.let { data ->
    val links = list(EntityKind.NoteTag).filter { it.data?.string("noteId") == record.key.uuid }
    val tags = links.mapNotNull { link ->
        get(EntityKind.Tag, link.data!!.required("tagId"))?.let { NoteTag(tag(it), link.key.uuid) }
    }
    Note(
        id = record.alias,
        workspaceId = checkNotNull(get(EntityKind.Workspace, data.required("workspaceId"))).alias,
        title = data.required("title"),
        content = data.required("content"),
        isPinned = data.flag("isPinned") == true,
        createdAt = data.required("createdAt"),
        updatedAt = data.required("updatedAt"),
        tags = tags,
        version = record.version
    )
}

