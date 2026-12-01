package com.example.mobile.ui.security

import com.example.mobile.model.SignUpRequest
import com.example.mobile.model.UserResponse
import com.example.mobile.network.ApiException
import com.example.mobile.network.InMemoryBiometricCredentialStore
import com.example.mobile.network.Session
import com.example.mobile.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
class ChangePasswordViewModelTest {

    private class FakeAuthRepo : AuthRepository {
        val user = UserResponse(id = 10L, name = "Ana Lima", email = "ana@rubank.com")
        override val session: StateFlow<Session?> = MutableStateFlow(Session("old-token", user))
        override val sessionExpired: StateFlow<Boolean> = MutableStateFlow(false)

        var lastCall: Triple<String, String, String>? = null
        var failure: Throwable? = null

        override suspend fun signUp(request: SignUpRequest) = Result.success(user)
        override suspend fun login(email: String, password: String) = Result.success(user)
        override suspend fun updateProfile(name: String, email: String, phone: String?) = Result.success(user)
        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
            newPasswordConfirmation: String
        ): Result<UserResponse> {
            failure?.let { return Result.failure(it) }
            lastCall = Triple(currentPassword, newPassword, newPasswordConfirmation)
            return Result.success(user)
        }
        override suspend fun logout() {}
        override fun acknowledgeExpiration() {}
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun validatesLengthConfirmationAndDistinctPassword() {
        val repo = FakeAuthRepo()
        val vm = ChangePasswordViewModel(repo)

        vm.onCurrentPasswordChange("old-password-123")
        vm.onNewPasswordChange("short")
        vm.onConfirmPasswordChange("short")
        vm.submit()
        assertNotNull(vm.uiState.value.error)
        assertNull(repo.lastCall)

        vm.onNewPasswordChange("new-valid-password-123")
        vm.onConfirmPasswordChange("different-password-123")
        vm.submit()
        assertNotNull(vm.uiState.value.error)
        assertNull(repo.lastCall)

        vm.onNewPasswordChange("old-password-123")
        vm.onConfirmPasswordChange("old-password-123")
        vm.submit()
        assertNotNull(vm.uiState.value.error)
        assertNull(repo.lastCall)
    }

    @Test
    fun submit_rotatesPasswordUpdatesBiometricsAndClearsFields() {
        val repo = FakeAuthRepo()
        val bio = InMemoryBiometricCredentialStore().apply {
            save("ana@rubank.com", "old-password-123", "Ana Lima")
        }
        val vm = ChangePasswordViewModel(repo, bio)

        vm.onCurrentPasswordChange("old-password-123")
        vm.onNewPasswordChange("brand-new-secret-pass")
        vm.onConfirmPasswordChange("brand-new-secret-pass")
        vm.submit()

        assertEquals(Triple("old-password-123", "brand-new-secret-pass", "brand-new-secret-pass"), repo.lastCall)
        assertEquals("brand-new-secret-pass", bio.read()?.password)
        assertEquals("", vm.uiState.value.currentPassword)
        assertEquals("", vm.uiState.value.newPassword)
        assertNotNull(vm.uiState.value.message)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun submit_mapsIncorrectCurrentPasswordError() {
        val repo = FakeAuthRepo().apply {
            failure = ApiException("Current password is incorrect")
        }
        val vm = ChangePasswordViewModel(repo)

        vm.onCurrentPasswordChange("wrong-password-123")
        vm.onNewPasswordChange("brand-new-secret-pass")
        vm.onConfirmPasswordChange("brand-new-secret-pass")
        vm.submit()

        assertEquals("A senha atual informada está incorreta.", vm.uiState.value.error)
    }
}
