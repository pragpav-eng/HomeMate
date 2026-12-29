package com.homemate.app.feature.bills.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.date.todayInIndia
import com.homemate.app.core.money.paiseToInput
import com.homemate.app.core.money.parseRupees
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.feature.bills.data.BillBody
import com.homemate.app.feature.bills.data.BillsRepository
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

data class BillForm(
    val type: BillType = BillType.RENT,
    val name: String = "",
    val amount: String = "",
    val dueDate: String = todayInIndia(),
    val assignedTo: String? = null,
    val recurring: Boolean = false,
    val frequency: Frequency = Frequency.MONTHLY,
    val everyDays: String = "",
    val notes: String = "",
    val payTo: String = "",
    val submitting: Boolean = false,
    val saved: Boolean = false,
    val error: FormError? = null,
)

sealed interface FormError {
    data object MissingName : FormError
    data object BadAmount : FormError
    data object BadDays : FormError
    data object NoConnection : FormError
    data class FromServer(val message: String) : FormError
}

@HiltViewModel
class BillFormViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val bills: BillsRepository,
    private val family: FamilyRepository,
) : ViewModel() {
    /** Null when adding a new bill. */
    val billId: String? = saved["id"]

    /** Kept for every retry, so a weak network cannot add the bill twice. */
    private val requestId = UUID.randomUUID().toString()

    private val _members = MutableStateFlow<LoadState<List<Member>>>(LoadState.Loading)
    val members: StateFlow<LoadState<List<Member>>> = _members.asStateFlow()

    private val _form = MutableStateFlow(BillForm())
    val form: StateFlow<BillForm> = _form.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _members.value = LoadState.Loading
            val people = family.family()
            val existing = billId?.let { bills.detail(it) }
            _members.value = when {
                people is ApiResult.NoConnection || existing is ApiResult.NoConnection ->
                    LoadState.NoConnection
                people is ApiResult.Rejected -> LoadState.Failed(people.message)
                existing is ApiResult.Rejected -> LoadState.Failed(existing.message)
                else -> {
                    (existing as? ApiResult.Success)?.value?.bill?.let { bill ->
                        _form.value = BillForm(
                            type = BillType.of(bill.type),
                            name = bill.name,
                            amount = paiseToInput(bill.amountPaise),
                            dueDate = bill.dueDate,
                            assignedTo = bill.assignedTo?.id,
                            recurring = Frequency.of(bill.frequency) != null,
                            frequency = Frequency.of(bill.frequency) ?: Frequency.MONTHLY,
                            everyDays = bill.everyDays.takeIf { it > 0 }?.toString().orEmpty(),
                            notes = bill.notes,
                            payTo = bill.payTo,
                        )
                    }
                    LoadState.Ready((people as ApiResult.Success).value.members)
                }
            }
        }
    }

    fun edit(change: BillForm.() -> BillForm) = _form.update { it.change().copy(error = null) }

    fun submit() {
        val current = _form.value
        if (current.submitting) return
        val amount = parseRupees(current.amount)
        val custom = current.recurring && current.frequency == Frequency.CUSTOM
        val days = if (custom) current.everyDays.toIntOrNull() ?: 0 else 0
        val problem = when {
            current.name.isBlank() -> FormError.MissingName
            amount == null -> FormError.BadAmount
            custom && days !in 1..365 -> FormError.BadDays
            else -> null
        }
        if (problem != null || amount == null) {
            _form.update { it.copy(error = problem) }
            return
        }
        val body = BillBody(
            type = current.type.code,
            name = current.name.trim(),
            amountPaise = amount,
            dueDate = current.dueDate,
            assignedTo = current.assignedTo,
            frequency = if (current.recurring) current.frequency.code else "once",
            everyDays = days,
            notes = current.notes.trim(),
            payTo = current.payTo.trim(),
            requestId = requestId.takeIf { billId == null },
        )
        _form.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = bills.save(billId, body)
            _form.update {
                it.copy(
                    submitting = false,
                    saved = result is ApiResult.Success,
                    error = when (result) {
                        is ApiResult.Success -> null
                        is ApiResult.Rejected -> FormError.FromServer(result.message)
                        ApiResult.NoConnection -> FormError.NoConnection
                    },
                )
            }
        }
    }
}
