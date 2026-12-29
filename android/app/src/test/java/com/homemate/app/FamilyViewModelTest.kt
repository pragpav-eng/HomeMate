package com.homemate.app

import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.family.data.Family
import com.homemate.app.feature.family.data.FamilyName
import com.homemate.app.feature.family.data.FamilyRepository
import com.homemate.app.feature.family.data.Member
import com.homemate.app.feature.family.ui.FamilyState
import com.homemate.app.feature.family.ui.FamilyViewModel
import com.homemate.app.feature.family.ui.MemberAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModelTest {

    private val son = Member("2", "son", "Arjun", admin = false, you = false)

    private class FakeRepository(var members: List<Member>) : FamilyRepository {
        var removeResult: ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun family() =
            ApiResult.Success(Family(FamilyName("Sharma"), members))

        override suspend fun setAdmin(memberId: String, admin: Boolean) =
            ApiResult.Success(Unit)

        override suspend fun answer(requestId: String, accept: Boolean) =
            ApiResult.Success(Unit)

        override suspend fun remove(memberId: String) = removeResult.also {
            if (it is ApiResult.Success) members = members.filterNot { m -> m.id == memberId }
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun removingRefreshesTheList() {
        val viewModel = FamilyViewModel(FakeRepository(listOf(son)))
        viewModel.perform(son, MemberAction.REMOVE)
        assertEquals(FamilyState.Loaded(emptyList()), viewModel.state.value)
        assertNull(viewModel.failure.value)
    }

    @Test
    fun aFailedActionKeepsTheListAndCanBeRetried() {
        val repository = FakeRepository(listOf(son))
        repository.removeResult = ApiResult.NoConnection
        val viewModel = FamilyViewModel(repository)

        viewModel.perform(son, MemberAction.REMOVE)
        assertEquals(FamilyState.Loaded(listOf(son)), viewModel.state.value)
        assertNull(viewModel.failure.value?.message)
        assertEquals(MemberAction.REMOVE, viewModel.failure.value?.action)
    }
}
