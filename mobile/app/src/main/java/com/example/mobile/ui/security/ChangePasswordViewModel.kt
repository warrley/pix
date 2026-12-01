package com.example.mobile.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobile.container
import com.example.mobile.network.BiometricCredentialStore
import com.example.mobile.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isSaving: Boolean = false,
    val error: String? = null,
    val message: String? = null
) {
    val meetsMinLength: Boolean get() = newPassword.length >= 12
    val hasNonWhitespace: Boolean get() = newPassword.any { !it.isWhitespace() }
    val confirmationMatches: Boolean get() = confirmPassword.isNotEmpty() && newPassword == confirmPassword
}

class ChangePasswordViewModel(
    private val authRepository: AuthRepository,
    private val biometricCredentialStore: BiometricCredentialStore? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChangePasswordUiState())
    val uiState: StateFlow<ChangePasswordUiState> = _uiState.asStateFlow()

    fun onCurrentPasswordChange(value: String) =
        _uiState.update { it.copy(currentPassword = value, error = null, message = null) }

    fun onNewPasswordChange(value: String) =
        _uiState.update { it.copy(newPassword = value, error = null, message = null) }

    fun onConfirmPasswordChange(value: String) =
        _uiState.update { it.copy(confirmPassword = value, error = null, message = null) }

    fun submit() {
        val state = _uiState.value
        if (state.isSaving) return

        val validationError = when {
            state.currentPassword.isEmpty() -> "Informe sua senha atual."
            state.newPassword.length < 12 -> "A nova senha deve ter pelo menos 12 caracteres."
            state.newPassword.length > 128 -> "A nova senha deve ter no máximo 128 caracteres."
            !state.newPassword.any { !it.isWhitespace() } -> "A nova senha não pode conter apenas espaços."
            state.newPassword != state.confirmPassword -> "A confirmação da nova senha não confere."
            state.newPassword == state.currentPassword -> "A nova senha deve ser diferente da senha atual."
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(error = validationError) }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            authRepository.changePassword(
                currentPassword = state.currentPassword,
                newPassword = state.newPassword,
                newPasswordConfirmation = state.confirmPassword
            )
                .onSuccess { updatedUser ->
                    if (biometricCredentialStore?.isEnabled() == true &&
                        biometricCredentialStore.savedEmail()?.equals(updatedUser.email, ignoreCase = true) == true
                    ) {
                        biometricCredentialStore.save(updatedUser.email, state.newPassword, updatedUser.name)
                    }
                    _uiState.value = ChangePasswordUiState(
                        message = "Senha atualizada com sucesso! Sessões em outros dispositivos foram encerradas."
                    )
                }
                .onFailure { e ->
                    val friendly = when {
                        e.message?.contains("Current password is incorrect", ignoreCase = true) == true ->
                            "A senha atual informada está incorreta."
                        e.message?.contains("different from current password", ignoreCase = true) == true ->
                            "A nova senha deve ser diferente da senha atual."
                        else -> e.message ?: "Não foi possível alterar a senha."
                    }
                    _uiState.update { it.copy(isSaving = false, error = friendly) }
                }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = container()
                ChangePasswordViewModel(c.authRepository, c.biometricCredentialStore)
            }
        }
    }
}
