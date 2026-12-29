package com.homemate.app.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.auth.SessionStore
import com.homemate.app.core.network.apiCall
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.homemate.app.core.network.orThrow
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.auth.data.AuthApi
import com.homemate.app.feature.auth.data.RefreshRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Decides whether the app is signed in, and handles leaving. */
@HiltViewModel
class SessionViewModel @Inject constructor(
    private val store: SessionStore,
    private val api: AuthApi,
) : ViewModel() {

    val session = store.session
    val pending = store.pending

    private val _logOut = MutableStateFlow<LogOutProblem?>(null)
    val logOutProblem: StateFlow<LogOutProblem?> = _logOut.asStateFlow()

    fun recoveryCodeSaved() {
        store.session.value?.let { store.save(it.copy(recoveryCode = null)) }
    }

    /** The server must agree: it keeps a family from losing its only admin. */
    fun logOut() {
        val refreshToken = store.session.value?.refreshToken ?: return
        _logOut.value = null
        viewModelScope.launch {
            when (val result = apiCall { api.logOut(RefreshRequest(refreshToken)).orThrow() }) {
                is ApiResult.Success -> store.clear()
                is ApiResult.Rejected -> _logOut.value =
                    LogOutProblem(result.message, needsAdmin = result.code == "LAST_ADMIN")
                ApiResult.NoConnection -> _logOut.value = LogOutProblem(null)
            }
        }
    }

    fun logOutProblemShown() {
        _logOut.value = null
    }

    /** Stops waiting to join. */
    fun cancelJoin() = store.savePending(null)
}

/** A null [message] means there was no connection. */
data class LogOutProblem(val message: String?, val needsAdmin: Boolean = false)
