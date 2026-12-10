package com.example.cineone.ui.voucher

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Voucher
import com.example.cineone.domain.repository.VoucherRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeVoucherRepository : VoucherRepository {
    val requestedTabs = mutableListOf<String>()
    var tabResponses: Map<String, Resource<List<Voucher>>> = emptyMap()

    override fun getMyVouchers(tab: String): Flow<Resource<List<Voucher>>> {
        requestedTabs.add(tab)
        return flowOf(tabResponses[tab] ?: Resource.Success(emptyList()))
    }

    override fun applyVoucher(code: String, subtotal: Long): Flow<Resource<Long>> =
        flowOf(Resource.Success(0L))
}

@OptIn(ExperimentalCoroutinesApi::class)
class VoucherViewModelTest {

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
    fun initAndSwitchTab_loadsVouchersAndSkipsDuplicateActiveTab() = runTest(testDispatcher) {
        val available = listOf(Voucher(1L, "V1", "Giảm 20k", tab = "AVAILABLE"))
        val used = listOf(Voucher(2L, "V2", "Đã dùng", tab = "USED"))
        val repo = FakeVoucherRepository().apply {
            tabResponses = mapOf(
                "AVAILABLE" to Resource.Success(available),
                "USED" to Resource.Success(used),
                "EXPIRED" to Resource.Error("Không thể tải voucher hết hạn")
            )
        }

        val vm = VoucherViewModel(repo)
        runCurrent()

        assertEquals("AVAILABLE", vm.uiState.value.currentTab)
        assertEquals(listOf("V1"), vm.uiState.value.vouchers.map { it.code })

        // Same tab should be a no-op
        vm.switchTab("AVAILABLE")
        runCurrent()
        assertEquals(listOf("AVAILABLE"), repo.requestedTabs)

        // Switch to USED
        vm.switchTab("USED")
        runCurrent()
        assertEquals("USED", vm.uiState.value.currentTab)
        assertEquals(listOf("V2"), vm.uiState.value.vouchers.map { it.code })
        assertNull(vm.uiState.value.errorMessage)

        // Switch to EXPIRED (error)
        vm.switchTab("EXPIRED")
        runCurrent()
        assertEquals("Không thể tải voucher hết hạn", vm.uiState.value.errorMessage)
    }

    @Test
    fun selectVoucherForDetail_togglesBottomSheetVisibility() = runTest(testDispatcher) {
        val voucher = Voucher(1L, "V1", "Giảm 20k")
        val vm = VoucherViewModel(FakeVoucherRepository())
        runCurrent()

        vm.selectVoucherForDetail(voucher)
        assertTrue(vm.uiState.value.showDetailBottomSheet)
        assertEquals("V1", vm.uiState.value.selectedVoucher?.code)

        vm.selectVoucherForDetail(null)
        assertFalse(vm.uiState.value.showDetailBottomSheet)
        assertNull(vm.uiState.value.selectedVoucher)
    }
}
