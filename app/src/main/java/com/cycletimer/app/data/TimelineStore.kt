package com.cycletimer.app.data

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object TimelineStore {
    private const val PREFS_NAME = "cycle_timer_prefs"
    private const val KEY_APP_STATE = "app_state_json"

    private val gson = Gson()
    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    private val _stateFlow = MutableStateFlow(AppState())
    val stateFlow: StateFlow<AppState> = _stateFlow.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (appContext == null) {
                appContext = context.applicationContext
                _stateFlow.value = readFromPrefsLocked()
            }
        }
    }

    fun getState(context: Context? = null): AppState {
        if (context != null) init(context)
        synchronized(lock) {
            val state = readFromPrefsLocked()
            _stateFlow.value = state
            return state
        }
    }

    fun <T> update(context: Context, transform: (AppState) -> Pair<AppState, T>): T {
        init(context)
        synchronized(lock) {
            val current = readFromPrefsLocked()
            val (next, result) = transform(current)
            writeToPrefsLocked(next)
            _stateFlow.value = next
            return result
        }
    }

    fun mutate(context: Context, transform: (AppState) -> AppState): AppState {
        return update(context) { current ->
            val next = transform(current)
            next to next
        }
    }

    private fun readFromPrefsLocked(): AppState {
        val ctx = appContext ?: return AppState()
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_APP_STATE, null) ?: return AppState()
        return try {
            gson.fromJson(json, AppState::class.java) ?: AppState()
        } catch (_: Exception) {
            AppState()
        }
    }

    private fun writeToPrefsLocked(state: AppState) {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_APP_STATE, gson.toJson(state)).commit()
    }
}
