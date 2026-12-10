package com.example.cineone.ui.food

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Fnb
import com.example.cineone.domain.repository.CinemaRepository
import com.example.cineone.domain.usecase.GetCinemaFnbsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeFoodCinemaRepository(
    private val result: Resource<List<Fnb>>
) : CinemaRepository {
    override fun getCinemas(q: String?, city: String?, status: String?, page: Int): Flow<Resource<List<Cinema>>> =
        flowOf(Resource.Success(emptyList()))

    override fun getCinemaDetail(cinemaId: Long): Flow<Resource<Cinema>> =
        flowOf(Resource.Error("Unused"))

    override fun getCinemaFnbs(cinemaId: Long): Flow<Resource<List<Fnb>>> = flowOf(result)
}

@OptIn(ExperimentalCoroutinesApi::class)
class FoodViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadCinemaFnbs_andCartQuantityChanges_updateTotalsAccurately() = runTest(testDispatcher) {
        val fnbs = listOf(
            Fnb(fnbId = 1L, name = "Combo Solo", description = "1 Bắp + 1 Nước", price = 79000.0, imageUrl = "", cinemaId = 1L),
            Fnb(fnbId = 2L, name = "Combo Đôi", description = "1 Bắp + 2 Nước", price = 109000.0, imageUrl = "", cinemaId = 1L)
        )
        val vm = FoodViewModel(GetCinemaFnbsUseCase(FakeFoodCinemaRepository(Resource.Success(fnbs))))

        vm.loadCinemaFnbs(cinemaId = 1L, seatPrice = 170000.0)
        runCurrent()

        assertEquals(2, vm.uiState.value.fnbs.size)
        assertEquals(170000.0, vm.uiState.value.grandTotalPrice, 0.01)

        vm.increaseQuantity(1L)
        vm.increaseQuantity(1L)
        vm.increaseQuantity(2L)

        assertEquals(mapOf(1L to 2, 2L to 1), vm.uiState.value.cartItems)
        assertEquals(267000.0, vm.uiState.value.foodTotalPrice, 0.01)
        assertEquals(437000.0, vm.uiState.value.grandTotalPrice, 0.01)

        vm.decreaseQuantity(2L)
        assertFalse(vm.uiState.value.cartItems.containsKey(2L))
        assertEquals(158000.0, vm.uiState.value.foodTotalPrice, 0.01)
        assertEquals(328000.0, vm.uiState.value.grandTotalPrice, 0.01)
    }

    @Test
    fun loadCinemaFnbs_setsErrorMessageOnFailure() = runTest(testDispatcher) {
        val vm = FoodViewModel(GetCinemaFnbsUseCase(FakeFoodCinemaRepository(Resource.Error("Không thể tải combo"))))

        vm.loadCinemaFnbs(cinemaId = 1L, seatPrice = 85000.0)
        runCurrent()

        assertEquals("Không thể tải combo", vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.fnbs.isEmpty())
    }
}
