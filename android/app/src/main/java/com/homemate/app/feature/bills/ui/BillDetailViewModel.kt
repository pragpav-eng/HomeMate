package com.homemate.app.feature.bills.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.core.ui.toLoadState
import com.homemate.app.feature.bills.data.BillDetail
import com.homemate.app.feature.bills.data.BillsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailActions(
    val busy: Boolean = false,
    val deleted: Boolean = false,
    /** Money was already settled: ask again before undoing. */
    val settledWarning: String? = null,
    /** Empty means there was no connection. */
    val error: String? = null,
    /** A receipt photo (base64) being shown. */
    val receipt: String? = null,
)

@HiltViewModel
class BillDetailViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: BillsRepository,
) : ViewModel() {
    val billId: String = checkNotNull(saved["id"])

    private val _state = MutableStateFlow<LoadState<BillDetail>>(LoadState.Loading)
    val state: StateFlow<LoadState<BillDetail>> = _state.asStateFlow()

    private val _actions = MutableStateFlow(DetailActions())
    val actions: StateFlow<DetailActions> = _actions.asStateFlow()

    fun load() {
        viewModelScope.launch { refresh() }
    }

    fun delete() = act({ repository.delete(billId) }) {
        _actions.update { it.copy(deleted = true) }
    }

    fun undoPayment(confirm: Boolean = false) =
        act({ repository.undoPayment(billId, confirm) }) { refresh() }

    fun showReceipt(paymentId: String) {
        viewModelScope.launch {
            val result = repository.receipt(paymentId)
            _actions.update {
                when (result) {
                    is ApiResult.Success -> it.copy(receipt = result.value, error = null)
                    is ApiResult.Rejected -> it.copy(error = result.message)
                    ApiResult.NoConnection -> it.copy(error = "")
                }
            }
        }
    }

    fun closeReceipt() = _actions.update { it.copy(receipt = null) }

    fun dismissWarning() = _actions.update { it.copy(settledWarning = null) }

    private fun act(request: suspend () -> ApiResult<Unit>, onSuccess: suspend () -> Unit) {
        if (_actions.value.busy) return
        _actions.value = DetailActions(busy = true)
        viewModelScope.launch {
            val result = request()
            _actions.value = when (result) {
                is ApiResult.Success -> DetailActions()
                is ApiResult.Rejected -> if (result.code == "SETTLED_WARNING") {
                    DetailActions(settledWarning = result.message)
                } else {
                    DetailActions(error = result.message)
                }
                ApiResult.NoConnection -> DetailActions(error = "")
            }
            if (result is ApiResult.Success) onSuccess()
        }
    }

    private suspend fun refresh() {
        if (_state.value !is LoadState.Ready) _state.value = LoadState.Loading
        _state.value = repository.detail(billId).toLoadState()
    }
}
