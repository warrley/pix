package com.example.mobile.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobile.container
import com.example.mobile.model.FraudReportCategory
import com.example.mobile.model.FraudReportResponse
import com.example.mobile.repository.FraudReportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityCenterUiState(
    val reports: List<FraudReportResponse> = emptyList(),
    val pixKey: String = "",
    val selectedCategory: FraudReportCategory = FraudReportCategory.SCAM,
    val description: String = "",
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val formError: String? = null,
    val message: String? = null
)

class SecurityCenterViewModel(
    private val repository: FraudReportRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecurityCenterUiState())
    val uiState: StateFlow<SecurityCenterUiState> = _uiState.asStateFlow()

    init {
        loadReports()
    }

    fun loadReports() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.listReports()
                .onSuccess { list ->
                    _uiState.update { it.copy(reports = list, isLoading = false) }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun onPixKeyChange(value: String) =
        _uiState.update { it.copy(pixKey = value, formError = null, message = null) }

    fun onCategoryChange(category: FraudReportCategory) =
        _uiState.update { it.copy(selectedCategory = category, formError = null) }

    fun onDescriptionChange(value: String) =
        _uiState.update { it.copy(description = value.take(500), formError = null, message = null) }

    fun submitReport(onSubmitted: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSubmitting) return

        val cleanKey = state.pixKey.trim()
        val cleanDesc = state.description.trim()
        val validationError = when {
            cleanKey.isEmpty() -> "Informe a chave Pix da conta suspeita."
            cleanDesc.length < 5 -> "Descreva o ocorrido com pelo menos 5 caracteres."
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(formError = validationError) }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, formError = null, message = null) }
        viewModelScope.launch {
            repository.reportByPixKey(
                pixKey = cleanKey,
                category = state.selectedCategory.apiValue,
                description = cleanDesc
            )
                .onSuccess { created ->
                    _uiState.update {
                        it.copy(
                            reports = listOf(created) + it.reports,
                            pixKey = "",
                            description = "",
                            selectedCategory = FraudReportCategory.SCAM,
                            isSubmitting = false,
                            message = "Denúncia #${created.id} registrada e enviada para análise da equipe antifraude."
                        )
                    }
                    onSubmitted()
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            formError = e.message ?: "Não foi possível registrar a denúncia."
                        )
                    }
                }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { SecurityCenterViewModel(container().fraudReportRepository) }
        }
    }
}
