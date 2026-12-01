package com.example.mobile.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobile.ui.auth.AuthScreen
import com.example.mobile.ui.components.UnderDevelopmentScreen
import com.example.mobile.ui.history.TransactionHistoryScreen
import com.example.mobile.ui.home.HomeScreen
import com.example.mobile.ui.home.HomeViewModel
import com.example.mobile.ui.pix.DailyLimitScreen
import com.example.mobile.ui.pix.PixChargeScreen
import com.example.mobile.ui.pix.PixHubScreen
import com.example.mobile.ui.pix.PixKeysScreen
import com.example.mobile.ui.pix.PixQrScanScreen
import com.example.mobile.ui.pix.ScheduledTransfersScreen
import com.example.mobile.ui.profile.EditProfileScreen
import com.example.mobile.ui.security.ChangePasswordScreen
import com.example.mobile.ui.security.SecurityCenterScreen
import com.example.mobile.ui.summary.FinancialSummaryScreen
import com.example.mobile.ui.transfer.TransferScreen

@Composable
fun AppRoot(viewModel: AppViewModel = viewModel(factory = AppViewModel.Factory)) {
    val screen by viewModel.screen.collectAsState()
    val userId by viewModel.userId.collectAsState()
    val userName by viewModel.userName.collectAsState()

    BackHandler(enabled = screen != Screen.Login && screen != Screen.Home) { viewModel.back() }

    when (val current = screen) {
        Screen.Login -> AuthScreen()
        Screen.Home -> HomeScreen(
            viewModelKey = "home-$userId",
            onOpenPixHub = { accountId, balance ->
                viewModel.navigate(Screen.PixHub(accountId, balance))
            },
            onOpenTransfer = { accountId, balance ->
                viewModel.navigate(Screen.Transfer(accountId, balance))
            },
            onOpenHistory = { accountId, balance ->
                viewModel.navigate(Screen.TransactionHistory(accountId, balance))
            },
            onOpenEditProfile = {
                viewModel.navigate(Screen.EditProfile)
            },
            onOpenChangePassword = {
                viewModel.navigate(Screen.ChangePassword)
            },
            onOpenSecurityCenter = {
                viewModel.navigate(Screen.SecurityCenter)
            },
            onOpenSummary = { accountId ->
                viewModel.navigate(Screen.FinancialSummary(accountId))
            },
            onOpenUnderDevelopment = { feature ->
                viewModel.navigate(Screen.UnderDevelopment(feature))
            }
        )
        is Screen.PixHub -> PixHubScreen(
            onBack = viewModel::back,
            onOpenTransfer = { key, amount ->
                viewModel.navigate(
                    Screen.Transfer(
                        accountId = current.accountId,
                        balance = current.balance,
                        initialKey = key,
                        initialAmount = amount
                    )
                )
            },
            onOpenScheduledTransfers = {
                viewModel.navigate(Screen.ScheduledTransfers(current.accountId, current.balance))
            },
            onOpenQrScan = { startInPasteMode ->
                viewModel.navigate(
                    Screen.PixQrScan(
                        accountId = current.accountId,
                        balance = current.balance,
                        startInPasteMode = startInPasteMode
                    )
                )
            },
            onOpenCharge = {
                viewModel.navigate(Screen.PixCharge(current.accountId))
            },
            onOpenPixKeys = {
                viewModel.navigate(Screen.PixKeys(current.accountId))
            },
            onOpenDailyLimit = {
                viewModel.navigate(Screen.DailyLimit(current.accountId))
            },
            onOpenUnderDevelopment = { feature ->
                viewModel.navigate(Screen.UnderDevelopment(feature))
            }
        )
        is Screen.PixCharge -> PixChargeScreen(
            accountId = current.accountId,
            userName = userName,
            onOpenPixKeys = {
                viewModel.navigate(Screen.PixKeys(current.accountId))
            },
            onBack = viewModel::back
        )
        is Screen.PixQrScan -> PixQrScanScreen(
            accountId = current.accountId,
            startInPasteMode = current.startInPasteMode,
            onQrVerified = { verified ->
                viewModel.replaceTop(
                    Screen.Transfer(
                        accountId = current.accountId,
                        balance = current.balance,
                        initialKey = verified.pixKey,
                        initialAmount = verified.amount,
                        initialRecipient = verified.recipient,
                        initialDescription = verified.description
                    )
                )
            },
            onBack = viewModel::back
        )
        is Screen.PixKeys -> {
            val homeViewModel: HomeViewModel = viewModel(
                key = "home-$userId",
                factory = HomeViewModel.Factory
            )
            val homeState by homeViewModel.uiState.collectAsState()
            PixKeysScreen(
                accountId = current.accountId,
                otherAccounts = homeState.accounts.filter { it.id != current.accountId },
                onBack = viewModel::back
            )
        }
        is Screen.DailyLimit -> DailyLimitScreen(current.accountId, onBack = viewModel::back)
        is Screen.ScheduledTransfers -> ScheduledTransfersScreen(
            accountId = current.accountId,
            accountBalance = current.balance,
            onBack = viewModel::back
        )
        is Screen.Transfer -> {
            val homeViewModel: HomeViewModel = viewModel(
                key = "home-$userId",
                factory = HomeViewModel.Factory
            )
            val homeState by homeViewModel.uiState.collectAsState()
            TransferScreen(
                accountId = current.accountId,
                accountBalance = current.balance,
                recentStatement = homeState.statement,
                initialKey = current.initialKey,
                initialAmount = current.initialAmount,
                initialRecipient = current.initialRecipient,
                initialDescription = current.initialDescription,
                flowId = current.flowId,
                onBack = viewModel::back
            )
        }
        is Screen.FinancialSummary -> {
            val homeViewModel: HomeViewModel = viewModel(
                key = "home-$userId",
                factory = HomeViewModel.Factory
            )
            FinancialSummaryScreen(
                accountId = current.accountId,
                homeViewModel = homeViewModel,
                onBack = viewModel::back
            )
        }
        is Screen.TransactionHistory -> {
            val homeViewModel: HomeViewModel = viewModel(
                key = "home-$userId",
                factory = HomeViewModel.Factory
            )
            val homeState by homeViewModel.uiState.collectAsState()
            TransactionHistoryScreen(
                accountId = current.accountId,
                accountBalance = homeState.selectedAccount?.balance ?: current.balance,
                onRefreshBalance = homeViewModel::refresh,
                onBack = viewModel::back
            )
        }
        Screen.EditProfile -> EditProfileScreen(
            onOpenChangePassword = { viewModel.navigate(Screen.ChangePassword) },
            onBack = viewModel::back
        )
        Screen.ChangePassword -> ChangePasswordScreen(onBack = viewModel::back)
        Screen.SecurityCenter -> SecurityCenterScreen(
            onOpenChangePassword = { viewModel.navigate(Screen.ChangePassword) },
            onBack = viewModel::back
        )
        is Screen.UnderDevelopment -> UnderDevelopmentScreen(
            featureName = current.featureName,
            onBack = viewModel::back
        )
    }
}
