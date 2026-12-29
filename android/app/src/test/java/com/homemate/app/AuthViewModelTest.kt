package com.homemate.app

import com.homemate.app.core.network.ApiResult
import com.homemate.app.core.network.errorMessage
import com.homemate.app.feature.auth.data.AuthRepository
import com.homemate.app.feature.auth.data.CreateOrJoinRequest
import com.homemate.app.feature.auth.data.ResetPinRequest
import com.homemate.app.feature.auth.ui.AuthError
import com.homemate.app.feature.auth.ui.AuthMode
import com.homemate.app.feature.auth.ui.AuthViewModel
import com.homemate.app.feature.auth.ui.Relation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private class FakeRepository : AuthRepository {
        var result: ApiResult<Unit> = ApiResult.Success(Unit)
        var calls = 0

        override suspend fun createFamily(request: CreateOrJoinRequest) = answer()
        override suspend fun joinFamily(request: CreateOrJoinRequest) = answer()
        override suspend fun resetPin(request: ResetPinRequest) = answer()
        override suspend fun checkJoin() = answer()

        private fun answer() = result.also { calls++ }
    }

    private val repository = FakeRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun filled() = AuthViewModel(repository).apply {
        onFamilyName("Sharma Family")
        onRelation(Relation.DAD)
        onPin("482915")
    }

    @Test
    fun badInputIsNotSent() {
        val viewModel = AuthViewModel(repository)
        viewModel.onFamilyName("Sharma Family")
        viewModel.submit(AuthMode.JOIN)
        assertEquals(AuthError.MissingRelation, viewModel.form.value.error)
        assertEquals(0, repository.calls)
    }

    @Test
    fun noConnectionCanBeRetried() {
        repository.result = ApiResult.NoConnection
        val viewModel = filled()
        viewModel.submit(AuthMode.JOIN)
        assertEquals(AuthError.NoConnection, viewModel.form.value.error)
        assertFalse(viewModel.form.value.submitting)

        repository.result = ApiResult.Success(Unit)
        viewModel.submit(AuthMode.JOIN)
        assertEquals(null, viewModel.form.value.error)
        assertEquals(2, repository.calls)
    }

    @Test
    fun serverMessageIsShown() {
        val body = """{"error":{"code":"WRONG_LOGIN","message":"Wrong family name or PIN"}}"""
        repository.result = ApiResult.Rejected(errorMessage(body))
        val viewModel = filled()
        viewModel.submit(AuthMode.JOIN)
        assertEquals(
            AuthError.FromServer("Wrong family name or PIN"),
            viewModel.form.value.error,
        )
    }
}
