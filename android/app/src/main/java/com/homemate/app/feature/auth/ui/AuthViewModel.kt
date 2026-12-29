package com.homemate.app.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.auth.data.AuthRepository
import com.homemate.app.feature.auth.data.CreateOrJoinRequest
import com.homemate.app.feature.auth.data.ResetPinRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: AuthRepository,
) : ViewModel() {

    private val _form = MutableStateFlow(AuthForm())
    val form: StateFlow<AuthForm> = _form.asStateFlow()

    fun onFamilyName(value: String) = edit { copy(familyName = value.take(40)) }
    fun onRelation(value: Relation) = edit { copy(relation = value) }
    fun onName(value: String) = edit { copy(name = value.take(30)) }
    fun onPin(value: String) = edit { copy(pin = value.filter(Char::isDigit).take(6)) }
    fun onRecoveryCode(value: String) = edit { copy(recoveryCode = value.take(20)) }

    fun submit(mode: AuthMode) {
        val current = _form.value
        if (current.submitting) return
        current.validate(mode)?.let { error ->
            _form.update { it.copy(error = error) }
            return
        }
        val relation = current.relation?.code ?: return
        _form.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val error = when (val result = send(mode, current, relation)) {
                is ApiResult.Success -> null // the saved session changes the screen
                is ApiResult.Rejected -> AuthError.FromServer(result.message)
                ApiResult.NoConnection -> AuthError.NoConnection
            }
            _form.update { it.copy(submitting = false, error = error) }
        }
    }

    private suspend fun send(mode: AuthMode, form: AuthForm, relation: String): ApiResult<Unit> {
        val family = form.familyName.trim()
        val name = form.name.trim()
        return when (mode) {
            AuthMode.CREATE ->
                repository.createFamily(CreateOrJoinRequest(family, relation, name, form.pin))
            AuthMode.JOIN ->
                repository.joinFamily(CreateOrJoinRequest(family, relation, name, form.pin))
            AuthMode.RESET_PIN -> repository.resetPin(
                ResetPinRequest(family, relation, name, form.recoveryCode, form.pin),
            )
        }
    }

    private fun edit(change: AuthForm.() -> AuthForm) =
        _form.update { it.change().copy(error = null) }
}
