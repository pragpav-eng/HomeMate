package com.homemate.app.feature.bills.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.date.todayInIndia
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.feature.bills.data.Bill
import com.homemate.app.feature.bills.data.BillsRepository
import com.homemate.app.feature.bills.data.PayBody
import com.homemate.app.feature.family.data.FamilyRepository
import com.homemate.app.feature.family.data.Member
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class PayData(val bill: Bill, val members: List<Member>)

data class PayForm(
    val paidBy: String = "",
    val paidOn: String = todayInIndia(),
    val method: PaymentMethod = PaymentMethod.UPI,
    /** A receipt photo, base64. */
    val receipt: String? = null,
    val split: Boolean = false,
    val sharers: Set<String> = emptySet(),
    val submitting: Boolean = false,
    val paid: Boolean = false,
    /** Empty means there was no connection. */
    val error: String? = null,
)

@HiltViewModel
class PayBillViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val bills: BillsRepository,
    private val family: FamilyRepository,
) : ViewModel() {
    private val billId: String = checkNotNull(saved["id"])
    private val requestId = UUID.randomUUID().toString()

    private val _data = MutableStateFlow<LoadState<PayData>>(LoadState.Loading)
    val data: StateFlow<LoadState<PayData>> = _data.asStateFlow()

    private val _form = MutableStateFlow(PayForm())
    val form: StateFlow<PayForm> = _form.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _data.value = LoadState.Loading
            val people = family.family()
            val detail = bills.detail(billId)
            _data.value = when {
                people is ApiResult.Success && detail is ApiResult.Success -> {
                    val members = people.value.members
                    _form.update { form ->
                        form.copy(
                            paidBy = members.find { it.you }?.id.orEmpty(),
                            sharers = members.map { it.id }.toSet(),
                        )
                    }
                    LoadState.Ready(PayData(detail.value.bill, members))
                }
                people is ApiResult.Rejected -> LoadState.Failed(people.message)
                detail is ApiResult.Rejected -> LoadState.Failed(detail.message)
                else -> LoadState.NoConnection
            }
        }
    }

    fun edit(change: PayForm.() -> PayForm) = _form.update { it.change().copy(error = null) }

    fun toggleSharer(id: String) = edit {
        copy(sharers = if (id in sharers) sharers - id else sharers + id)
    }

    fun submit() {
        val current = _form.value
        if (current.submitting) return
        _form.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = bills.pay(
                billId,
                PayBody(
                    requestId = requestId,
                    paidBy = current.paidBy,
                    paidOn = current.paidOn,
                    splitBetween = if (current.split) current.sharers.toList() else emptyList(),
                    method = current.method.code,
                    receipt = current.receipt,
                ),
            )
            _form.update {
                it.copy(
                    submitting = false,
                    paid = result is ApiResult.Success,
                    error = when (result) {
                        is ApiResult.Success -> null
                        is ApiResult.Rejected -> result.message
                        ApiResult.NoConnection -> ""
                    },
                )
            }
        }
    }
}
