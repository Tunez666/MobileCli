package com.tunez.lifetree.data.sync

import com.tunez.lifetree.data.local.SessionCredentials
import com.tunez.lifetree.data.local.TokenStorage
import retrofit2.HttpException

internal class SyncEngine(
    private val store: OfflineStore,
    private val api: SyncApi,
    private val tokens: TokenStorage
) {
    // Returns true when further work needs WorkManager backoff.
    suspend fun synchronize(session: SessionCredentials): Boolean {
        val account = session.accountId
        if (store.read(account) { cursor() } == null) bootstrap(session)
        val device = store.write(account, notify = false) { deviceId() }
        var retry = false
        var sent = 0
        while (sent < 50) {
            requireCurrent(session)
            val item = store.write(account, notify = false) {
                nextOperation()?.also(::markAttempt)
            } ?: break
            val response = try {
                api.push(session.authorization, PushRequest(device, listOf(item.request)))
            } catch (error: java.io.IOException) {
                retry = true
                break
            } catch (error: HttpException) {
                if (error.code() == 429 || error.code() in 500..599) {
                    retry = true
                    break
                }
                throw error
            }
            requireCurrent(session)
            val envelope = response.results.single()
            check(envelope.operationId == item.request.operationId && envelope.entityId == item.key.uuid)
            val result = if (envelope.status == "duplicate") checkNotNull(envelope.originalResult) else envelope
            check(result.operationId == item.request.operationId && result.entityId == item.key.uuid)
            when (result.status) {
                "applied" -> store.write(account) { accept(item, result) }
                "conflict" -> store.write(account) { block(item, result, OperationState.Conflict) }
                "rejected" -> store.write(account) { block(item, result, OperationState.Rejected) }
                "retryable" -> {
                    retry = true
                    break
                }
                else -> error("Unknown push result")
            }
            sent++
        }
        // Pull also follows a partial push or a retryable response, without using a push cursor.
        var recovered = false
        repeat(30) {
            requireCurrent(session)
            val cursor = checkNotNull(store.read(account) { cursor() })
            val page = try {
                api.pull(session.authorization, cursor)
            } catch (error: HttpException) {
                if (error.code() != 410 || recovered) throw error
                bootstrap(session)
                recovered = true
                return@repeat
            }
            requireCurrent(session)
            val oldRevision = cursor.toBigInteger()
            val newRevision = page.nextCursor.toBigInteger()
            val revisions = page.changes.map { it.revision.toBigInteger() }
            check(revisions.zipWithNext().all { (previous, next) -> previous < next })
            check(revisions.firstOrNull()?.let { it > oldRevision } ?: !page.hasMore)
            check((revisions.lastOrNull() ?: oldRevision) == newRevision)
            store.write(account, notify = page.changes.isNotEmpty()) { applyPage(page) }
            if (!page.hasMore) return retry || store.read(account) { nextOperation() != null }
        }
        return true
    }

    private suspend fun bootstrap(session: SessionCredentials) {
        requireCurrent(session)
        val result = api.bootstrap(session.authorization)
        requireCurrent(session)
        store.write(session.accountId) { applyBootstrap(result) }
    }

    private suspend fun requireCurrent(session: SessionCredentials) {
        if (!session.matches(tokens.credentials())) throw SessionChanged()
    }
}

internal class SessionChanged : IllegalStateException()

