package com.tunez.lifetree.data.sync

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

internal class OfflineValidation(message: String) : IllegalArgumentException(message)

internal enum class EntityKind(val wire: String) {
    Workspace("workspace"), Task("task"), Note("note"), Tag("tag"), NoteTag("noteTag");

    companion object {
        fun fromWire(value: String) = entries.single { it.wire == value }
    }
}

internal data class EntityKey(val kind: EntityKind, val uuid: String)
internal data class Record(val key: EntityKey, val alias: Int, val version: Int, val data: JsonObject?)
internal enum class OperationState { Pending, Conflict, Rejected }

internal data class OutboxItem(
    val order: Long,
    val request: WireOperation,
    val before: JsonObject?,
    val draft: JsonObject?,
    val refs: Set<String>,
    val attempts: Int,
    val state: OperationState,
    val problem: String?
) {
    val key get() = EntityKey(EntityKind.fromWire(request.entityType), request.entityId)
}

internal fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.number(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull
internal fun JsonObject.flag(name: String): Boolean? = (get(name) as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.required(name: String): String = checkNotNull(string(name))
internal fun String.asObject(): JsonObject = Json.decodeFromString(this)

internal fun fields(vararg values: Pair<String, Any?>): JsonObject = JsonObject(values.associate { (key, value) ->
    key to when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        else -> error("Unsupported sync payload field")
    }
})

internal fun JsonObject.overlay(patch: JsonObject) = JsonObject(this + patch)

internal fun JsonObject.references() =
    listOfNotNull(string("workspaceId"), string("noteId"), string("tagId")).toSet()

internal fun utcTimestamp(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}.format(Date())

internal fun payloadWithinLimit(payload: JsonObject?): Boolean =
    payload == null || payload.toString().toByteArray(Charsets.UTF_8).size <= 16 * 1024

