package com.tunez.lifetree.data.sync

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal class OfflineStore(context: Context) : SQLiteOpenHelper(context, "lifetree_offline.db", null, 1) {
    private val _changes = MutableStateFlow(0L)
    val changes = _changes.asStateFlow()

    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE identities (
                alias INTEGER PRIMARY KEY AUTOINCREMENT, account INTEGER NOT NULL,
                kind TEXT NOT NULL, uuid TEXT NOT NULL, UNIQUE(account, kind, uuid)
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE snapshots (
                alias INTEGER PRIMARY KEY REFERENCES identities(alias) ON DELETE CASCADE,
                version INTEGER NOT NULL, data TEXT
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE outbox (
                seq INTEGER PRIMARY KEY AUTOINCREMENT,
                alias INTEGER NOT NULL REFERENCES identities(alias) ON DELETE CASCADE,
                operation_id TEXT NOT NULL UNIQUE, verb TEXT NOT NULL,
                base_version INTEGER, payload TEXT, before_data TEXT, draft TEXT, refs TEXT NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0, state TEXT NOT NULL DEFAULT 'Pending', problem TEXT
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX outbox_alias ON outbox(alias, seq)")
        db.execSQL("CREATE TABLE sync_meta (account INTEGER PRIMARY KEY, cursor TEXT NOT NULL)")
        db.execSQL("CREATE TABLE installation (singleton INTEGER PRIMARY KEY CHECK(singleton = 1), device TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Миграция локальной базы с $oldVersion на $newVersion отсутствует")
    }

    suspend fun <T> read(account: Int, block: AccountTransaction.() -> T): T =
        transaction(account, notify = false, block = block)

    suspend fun <T> write(account: Int, notify: Boolean = true, block: AccountTransaction.() -> T): T =
        transaction(account, notify, block)

    private suspend fun <T> transaction(
        account: Int,
        notify: Boolean,
        block: AccountTransaction.() -> T
    ): T = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        val result = try {
            AccountTransaction(db, account).block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        if (notify) _changes.update { it + 1 }
        result
    }
}

internal class AccountTransaction(private val db: SQLiteDatabase, private val account: Int) {
    private val owner get() = arrayOf(account.toString())

    fun cursor(): String? = db.rawQuery("SELECT cursor FROM sync_meta WHERE account=?", owner).use {
        if (it.moveToFirst()) it.getString(0) else null
    }

    fun deviceId(): String {
        db.execSQL(
            "INSERT OR IGNORE INTO installation(singleton, device) VALUES(1, ?)",
            arrayOf(UUID.randomUUID().toString())
        )
        return db.rawQuery("SELECT device FROM installation WHERE singleton=1", null).use {
            check(it.moveToFirst())
            it.getString(0)
        }
    }

    private fun saveCursor(cursor: String) {
        db.execSQL("INSERT OR REPLACE INTO sync_meta(account,cursor) VALUES(?,?)", arrayOf<Any?>(account, cursor))
    }

    fun purge() {
        db.delete("identities", "account=?", owner)
        db.delete("sync_meta", "account=?", owner)
    }

    fun clearCacheIfClean() {
        if (outbox().isEmpty()) purge()
    }

    private fun identity(key: EntityKey): Int {
        val existing = db.rawQuery(
            "SELECT alias FROM identities WHERE account=? AND kind=? AND uuid=?",
            arrayOf(account.toString(), key.kind.wire, key.uuid)
        ).use {
            if (it.moveToFirst()) it.getInt(0) else null
        }
        if (existing != null) return existing
        val row = ContentValues().apply {
            put("account", account)
            put("kind", key.kind.wire)
            put("uuid", key.uuid)
        }
        val alias = db.insertOrThrow("identities", null, row)
        check(alias in 1L..Int.MAX_VALUE.toLong())
        return alias.toInt()
    }

    private fun snapshots(): Map<EntityKey, Record> = buildMap {
        db.rawQuery("""
            SELECT i.kind,i.uuid,i.alias,s.version,s.data FROM identities i
            JOIN snapshots s ON s.alias=i.alias WHERE i.account=?
        """.trimIndent(), owner).use { rows ->
            while (rows.moveToNext()) {
                val key = EntityKey(EntityKind.fromWire(rows.getString(0)), rows.getString(1))
                put(key, Record(key, rows.getInt(2), rows.getInt(3), rows.getString(4)?.asObject()))
            }
        }
    }

    private fun snapshot(key: EntityKey): Record? {
        return db.rawQuery("""
            SELECT i.alias,s.version,s.data FROM identities i
            JOIN snapshots s ON s.alias=i.alias WHERE i.account=? AND i.kind=? AND i.uuid=?
        """.trimIndent(), arrayOf(account.toString(), key.kind.wire, key.uuid)).use { rows ->
            if (!rows.moveToFirst()) null
            else Record(key, rows.getInt(0), rows.getInt(1), rows.getString(2)?.asObject())
        }
    }

    private fun putServer(key: EntityKey, version: Int, data: JsonObject?, bootstrap: Boolean = false) {
        if (data != null) {
            check(data.required("syncId") == key.uuid && data.number("version") == version)
        }
        val alias = identity(key)
        val current = snapshot(key)
        if (!bootstrap && current != null && current.version > version) return
        val row = ContentValues().apply {
            put("alias", alias)
            put("version", version)
            put("data", data?.toString())
        }
        check(db.replaceOrThrow("snapshots", null, row) != -1L)
    }

    fun applyBootstrap(result: Bootstrap) {
        // Keep aliases and Outbox, even for entities missing from the new confirmed snapshot.
        db.execSQL("DELETE FROM snapshots WHERE alias IN (SELECT alias FROM identities WHERE account=?)", arrayOf(account))
        result.data.groups().forEach { (kind, group) ->
            group.forEach { data ->
                putServer(EntityKey(kind, data.required("syncId")), checkNotNull(data.number("version")), data, bootstrap = true)
            }
        }
        detectConflicts(bootstrap = true)
        saveCursor(result.cursor)
    }

    fun applyPage(page: PullResponse) {
        page.changes.forEach { change ->
            putServer(EntityKey(EntityKind.fromWire(change.entityType), change.entityId), change.version, change.data)
        }
        if (page.changes.isNotEmpty()) detectConflicts(bootstrap = false)
        saveCursor(page.nextCursor)
    }

    fun outbox(): List<OutboxItem> = buildList {
        db.rawQuery("""
            SELECT o.seq,o.operation_id,i.kind,i.uuid,o.verb,o.base_version,o.payload,
                   o.before_data,o.draft,o.refs,o.attempts,o.state,o.problem
            FROM outbox o JOIN identities i ON i.alias=o.alias
            WHERE i.account=? ORDER BY o.seq
        """.trimIndent(), owner).use { rows ->
            while (rows.moveToNext()) {
                add(OutboxItem(
                    order = rows.getLong(0),
                    request = WireOperation(
                        rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                        if (rows.isNull(5)) null else rows.getInt(5), rows.getString(6)?.asObject()
                    ),
                    before = rows.getString(7)?.asObject(),
                    draft = rows.getString(8)?.asObject(),
                    refs = rows.getString(9).split(',').filter(String::isNotEmpty).toSet(),
                    attempts = rows.getInt(10),
                    state = OperationState.valueOf(rows.getString(11)),
                    problem = rows.getString(12)
                ))
            }
        }
    }

    fun nextOperation(): OutboxItem? {
        val queue = outbox()
        return queue.firstOrNull { item ->
            item.state == OperationState.Pending &&
                (item.request.operation == "create" || item.request.baseVersion != null) &&
                queue.none { other ->
                    (other.key == item.key && other.order < item.order) ||
                        (other.key.uuid in item.refs &&
                            (other.request.operation == "create" || other.state != OperationState.Pending)) ||
                        (item.request.operation == "delete" && item.key.uuid in other.refs &&
                            other.state != OperationState.Pending) ||
                        waitsForPreviousLinkRemoval(item, other)
                }
        }
    }

    private fun waitsForPreviousLinkRemoval(item: OutboxItem, other: OutboxItem): Boolean {
        if (item.key.kind != EntityKind.NoteTag || other.key.kind != EntityKind.NoteTag ||
            item.key == other.key || item.request.operation != "create" || other.request.operation != "delete"
        ) return false
        if (other.order > item.order && snapshot(other.key)?.data == null) return false
        val link = item.draft ?: return false
        val previous = other.before ?: return false
        return link.required("noteId") == previous.required("noteId") &&
            link.required("tagId") == previous.required("tagId")
    }

    private fun detectConflicts(bootstrap: Boolean) {
        outbox().distinctBy { it.key }.forEach { item ->
            val base = item.request.baseVersion ?: return@forEach
            if (item.state != OperationState.Pending || item.attempts != 0) return@forEach
            val server = snapshot(item.key)
            if ((server != null && server.version > base) || (server == null && bootstrap)) {
                db.execSQL("UPDATE outbox SET state=? WHERE seq=?", arrayOf<Any?>(OperationState.Conflict.name, item.order))
            }
        }
    }

    fun markAttempt(item: OutboxItem) {
        db.execSQL("UPDATE outbox SET attempts=attempts+1 WHERE seq=?", arrayOf(item.order))
    }

    fun accept(item: OutboxItem, result: PushResult) {
        val version = checkNotNull(result.version)
        putServer(item.key, version, result.data)
        remove(item)
        outbox().firstOrNull { it.key == item.key && it.request.baseVersion == null }?.let { successor ->
            db.execSQL("UPDATE outbox SET base_version=? WHERE seq=? AND attempts=0", arrayOf<Any?>(version, successor.order))
        }
    }

    fun block(item: OutboxItem, result: PushResult, state: OperationState) {
        if (result.serverVersion != null) putServer(item.key, result.serverVersion, result.serverData)
        db.execSQL(
            "UPDATE outbox SET state=?,problem=? WHERE seq=?",
            arrayOf<Any?>(state.name, result.code, item.order)
        )
    }

    private fun remove(item: OutboxItem) {
        db.delete("outbox", "seq=?", arrayOf(item.order.toString()))
    }

    fun projection(): Projection {
        val records = snapshots().toMutableMap()
        outbox().forEach { item ->
            val current = records[item.key]
            val visible = when (item.request.operation) {
                "create" -> item.draft
                "update" -> current?.data?.let { data ->
                    data.overlay(checkNotNull(item.request.payload))
                        .overlay(fields("updatedAt" to item.draft?.string("updatedAt")))
                } ?: item.draft
                "delete" -> null
                else -> error("Unknown operation")
            }
            records[item.key] = Record(item.key, current?.alias ?: identity(item.key), current?.version ?: 0, visible)
        }
        return Projection(records)
    }

    fun create(kind: EntityKind, payload: JsonObject, extra: JsonObject = fields()): EntityKey {
        val key = EntityKey(kind, UUID.randomUUID().toString())
        val now = utcTimestamp()
        val draft = payload.overlay(extra).overlay(fields("syncId" to key.uuid, "createdAt" to now, "updatedAt" to now))
        enqueue(key, "create", payload, null, null, draft)
        return key
    }

    fun update(record: Record, payload: JsonObject, observedVersion: Int? = null) {
        if (payload.isEmpty()) return
        val before = checkNotNull(record.data)
        val draft = before.overlay(payload).overlay(fields("updatedAt" to utcTimestamp()))
        enqueue(record.key, "update", payload, baseFor(record, observedVersion), before, draft)
    }

    fun delete(record: Record, observedVersion: Int? = null) {
        enqueue(record.key, "delete", null, baseFor(record, observedVersion), record.data, null)
    }

    private fun baseFor(record: Record, observedVersion: Int?): Int? =
        if (outbox().any { it.key == record.key }) null else observedVersion?.takeIf { it > 0 } ?: record.version

    private fun enqueue(
        key: EntityKey,
        verb: String,
        payload: JsonObject?,
        base: Int?,
        before: JsonObject?,
        draft: JsonObject?
    ) {
        if (!payloadWithinLimit(payload)) {
            throw OfflineValidation("Изменение превышает лимит синхронизации: 16 КиБ на операцию.")
        }
        val row = ContentValues().apply {
            put("alias", identity(key))
            put("operation_id", UUID.randomUUID().toString())
            put("verb", verb)
            put("base_version", base)
            put("payload", payload?.toString())
            put("before_data", before?.toString())
            put("draft", draft?.toString())
            put("refs", (draft ?: before)?.references().orEmpty().joinToString(","))
        }
        check(db.insertOrThrow("outbox", null, row) != -1L)
    }

    fun problems(): List<SyncProblem> {
        val queue = outbox()
        return queue.filter { it.state != OperationState.Pending }.map { item ->
            val server = snapshot(item.key)
            SyncProblem(
                operationId = item.request.operationId,
                kind = item.key.kind,
                operation = item.request.operation,
                rejected = item.state == OperationState.Rejected,
                code = item.problem,
                local = queue.lastOrNull { it.key == item.key }?.let { it.draft ?: it.before },
                server = server?.data,
                canKeepLocal = canKeep(item, server)
            )
        }
    }

    private fun canKeep(item: OutboxItem, server: Record?): Boolean =
        server?.data != null ||
            (item.state == OperationState.Rejected && item.request.operation == "create" && server == null)

    fun resolve(operationId: String, keepLocal: Boolean) {
        val queue = outbox()
        val item = queue.firstOrNull { it.request.operationId == operationId && it.state != OperationState.Pending } ?: return
        val related = queue.filter { it.key == item.key }
        val server = snapshot(item.key)
        if (!keepLocal) {
            related.forEach(::remove)
            if (server?.data == null) {
                // A child has its own draft and must be resolved separately.
                queue.filter { it.attempts == 0 && item.key.uuid in it.refs }.forEach {
                    block(it, PushResult(it.request.operationId, it.key.uuid, "rejected", code = "PARENT_UNAVAILABLE"), OperationState.Rejected)
                }
            }
            return
        }
        require(canKeep(item, server)) { "Серверная запись больше недоступна." }
        val last = related.last()
        val draft = last.draft
        val pendingPatch = related.mapNotNull { it.request.payload }.fold(fields(), JsonObject::overlay)
        related.forEach(::remove)
        if (server?.data != null) {
            if (last.request.operation == "delete") {
                enqueue(item.key, "delete", null, server.version, server.data, null)
            } else {
                val immutable = setOf("workspaceId", "noteId", "tagId", "syncId", "createdAt", "updatedAt", "version")
                val patch = JsonObject(pendingPatch.filter { (key, value) -> key !in immutable && server.data[key] != value })
                if (patch.isNotEmpty()) enqueue(item.key, "update", patch, server.version, server.data, server.data.overlay(patch))
            }
        } else if (draft != null) {
            val payload = if (item.key.kind == EntityKind.Task) {
                JsonObject(pendingPatch - "status")
            } else pendingPatch
            enqueue(item.key, "create", payload, null, null, draft)
            if (item.key.kind == EntityKind.Task && (draft.string("status") ?: "todo") != "todo") {
                enqueue(item.key, "update", fields("status" to draft.string("status")), null, draft, draft)
            }
        }
    }
}

internal data class SyncProblem(
    val operationId: String,
    val kind: EntityKind,
    val operation: String,
    val rejected: Boolean,
    val code: String?,
    val local: JsonObject?,
    val server: JsonObject?,
    val canKeepLocal: Boolean
)

internal class Projection(private val records: Map<EntityKey, Record>) {
    fun raw(kind: EntityKind, id: Int): Record? = records.values.firstOrNull { it.key.kind == kind && it.alias == id }

    fun visible(kind: EntityKind, id: Int): Record =
        raw(kind, id)?.takeIf(::active) ?: throw IllegalArgumentException("Запись недоступна или была удалена.")

    fun list(kind: EntityKind): List<Record> = records.values.filter { it.key.kind == kind && active(it) }

    fun get(kind: EntityKind, uuid: String): Record? = records[EntityKey(kind, uuid)]?.takeIf(::active)

    fun get(key: EntityKey): Record = checkNotNull(get(key.kind, key.uuid))

    private fun active(record: Record): Boolean {
        val data = record.data ?: return false
        if (record.key.kind == EntityKind.Workspace) return true
        val workspace = data.string("workspaceId") ?: return false
        if (records[EntityKey(EntityKind.Workspace, workspace)]?.data == null) return false
        if (record.key.kind != EntityKind.NoteTag) return true
        return records[EntityKey(EntityKind.Note, data.required("noteId"))]?.data?.string("workspaceId") == workspace &&
            records[EntityKey(EntityKind.Tag, data.required("tagId"))]?.data?.string("workspaceId") == workspace
    }
}

