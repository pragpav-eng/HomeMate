package com.homemate.app.feature.family.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.family.data.FamilyRepository
import com.homemate.app.feature.family.data.JoinRequest
import com.homemate.app.feature.family.data.Member
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface FamilyState {
    data object Loading : FamilyState
    data class Loaded(
        val members: List<Member>,
        val requests: List<JoinRequest> = emptyList(),
    ) : FamilyState
    data object NoConnection : FamilyState
    data class Failed(val message: String) : FamilyState
}

/** Something an admin can do to another member, after confirming. */
enum class MemberAction { MAKE_ADMIN, MAKE_MEMBER, REMOVE }

data class ActionFailure(
    val member: Member,
    val action: MemberAction,
    /** Null when there is no connection. */
    val message: String?,
)

@HiltViewModel
class FamilyViewModel @Inject constructor(
    private val repository: FamilyRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<FamilyState>(FamilyState.Loading)
    val state: StateFlow<FamilyState> = _state.asStateFlow()

    private val _failure = MutableStateFlow<ActionFailure?>(null)
    val failure: StateFlow<ActionFailure?> = _failure.asStateFlow()

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun perform(member: Member, action: MemberAction) {
        _failure.value = null
        viewModelScope.launch {
            val result = when (action) {
                MemberAction.MAKE_ADMIN -> repository.setAdmin(member.id, true)
                MemberAction.MAKE_MEMBER -> repository.setAdmin(member.id, false)
                MemberAction.REMOVE -> repository.remove(member.id)
            }
            _failure.value = when (result) {
                is ApiResult.Success -> null
                is ApiResult.Rejected -> ActionFailure(member, action, result.message)
                ApiResult.NoConnection -> ActionFailure(member, action, null)
            }
            refresh()
        }
    }

    private val _requestError = MutableStateFlow<String?>(null)

    /** Empty means there was no connection. */
    val requestError: StateFlow<String?> = _requestError.asStateFlow()

    fun answer(request: JoinRequest, accept: Boolean) {
        _requestError.value = null
        viewModelScope.launch {
            _requestError.value = when (val result = repository.answer(request.id, accept)) {
                is ApiResult.Success -> null
                is ApiResult.Rejected -> result.message
                ApiResult.NoConnection -> ""
            }
            refresh()
        }
    }

    fun failureShown() {
        _failure.value = null
    }

    private suspend fun refresh() {
        // Keep showing the old list while refreshing it.
        if (_state.value !is FamilyState.Loaded) _state.value = FamilyState.Loading
        _state.value = when (val result = repository.family()) {
            is ApiResult.Success ->
                FamilyState.Loaded(result.value.members, result.value.requests)
            is ApiResult.Rejected -> FamilyState.Failed(result.message)
            ApiResult.NoConnection -> FamilyState.NoConnection
        }
    }
}
