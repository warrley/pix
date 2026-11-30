package com.example.mobile.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobile.container
import com.example.mobile.model.AccountResponse
import com.example.mobile.model.StatementEntry
import com.example.mobile.model.UserResponse
import com.example.mobile.network.BiometricCredentialStore
import com.example.mobile.network.NotificationPreferences
import com.example.mobile.network.NotificationPreferencesStore
import com.example.mobile.network.ProfilePhotoStore
import com.example.mobile.repository.AccountRepository
import com.example.mobile.repository.AuthRepository
import com.example.mobile.repository.TransferRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val user: UserResponse? = null,
    val accounts: List<AccountResponse> = emptyList(),
    val selectedAccountId: Long? = null,
    val statement: List<StatementEntry> = emptyList(),
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val biometricEnabled: Boolean = false,
    val photoPath: String? = null,
    val photoVersion: Int = 0,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val isBalanceVisible: Boolean = true,
    val error: String? = null,
    val message: String? = null
) {
    val selectedAccount: AccountResponse?
        get() = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
}

class HomeViewModel(
    private val authRepository: AuthRepository,
    private val accountRepository: AccountRepository,
    private val transferRepository: TransferRepository,
    private val notificationPreferencesStore: NotificationPreferencesStore? = null,
    private val profilePhotoStore: ProfilePhotoStore? = null,
    private val biometricCredentialStore: BiometricCredentialStore? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            user = authRepository.session.value?.user,
            notificationPreferences = authRepository.session.value?.user?.id
                ?.let { notificationPreferencesStore?.load(it) }
                ?: NotificationPreferences(),
            biometricEnabled = biometricCredentialStore?.isEnabled() == true,
            photoPath = authRepository.session.value?.user?.id?.let { profilePhotoStore?.getPhotoPath(it) },
            photoVersion = profilePhotoStore?.photoUpdates?.value ?: 0
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val knownTransactionIds = mutableSetOf<Long>()
    private val knownRefundedIds = mutableSetOf<Long>()
    private val notifiedFraudBlockedAccounts = mutableSetOf<Long>()
    private var isFirstStatementLoad = true

    private val _incomingTransferEvents = MutableSharedFlow<StatementEntry>(extraBufferCapacity = 10)
    val incomingTransferEvents = _incomingTransferEvents.asSharedFlow()

    private val _refundEvents = MutableSharedFlow<StatementEntry>(extraBufferCapacity = 10)
    val refundEvents = _refundEvents.asSharedFlow()

    private val _fraudBlockedEvents = MutableSharedFlow<String>(extraBufferCapacity = 5)
    val fraudBlockedEvents = _fraudBlockedEvents.asSharedFlow()

    init {
        authRepository.session
            .onEach { session ->
                val user = session?.user
                _uiState.update {
                    it.copy(
                        user = user,
                        photoPath = user?.id?.let { id -> profilePhotoStore?.getPhotoPath(id) }
                    )
                }
            }
            .launchIn(viewModelScope)

        profilePhotoStore?.photoUpdates
            ?.onEach { version ->
                val userId = _uiState.value.user?.id
                _uiState.update {
                    it.copy(
                        photoPath = userId?.let { id -> profilePhotoStore.getPhotoPath(id) },
                        photoVersion = version
                    )
                }
            }
            ?.launchIn(viewModelScope)
    }

    fun refresh() {
        val user = authRepository.session.value?.user ?: return
        val prefs = notificationPreferencesStore?.load(user.id) ?: _uiState.value.notificationPreferences
        val photo = profilePhotoStore?.getPhotoPath(user.id)
        _uiState.update {
            it.copy(
                user = user,
                notificationPreferences = prefs,
                photoPath = photo,
                isLoading = true,
                error = null
            )
        }
        viewModelScope.launch {
            accountRepository.getAccounts(user.id)
                .onSuccess { accounts ->
                    accounts.forEach { account ->
                        if (account.status == "fraud_blocked" && account.id !in notifiedFraudBlockedAccounts) {
                            notifiedFraudBlockedAccounts.add(account.id)
                            _fraudBlockedEvents.tryEmit(account.accountNumber)
                        }
                    }
                    _uiState.update { it.copy(accounts = accounts, isLoading = false) }
                    loadStatement()
                }
                .onFailure { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun selectAccount(id: Long) {
        knownTransactionIds.clear()
        isFirstStatementLoad = true
        _uiState.update { it.copy(selectedAccountId = id, statement = emptyList()) }
        loadStatement()
    }

    fun toggleBalanceVisibility() = _uiState.update { it.copy(isBalanceVisible = !it.isBalanceVisible) }

    fun disableBiometricLogin() {
        biometricCredentialStore?.clear()
        _uiState.update { it.copy(biometricEnabled = false, message = "Entrada por biometria desativada.") }
    }

    fun enableBiometricLogin(password: String, onDone: (error: String?) -> Unit) {
        val user = _uiState.value.user
        if (user == null || password.isEmpty()) {
            onDone("Informe sua senha atual para ativar a biometria.")
            return
        }
        viewModelScope.launch {
            authRepository.login(user.email, password)
                .onSuccess { updatedUser ->
                    biometricCredentialStore?.save(updatedUser.email, password, updatedUser.name)
                    _uiState.update {
                        it.copy(
                            biometricEnabled = biometricCredentialStore?.isEnabled() == true,
                            message = "Entrada por biometria ativada!"
                        )
                    }
                    onDone(null)
                }
                .onFailure { e ->
                    onDone(e.message ?: "Senha incorreta.")
                }
        }
    }

    fun setSmsNotifications(enabled: Boolean) = updateNotificationPreferences { copy(smsEnabled = enabled) }

    fun setEmailNotifications(enabled: Boolean) = updateNotificationPreferences { copy(emailEnabled = enabled) }

    fun setPushNotifications(enabled: Boolean) = updateNotificationPreferences { copy(pushEnabled = enabled) }

    private fun updateNotificationPreferences(
        transform: NotificationPreferences.() -> NotificationPreferences
    ) {
        val userId = _uiState.value.user?.id ?: return
        val updated = _uiState.value.notificationPreferences.transform()
        notificationPreferencesStore?.save(userId, updated)
        _uiState.update { it.copy(notificationPreferences = updated) }
    }

    fun createAccount() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, message = null, error = null) }
        viewModelScope.launch {
            accountRepository.createAccount()
                .onSuccess { account ->
                    _uiState.update {
                        it.copy(
                            accounts = it.accounts + account,
                            selectedAccountId = account.id,
                            statement = emptyList(),
                            isBusy = false,
                            message = "Conta ${account.accountNumber} criada com sucesso!"
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } }
        }
    }

    fun closeSelectedAccount() {
        val account = _uiState.value.selectedAccount ?: return
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, message = null, error = null) }
        viewModelScope.launch {
            accountRepository.closeAccount(account.id)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, message = "Conta ${account.accountNumber} encerrada.") }
                    refresh()
                }
                .onFailure { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } }
        }
    }

    fun consumeFeedback() = _uiState.update { it.copy(message = null, error = null) }

    fun logout() {
        viewModelScope.launch { authRepository.logout() }
    }

    private fun loadStatement() {
        val account = _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            transferRepository.statement(account.id)
                .onSuccess { entries ->
                    val visibleEntries = entries.filter { it.status != "failed" }

                    if (!isFirstStatementLoad) {
                        val newReceived = visibleEntries.filter { !it.isDebit && it.id !in knownTransactionIds && it.status != "refunded" }
                        newReceived.forEach { _incomingTransferEvents.tryEmit(it) }

                        val newRefunded = visibleEntries.filter { it.status == "refunded" && it.id !in knownRefundedIds }
                        newRefunded.forEach { _refundEvents.tryEmit(it) }
                    }
                    isFirstStatementLoad = false
                    knownTransactionIds.addAll(visibleEntries.map { it.id })
                    knownRefundedIds.addAll(visibleEntries.filter { it.status == "refunded" }.map { it.id })

                    // Ignore the answer if the user switched accounts meanwhile.
                    _uiState.update { if (it.selectedAccount?.id == account.id) it.copy(statement = visibleEntries) else it }
                }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = container()
                HomeViewModel(
                    authRepository = c.authRepository,
                    accountRepository = c.accountRepository,
                    transferRepository = c.transferRepository,
                    notificationPreferencesStore = c.notificationPreferencesStore,
                    profilePhotoStore = c.profilePhotoStore,
                    biometricCredentialStore = c.biometricCredentialStore
                )
            }
        }
    }
}
