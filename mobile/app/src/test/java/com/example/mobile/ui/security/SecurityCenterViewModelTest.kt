package com.example.mobile.ui.security

import com.example.mobile.model.FraudReportCategory
import com.example.mobile.model.FraudReportResponse
import com.example.mobile.network.ApiException
import com.example.mobile.repository.FraudReportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SecurityCenterViewModelTest {

    private class FakeFraudReportRepo(
        var initialReports: List<FraudReportResponse> = emptyList()
    ) : FraudReportRepository {
        var lastPixKeyCall: Triple<String, String, String>? = null
        var submitFailure: Throwable? = null

        override suspend fun listReports() = Result.success(initialReports)

        override suspend fun reportByPixKey(
            pixKey: String,
            category: String,
            description: String
        ): Result<FraudReportResponse> {
            submitFailure?.let { return Result.failure(it) }
            lastPixKeyCall = Triple(pixKey, category, description)
            return Result.success(
                FraudReportResponse(
                    id = 99L,
                    reportedAccountId = 42L,
                    reportedAccountNumber = "654321",
                    reportedOwnerName = "Golpista Teste",
                    category = category,
                    description = description,
                    status = "pending"
                )
            )
        }

        override suspend fun reportByTransaction(
            transactionId: Long,
            category: String,
            description: String
        ): Result<FraudReportResponse> = Result.failure(UnsupportedOperationException())
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsInitialReportsAndValidatesSubmission() {
        val existing = FraudReportResponse(id = 1L, reportedAccountId = 2L, description = "Antiga", status = "resolved")
        val repo = FakeFraudReportRepo(listOf(existing))
        val vm = SecurityCenterViewModel(repo)

        assertEquals(1, vm.uiState.value.reports.size)

        vm.submitReport()
        assertNotNull(vm.uiState.value.formError)
        assertNull(repo.lastPixKeyCall)

        vm.onPixKeyChange("golpe@example.com")
        vm.onCategoryChange(FraudReportCategory.PHISHING)
        vm.onDescriptionChange("Link falso de falso suporte")
        vm.submitReport()

        assertEquals(Triple("golpe@example.com", "phishing", "Link falso de falso suporte"), repo.lastPixKeyCall)
        assertEquals(2, vm.uiState.value.reports.size)
        assertEquals(99L, vm.uiState.value.reports.first().id)
        assertEquals("", vm.uiState.value.pixKey)
        assertNotNull(vm.uiState.value.message)
    }

    @Test
    fun surfacesBackendErrorOnFailure() {
        val repo = FakeFraudReportRepo().apply {
            submitFailure = ApiException("Conta não encontrada")
        }
        val vm = SecurityCenterViewModel(repo)

        vm.onPixKeyChange("naoexiste@example.com")
        vm.onDescriptionChange("Tentativa de golpe")
        vm.submitReport()

        assertEquals("Conta não encontrada", vm.uiState.value.formError)
    }
}
