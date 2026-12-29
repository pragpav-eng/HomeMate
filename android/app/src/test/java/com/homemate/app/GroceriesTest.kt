package com.homemate.app

import androidx.lifecycle.SavedStateHandle
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.groceries.data.GroceryItem
import com.homemate.app.feature.groceries.data.GroceryList
import com.homemate.app.feature.groceries.data.GroceryRepository
import com.homemate.app.feature.groceries.data.ItemBody
import com.homemate.app.feature.groceries.data.Purchase
import com.homemate.app.feature.groceries.data.PurchaseBody
import com.homemate.app.feature.groceries.ui.Category
import com.homemate.app.feature.groceries.ui.GroceryFilter
import com.homemate.app.feature.groceries.ui.GroceryFormViewModel
import com.homemate.app.feature.groceries.ui.ItemError
import com.homemate.app.feature.groceries.ui.SortBy
import com.homemate.app.feature.groceries.ui.Stock
import com.homemate.app.feature.groceries.ui.matching
import com.homemate.app.feature.groceries.ui.parseQuantity
import com.homemate.app.feature.groceries.ui.quantityText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroceriesTest {

    private class FakeGroceries : GroceryRepository {
        val saved = mutableListOf<ItemBody>()
        var saveResult: ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun list(): ApiResult<GroceryList> = ApiResult.NoConnection
        override suspend fun save(id: String?, body: ItemBody) = saveResult.also { saved += body }
        override suspend fun delete(id: String): ApiResult<Unit> = ApiResult.Success(Unit)
        override suspend fun adjust(id: String, change: Long): ApiResult<Unit> =
            ApiResult.Success(Unit)

        override suspend fun addToList(id: String, quantity: Long): ApiResult<Unit> =
            ApiResult.Success(Unit)

        override suspend fun removeFromList(id: String): ApiResult<Unit> = ApiResult.Success(Unit)
        override suspend fun addLow(): ApiResult<Int> = ApiResult.Success(0)
        override suspend fun purchase(id: String, body: PurchaseBody): ApiResult<Unit> =
            ApiResult.Success(Unit)

        override suspend fun history(itemId: String?): ApiResult<List<Purchase>> =
            ApiResult.Success(emptyList())
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun quantitiesAreWholeThousandths() {
        assertEquals("1.5", quantityText(1_500))
        assertEquals("10", quantityText(10_000))
        assertEquals("0", quantityText(0))
        assertEquals(250L, parseQuantity("0.25"))
        assertNull(parseQuantity("1.2345"))
        assertNull(parseQuantity("-1"))
    }

    @Test
    fun searchFilterAndSortWorkTogether() {
        fun item(name: String, category: String, status: String) = GroceryItem(
            id = name, name = name, category = category, quantity = 0, unit = "kg", minimum = 0,
            pricePaise = 0, brand = "", notes = "", status = status, listId = null,
            listQuantity = 0, addedBy = null, addedOn = "2026-01-01", canEdit = true,
        )
        val items = listOf(
            item("Apple", "fruits", "in"),
            item("Basmati rice", "grains", "low"),
            item("Brown rice", "grains", "out"),
        )
        fun names(filter: GroceryFilter) = items.matching(filter).map { it.name }

        assertEquals(listOf("Basmati rice", "Brown rice"), names(GroceryFilter(query = "RICE")))
        assertEquals(listOf("Apple"), names(GroceryFilter(category = Category.FRUITS)))
        assertEquals(listOf("Basmati rice"), names(GroceryFilter(stock = Stock.LOW)))
        assertEquals(
            listOf("Brown rice", "Basmati rice", "Apple"),
            names(GroceryFilter(sort = SortBy.NEEDED)),
        )
    }

    @Test
    fun retryingANewItemSendsTheSameRequestId() {
        val groceries = FakeGroceries()
        val viewModel = GroceryFormViewModel(SavedStateHandle(), groceries)
        viewModel.submit()
        assertEquals(ItemError.MissingName, viewModel.form.value.error)

        viewModel.edit { copy(name = "Rice", quantity = "2.5", toList = true) }
        groceries.saveResult = ApiResult.NoConnection
        viewModel.submit()
        groceries.saveResult = ApiResult.Success(Unit)
        viewModel.submit()

        assertEquals(groceries.saved[0].requestId, groceries.saved[1].requestId)
        assertEquals(2_500L, groceries.saved[1].quantity)
        assertEquals(1_000L, groceries.saved[1].listQuantity)
        assertTrue(viewModel.form.value.saved)
    }
}
