package com.tunez.lifetree.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tunez.lifetree.data.api.ApiClient
import com.tunez.lifetree.data.reminders.TaskReminders
import com.tunez.lifetree.data.local.TokenStorage
import com.tunez.lifetree.data.local.SessionCredentials
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException

internal enum class SyncPhase { Idle, Syncing, Error, SignIn }

internal data class SyncStatus(
    val online: Boolean = false,
    val phase: SyncPhase = SyncPhase.Idle,
    val ready: Boolean = false,
    val pending: Int = 0,
    val problems: List<SyncProblem> = emptyList()
)

internal class OfflineRuntime private constructor(context: Context) {
    private val app = context.applicationContext
    val tokens = TokenStorage(app)
    val store = OfflineStore(app)
    private val engine = SyncEngine(store, ApiClient.createSyncApi(tokens), tokens)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val edits = Mutex()
    private val jobs get() = WorkManager.getInstance(app)
    private val connectivity = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
    private val _status = MutableStateFlow(SyncStatus(online = networkAvailable()))
    val status = _status.asStateFlow()
    private val requests = MutableStateFlow(0L)

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onNetworkChanged()
            override fun onLost(network: Network) = onNetworkChanged()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = onNetworkChanged()
        })
        scope.launch {
            tokens.sessions.distinctUntilChanged { a, b -> a?.matches(b) ?: (b == null) }.collectLatest { session ->
                _status.value = SyncStatus(online = networkAvailable())
                if (session == null) {
                    TaskReminders.configure(app, false)
                    return@collectLatest
                }
                TaskReminders.configure(app, tokens.remindersEnabled(session.accountId))
                schedulePeriodic(session.accountId)
                requestSync()
                store.changes.collect { refreshStatus(session.accountId) }
            }
        }
        scope.launch {
            requests.collectLatest { generation ->
                if (generation == 0L) return@collectLatest
                delay(400)
                val session = tokens.credentials() ?: return@collectLatest
                if (_status.value.phase == SyncPhase.SignIn) return@collectLatest
                try {
                    scheduleSoon(session.accountId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _status.update { it.copy(phase = SyncPhase.Error) }
                }
            }
        }
    }

    fun requestSync() { requests.update { it + 1 } }

    suspend fun refreshFromServer() {
        val session = tokens.credentials() ?: return
        if (!networkAvailable() || _status.value.phase == SyncPhase.SignIn) return
        try {
            if (synchronize(session.accountId)) requestSync()
        } finally {
            // The Outbox remains durable if the user leaves the screen mid-request.
            if (!currentCoroutineContext().isActive) requestSync()
        }
    }

    private fun scheduleSoon(account: Int) {
        val key = immediateKey(account)
        val queued = jobs.getWorkInfosForUniqueWork(key).get().any {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED
        }
        if (queued) return
        jobs.enqueueUniqueWork(
            key,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(networkConstraints)
                .setInputData(workDataOf(ACCOUNT to account))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
        ).result.get()
    }

    private fun schedulePeriodic(account: Int) {
        jobs.enqueueUniquePeriodicWork(
            periodicKey(account),
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(networkConstraints)
                .setInputData(workDataOf(ACCOUNT to account))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
        )
    }

    fun networkAvailable(): Boolean = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private fun onNetworkChanged() {
        val online = networkAvailable()
        val previous = _status.getAndUpdate { it.copy(online = online) }
        if (online && !previous.online) requestSync()
    }

    private suspend fun refreshStatus(account: Int) {
        val state = store.read(account) { Triple(cursor() != null, outbox().size, problems()) }
        if (tokens.credentials()?.accountId != account) return
        _status.update { it.copy(ready = state.first, pending = state.second, problems = state.third) }
    }

    suspend fun synchronize(account: Int): Boolean = lock.withLock {
        val session = tokens.credentials()?.takeIf { it.accountId == account } ?: return@withLock false
        if (_status.value.phase == SyncPhase.SignIn) return@withLock false
        _status.update { it.copy(phase = SyncPhase.Syncing, online = networkAvailable()) }
        var phase = SyncPhase.Idle
        try {
            engine.synchronize(session).also { retry -> if (retry) phase = SyncPhase.Error }
        } catch (_: SessionChanged) {
            false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: HttpException) {
            phase = if (error.code() == 401) SyncPhase.SignIn else SyncPhase.Error
            error.code() == 429 || error.code() in 500..599
        } catch (_: IOException) {
            phase = SyncPhase.Error
            true
        } catch (_: Exception) {
            phase = SyncPhase.Error
            false
        } finally {
            withContext(NonCancellable) {
                if (session.matches(tokens.credentials())) _status.update { it.copy(phase = phase) }
            }
        }
    }

    suspend fun <T> withActiveSession(session: SessionCredentials, block: suspend () -> T): T = edits.withLock {
        if (!session.matches(tokens.credentials())) throw SessionChanged()
        block()
    }

    suspend fun <T> edit(session: SessionCredentials, block: AccountTransaction.() -> T): T =
        withActiveSession(session) { store.write(session.accountId, block = block) }

    suspend fun setTaskReminders(enabled: Boolean) {
        val session = tokens.credentials() ?: return
        withActiveSession(session) {
            tokens.setReminders(session.accountId, enabled)
            TaskReminders.configure(app, enabled)
        }
    }

    suspend fun resolve(operationId: String, keepLocal: Boolean) {
        val session = checkNotNull(tokens.credentials())
        edit(session) { resolve(operationId, keepLocal) }
        requestSync()
    }

    suspend fun endSession(permanently: Boolean, clearToken: suspend () -> Unit) {
        val account = tokens.credentials()?.accountId
        if (account != null) {
            jobs.cancelUniqueWork(immediateKey(account))
            jobs.cancelUniqueWork(periodicKey(account))
        }
        lock.withLock {
            edits.withLock {
                if (account != null) {
                    store.write(account) { if (permanently) purge() else clearCacheIfClean() }
                }
                clearToken()
                TaskReminders.configure(app, false)
            }
        }
    }

    companion object {
        const val ACCOUNT = "account"
        private val networkConstraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        private fun immediateKey(account: Int) = "lifetree-sync-now-$account"
        private fun periodicKey(account: Int) = "lifetree-sync-periodic-$account"
        @Volatile private var instance: OfflineRuntime? = null

        fun get(context: Context): OfflineRuntime = instance ?: synchronized(this) {
            instance ?: OfflineRuntime(context).also { instance = it }
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val account = inputData.getInt(OfflineRuntime.ACCOUNT, -1)
        if (account <= 0) return Result.failure()
        return if (OfflineRuntime.get(applicationContext).synchronize(account)) Result.retry() else Result.success()
    }
}

