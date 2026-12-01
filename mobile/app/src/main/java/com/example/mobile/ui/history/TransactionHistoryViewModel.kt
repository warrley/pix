package com.example.mobile.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobile.container
import com.example.mobile.model.FraudReportCategory
import com.example.mobile.model.FraudReportResponse
import com.example.mobile.model.StatementEntry
import com.example.mobile.repository.FraudReportRepository
import com.example.mobile.repository.TransferRepository
import com.example.mobile.util.daysAgoIsoDate
import com.example.mobile.util.todayIsoDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryPeriodFilter(val label: String) {
    ALL("Tudo"),
    TODAY("Hoje"),
    DAYS_7("7 dias"),
    DAYS_30("30 dias"),
    CUSTOM("Período")
}

enum class HistoryTypeFilter(val label: String) {
    ALL("Todas"),
    SENT("Enviadas"),
    RECEIVED("Recebidas"),
    REFUNDED("Estornadas"),
    CANCELLED("Canceladas")
}

data class TransactionHistoryUiState(
    val entries: List<StatementEntry> = emptyList(),
    val periodFilter: HistoryPeriodFilter = HistoryPeriodFilter.ALL,
    val typeFilter: HistoryTypeFilter = HistoryTypeFilter.ALL,
    val searchQuery: String = "",
    val customStartDate: String? = null,
    val customEndDate: String? = null,
    val isLoading: Boolean = true,
    val isRefunding: Boolean = false,
    val isReportingFraud: Boolean = false,
    val error: String? = null,
    val refundError: String? = null,
    val reportError: String? = null,
    val reportsByTransactionId: Map<Long, FraudReportResponse> = emptyMap(),
    val message: String? = null
) {
    val reportedTransactionIds: Set<Long> get() = reportsByTransactionId.keys
    val filteredEntries: List<StatementEntry>
        get() {
            val query = searchQuery.trim().lowercase()
            return entries.filter { entry ->
                val matchesType = when (typeFilter) {
                    HistoryTypeFilter.ALL -> true
                    HistoryTypeFilter.SENT -> entry.isDebit
                    HistoryTypeFilter.RECEIVED -> !entry.isDebit
                    HistoryTypeFilter.REFUNDED -> entry.status == "refunded"
                    HistoryTypeFilter.CANCELLED -> entry.status == "cancelled"
                }
                val matchesQuery = query.isEmpty() ||
                    entry.counterparty.name.orEmpty().lowercase().contains(query) ||
                    entry.counterparty.docId.orEmpty().lowercase().contains(query) ||
                    entry.pixKeyUsed.orEmpty().lowercase().contains(query) ||
                    entry.endToEndId.orEmpty().lowercase().contains(query)
                matchesType && matchesQuery
            }
        }
}

class TransactionHistoryViewModel(
    private val accountId: Long,
    private val repository: TransferRepository,
    private val fraudReportRepository: FraudReportRepository? = null,
    private val todayProvider: () -> String = { todayIsoDate() },
    private val daysAgoProvider: (Int) -> String = { daysAgoIsoDate(it) }
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionHistoryUiState())
    val uiState: StateFlow<TransactionHistoryUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        val state = _uiState.value
        val (startDate, endDate) = resolveDateRange(state)
        val backendStatus = when (state.typeFilter) {
            HistoryTypeFilter.CANCELLED -> "cancelled"
            else -> null
        }

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.statement(
                accountId = accountId,
                startDate = startDate,
                endDate = endDate,
                status = backendStatus,
                perPage = 100
            )
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            entries = list.filter { tx -> tx.status != "failed" },
                            isLoading = false
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
        loadExistingFraudReports()
    }

    private fun loadExistingFraudReports() {
        val reportRepo = fraudReportRepository ?: return
        viewModelScope.launch {
            reportRepo.listReports()
                .onSuccess { reports ->
                    val mapped = reports
                        .filter { it.transactionId != null }
                        .associateBy { it.transactionId!! }
                    _uiState.update { it.copy(reportsByTransactionId = it.reportsByTransactionId + mapped) }
                }
        }
    }

    fun setPeriodFilter(filter: HistoryPeriodFilter) {
        _uiState.update { it.copy(periodFilter = filter) }
        if (filter != HistoryPeriodFilter.CUSTOM ||
            (_uiState.value.customStartDate != null && _uiState.value.customEndDate != null)
        ) {
            load()
        }
    }

    fun setCustomDateRange(startDate: String, endDate: String) {
        _uiState.update {
            it.copy(
                periodFilter = HistoryPeriodFilter.CUSTOM,
                customStartDate = startDate,
                customEndDate = endDate
            )
        }
        load()
    }

    fun setTypeFilter(filter: HistoryTypeFilter) {
        val prev = _uiState.value.typeFilter
        _uiState.update { it.copy(typeFilter = filter) }
        if (prev == HistoryTypeFilter.CANCELLED || filter == HistoryTypeFilter.CANCELLED) {
            load()
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearRefundError() {
        _uiState.update { it.copy(refundError = null) }
    }

    fun clearReportError() {
        _uiState.update { it.copy(reportError = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun reportFraud(
        entry: StatementEntry,
        category: FraudReportCategory,
        description: String,
        onSuccess: () -> Unit
    ) {
        val cleanDescription = description.trim()
        if (cleanDescription.length < 5) {
            _uiState.update { it.copy(reportError = "Descreva o ocorrido com pelo menos 5 caracteres.") }
            return
        }
        val reportRepo = fraudReportRepository ?: run {
            _uiState.update { it.copy(reportError = "Serviço de denúncias indisponível.") }
            return
        }
        if (_uiState.value.isReportingFraud) return

        _uiState.update { it.copy(isReportingFraud = true, reportError = null, message = null) }
        viewModelScope.launch {
            reportRepo.reportByTransaction(
                transactionId = entry.id,
                category = category.apiValue,
                description = cleanDescription
            )
                .onSuccess { created ->
                    _uiState.update { current ->
                        current.copy(
                            isReportingFraud = false,
                            reportsByTransactionId = current.reportsByTransactionId + (entry.id to created),
                            message = "Denúncia #${created.id} registrada com sucesso para análise antifraude!"
                        )
                    }
                    onSuccess()
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isReportingFraud = false,
                            reportError = e.message ?: "Não foi possível registrar a denúncia."
                        )
                    }
                }
        }
    }

    fun refundTransaction(
        entry: StatementEntry,
        reason: String,
        onSuccess: (updated: StatementEntry) -> Unit
    ) {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            _uiState.update { it.copy(refundError = "Informe o motivo do estorno.") }
            return
        }
        if (_uiState.value.isRefunding) return

        _uiState.update { it.copy(isRefunding = true, refundError = null, message = null) }
        viewModelScope.launch {
            repository.refund(entry.id, cleanReason)
                .onSuccess { receipt ->
                    val updated = entry.copy(
                        status = receipt.status,
                        refund = com.example.mobile.model.RefundRequestInfo(
                            status = if (receipt.status == "refunded") "approved" else "pending",
                            reason = cleanReason
                        )
                    )
                    _uiState.update { current ->
                        current.copy(
                            entries = current.entries.map { if (it.id == entry.id) updated else it },
                            isRefunding = false,
                            message = "Solicitação de estorno enviada com sucesso para análise!"
                        )
                    }
                    onSuccess(updated)
                    viewModelScope.launch {
                        kotlinx.coroutines.delay(4000)
                        _uiState.update { current ->
                            if (current.message == "Solicitação de estorno enviada com sucesso para análise!") {
                                current.copy(message = null)
                            } else {
                                current
                            }
                        }
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isRefunding = false,
                            refundError = e.message ?: "Não foi possível estornar esta transação."
                        )
                    }
                }
        }
    }

    private fun resolveDateRange(state: TransactionHistoryUiState): Pair<String?, String?> {
        val today = todayProvider()
        return when (state.periodFilter) {
            HistoryPeriodFilter.ALL -> null to null
            HistoryPeriodFilter.TODAY -> today to today
            HistoryPeriodFilter.DAYS_7 -> daysAgoProvider(6) to today
            HistoryPeriodFilter.DAYS_30 -> daysAgoProvider(29) to today
            HistoryPeriodFilter.CUSTOM -> state.customStartDate to state.customEndDate
        }
    }

    companion object {
        fun factory(accountId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = container()
                TransactionHistoryViewModel(accountId, c.transferRepository, c.fraudReportRepository)
            }
        }
    }
}
