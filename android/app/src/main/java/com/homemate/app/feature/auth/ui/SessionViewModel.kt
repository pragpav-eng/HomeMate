package com.homemate.app.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.auth.SessionStore
import com.homemate.app.core.network.apiCall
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

    fun recoveryCodeSaved() {
        store.session.value?.let { store.save(it.copy(recoveryCode = null)) }
    }

    /** Signs out here at once; telling the server is best effort. */
    fun logOut() {
        val refreshToken = store.session.value?.refreshToken ?: return
        store.clear()
        viewModelScope.launch { apiCall { api.logOut(RefreshRequest(refreshToken)) } }
    }
}
