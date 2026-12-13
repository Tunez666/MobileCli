package com.tunez.lifetree.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(
    name = "lifetree_preferences"
)

class TokenStorage(
    private val context: Context
) {

    private val accessTokenKey =
        stringPreferencesKey("access_token")

    private val accountIdKey = intPreferencesKey("authenticated_account_id")

    val accessToken: Flow<String?> =
        context.dataStore.data.map { preferences ->
            preferences[accessTokenKey]
        }

    suspend fun getToken(): String? {
        return context.dataStore.data
            .map { preferences ->
                preferences[accessTokenKey]
            }
            .first()
    }

    internal val sessions: Flow<SessionCredentials?> = context.dataStore.data.map { preferences ->
        val token = preferences[accessTokenKey] ?: return@map null
        val id = preferences[accountIdKey] ?: return@map null
        SessionCredentials(id, token)
    }

    internal suspend fun credentials(): SessionCredentials? = sessions.first()

    suspend fun saveToken(token: String, accountId: Int) {
        context.dataStore.edit { preferences ->
            preferences[accessTokenKey] = token
            preferences[accountIdKey] = accountId
        }
    }

    internal suspend fun selectedWorkspace(accountId: Int): String? =
        context.dataStore.data.first()[workspaceKey(accountId)]

    internal suspend fun selectWorkspace(accountId: Int, uuid: String) {
        context.dataStore.edit { preferences ->
            if (preferences[accountIdKey] == accountId) preferences[workspaceKey(accountId)] = uuid
        }
    }

    private fun workspaceKey(accountId: Int) = stringPreferencesKey("selected_workspace_$accountId")

    internal val taskRemindersEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        val account = preferences[accountIdKey]
        account != null && preferences[remindersKey(account)] == 1
    }

    internal suspend fun remindersEnabled(account: Int): Boolean =
        context.dataStore.data.first()[remindersKey(account)] == 1

    internal suspend fun setReminders(account: Int, enabled: Boolean) {
        context.dataStore.edit { preferences ->
            if (preferences[accountIdKey] == account) preferences[remindersKey(account)] = if (enabled) 1 else 0
        }
    }

    internal suspend fun claimReminder(account: Int, day: String, slot: String): Boolean {
        var claimed = false
        context.dataStore.edit { preferences ->
            val key = stringPreferencesKey("task_reminder_last_${account}_$slot")
            val previous = preferences[key]
            if (preferences[accountIdKey] == account && preferences[remindersKey(account)] == 1 &&
                (previous == null || day > previous)
            ) {
                preferences[key] = day
                claimed = true
            }
        }
        return claimed
    }

    private fun remindersKey(account: Int) = intPreferencesKey("task_reminders_$account")

    suspend fun clearToken() {
        context.dataStore.edit { preferences ->
            preferences.remove(accessTokenKey)
            preferences.remove(accountIdKey)
        }
    }
}
internal class SessionCredentials(val accountId: Int, val token: String) {
    val authorization: String get() = "Bearer $token"

    fun matches(other: SessionCredentials?): Boolean =
        other != null && accountId == other.accountId && token == other.token
}
