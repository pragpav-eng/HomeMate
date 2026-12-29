package com.homemate.app.feature.groceries.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homemate.app.core.money.paiseToInput
import com.homemate.app.core.money.parseRupees
import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.ui.LoadState
import com.homemate.app.feature.groceries.data.GroceryRepository
import com.homemate.app.feature.groceries.data.ItemBody
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ItemForm(
    val name: String = "",
    val category: Category = Category.GRAINS,
    val quantity: String = "",
    val unit: MeasureUnit = MeasureUnit.KG,
    val minimum: String = "",
    val price: String = "",
    val brand: String = "",
    val notes: String = "",
    val toList: Boolean = false,
    val submitting: Boolean = false,
    val saved: Boolean = false,
    val error: ItemError? = null,
)

sealed interface ItemError {
    data object MissingName : ItemError
    data object BadQuantity : ItemError
    data object BadPrice : ItemError
    data object NoConnection : ItemError
    data class FromServer(val message: String) : ItemError
}

@HiltViewModel
class GroceryFormViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: GroceryRepository,
) : ViewModel() {
    val itemId: String? = saved["id"]
    private val requestId = UUID.randomUUID().toString()

    private val _form = MutableStateFlow(ItemForm(toList = saved["toList"] ?: false))
    val form: StateFlow<ItemForm> = _form.asStateFlow()

    /** Ready once the item being edited has been read. */
    private val _ready = MutableStateFlow<LoadState<Unit>>(LoadState.Loading)
    val ready: StateFlow<LoadState<Unit>> = _ready.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (itemId == null) {
            _ready.value = LoadState.Ready(Unit)
            return
        }
        viewModelScope.launch {
            _ready.value = LoadState.Loading
            _ready.value = when (val result = repository.list()) {
                is ApiResult.Success -> {
                    val item = result.value.items.find { it.id == itemId }
                    if (item == null) {
                        LoadState.Failed("This item was deleted")
                    } else {
                        _form.value = ItemForm(
                            name = item.name,
                            category = Category.of(item.category),
                            quantity = quantityText(item.quantity),
                            unit = MeasureUnit.of(item.unit),
                            minimum = item.minimum.takeIf { it > 0 }?.let(::quantityText).orEmpty(),
                            price = item.pricePaise.takeIf { it > 0 }?.let(::paiseToInput).orEmpty(),
                            brand = item.brand,
                            notes = item.notes,
                        )
                        LoadState.Ready(Unit)
                    }
                }
                is ApiResult.Rejected -> LoadState.Failed(result.message)
                ApiResult.NoConnection -> LoadState.NoConnection
            }
        }
    }

    fun edit(change: ItemForm.() -> ItemForm) = _form.update { it.change().copy(error = null) }

    fun submit() {
        val current = _form.value
        if (current.submitting) return
        // An empty box means none.
        val quantity = if (current.quantity.isBlank()) 0L else parseQuantity(current.quantity)
        val minimum = if (current.minimum.isBlank()) 0L else parseQuantity(current.minimum)
        val price = if (current.price.isBlank()) 0L else parseRupees(current.price)
        val problem = when {
            current.name.isBlank() -> ItemError.MissingName
            quantity == null || minimum == null -> ItemError.BadQuantity
            price == null -> ItemError.BadPrice
            else -> null
        }
        if (problem != null || quantity == null || minimum == null || price == null) {
            _form.update { it.copy(error = problem) }
            return
        }

        _form.update { it.copy(submitting = true, error = null) }
        val body = ItemBody(
            name = current.name.trim(),
            category = current.category.code,
            quantity = quantity,
            unit = current.unit.code,
            minimum = minimum,
            pricePaise = price,
            brand = current.brand.trim(),
            notes = current.notes.trim(),
            requestId = requestId.takeIf { itemId == null },
            listQuantity = if (itemId == null && current.toList) current.unit.usual else 0,
        )
        viewModelScope.launch {
            val result = repository.save(itemId, body)
            _form.update {
                it.copy(
                    submitting = false,
                    saved = result is ApiResult.Success,
                    error = when (result) {
                        is ApiResult.Success -> null
                        is ApiResult.Rejected -> ItemError.FromServer(result.message)
                        ApiResult.NoConnection -> ItemError.NoConnection
                    },
                )
            }
        }
    }
}
