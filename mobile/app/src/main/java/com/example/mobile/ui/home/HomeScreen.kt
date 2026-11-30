package com.example.mobile.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Pix
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobile.model.AccountResponse
import com.example.mobile.model.StatementEntry
import com.example.mobile.ui.components.ErrorText
import com.example.mobile.ui.components.FormField
import com.example.mobile.ui.components.LoadingBox
import com.example.mobile.ui.components.ProfileAvatar
import com.example.mobile.ui.components.RubyGemIcon
import com.example.mobile.ui.theme.RuCoralRed
import com.example.mobile.ui.theme.RuGreen
import com.example.mobile.ui.theme.RuRubyDark
import com.example.mobile.ui.theme.RuRubyRed
import com.example.mobile.util.BiometricAuthHelper
import com.example.mobile.util.NotificationHelper
import com.example.mobile.util.PdfReportGenerator
import com.example.mobile.util.displayDate
import com.example.mobile.util.toBrl
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenPixHub: (Long, String) -> Unit,
    onOpenTransfer: (Long, String) -> Unit,
    onOpenHistory: (Long, String) -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSummary: (Long) -> Unit,
    onOpenUnderDevelopment: (String) -> Unit,
    viewModelKey: String,
    viewModel: HomeViewModel = viewModel(key = viewModelKey, factory = HomeViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsState()
    var showProfileSheet by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var selectedEntryForReceipt by remember { mutableStateOf<StatementEntry?>(null) }
    var showEnableBiometricDialog by remember { mutableStateOf(false) }
    var biometricPassword by remember { mutableStateOf("") }
    var biometricDialogError by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val biometricAvailable = remember(context) { BiometricAuthHelper.canAuthenticate(context) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
        launch {
            viewModel.incomingTransferEvents.collect { incoming ->
                NotificationHelper.notifyPixReceived(
                    context = context,
                    amountBrl = incoming.amount.toBrl(),
                    senderName = incoming.counterparty.name ?: "Cliente RuBank"
                )
            }
        }
        launch {
            viewModel.refundEvents.collect { refunded ->
                NotificationHelper.notifyPixRefunded(
                    context = context,
                    amountBrl = refunded.amount.toBrl(),
                    counterpartyName = refunded.counterparty.name
                )
            }
        }
        launch {
            viewModel.fraudBlockedEvents.collect { accountNumber ->
                NotificationHelper.notifyAccountFraudBlocked(
                    context = context,
                    accountNumber = accountNumber
                )
            }
        }
    }

    val selectedAccount = state.selectedAccount

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            if (selectedAccount != null) {
                RuFloatingDock(
                    onHomeClick = viewModel::refresh,
                    onInvestmentsClick = { onOpenUnderDevelopment("Investimentos") },
                    onShoppingClick = { onOpenUnderDevelopment("Shopping RuBank") }
                )
            }
        }
    ) { padding ->
        if (state.isLoading && state.accounts.isEmpty()) {
            LoadingBox()
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .verticalScroll(rememberScrollState())
            ) {
                // Original Nubank Header (Figma Tela 1 — leftmost original screen)
            HomeHeroHeader(
                userName = state.user?.name?.substringBefore(' ').orEmpty(),
                photoPath = state.photoPath,
                photoVersion = state.photoVersion,
                isBalanceVisible = state.isBalanceVisible,
                isNotificationsEnabled = NotificationHelper.areNotificationsEnabled(context),
                onAvatarClick = { showProfileSheet = true },
                onNotificationsClick = { showProfileSheet = true },
                onToggleBalance = viewModel::toggleBalanceVisibility,
                onHelpClick = { onOpenUnderDevelopment("Ajuda") },
                onSecurityClick = { onOpenUnderDevelopment("Central de Segurança") },
                onCaixinhasClick = { onOpenUnderDevelopment("Caixinhas") },
                onSummaryPromoClick = {
                    selectedAccount?.let { onOpenSummary(it.id) }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                state.message?.let {
                    Text(it, color = RuGreen, style = MaterialTheme.typography.bodyMedium)
                }
                ErrorText(state.error)

                if (selectedAccount == null) {
                    EmptyAccountCard(
                        isBusy = state.isBusy,
                        onCreateAccount = viewModel::createAccount
                    )
                } else {
                    // "Saldo em conta" section — tap to open Transaction History (Nubank style)
                    BalanceSection(
                        account = selectedAccount,
                        balanceVisible = state.isBalanceVisible,
                        onClick = { onOpenHistory(selectedAccount.id, selectedAccount.balance) }
                    )

                    // Circular Quick Actions Row (Área Pix + Transferir shortcut + prototype placeholders)
                    QuickActionsRow(
                        enabled = selectedAccount.isActive && !state.isBusy,
                        onAreaPix = { onOpenPixHub(selectedAccount.id, selectedAccount.balance) },
                        onTransfer = { onOpenTransfer(selectedAccount.id, selectedAccount.balance) },
                        onPay = { onOpenUnderDevelopment("Pagar") },
                        onRecharge = { onOpenUnderDevelopment("Recarga de celular") }
                    )

                    // Informational account badge (account switching/closing lives in Profile)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = colors.onSurface
                        )
                        Text(
                            text = "Agência ${selectedAccount.agencyNumber} • Conta ${selectedAccount.accountNumber}",
                            color = colors.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }

                    // Promo Card (Figma Tela 1 bottom card with heart icon)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUnderDevelopment("Convidar amigos") },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Convide todo mundo para o RuBank",
                                    color = colors.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Coisa boa a gente compartilha.",
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = colors.outline)

                    // Extrato / Movimentações
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Histórico de movimentações",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.statement.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    try {
                                        val credits = state.statement.filter { !it.isDebit }.fold(BigDecimal.ZERO) { acc, tx -> acc + (tx.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                                        val debits = state.statement.filter { it.isDebit }.fold(BigDecimal.ZERO) { acc, tx -> acc + (tx.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                                        val file = PdfReportGenerator.generateStatementPdf(
                                            context = context,
                                            accountNumber = state.selectedAccount?.accountNumber.orEmpty(),
                                            balanceBrl = state.selectedAccount?.balanceAmount?.toBrl() ?: "R$ 0,00",
                                            totalCreditsBrl = credits.toBrl(),
                                            totalDebitsBrl = debits.toBrl(),
                                            entries = state.statement
                                        )
                                        PdfReportGenerator.sharePdf(context, file, "Extrato RuBank - Conta ${state.selectedAccount?.accountNumber}")
                                    } catch (_: Exception) {}
                                }
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Extrato PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (state.statement.isEmpty()) {
                        Text(
                            text = "Nenhuma movimentação registrada nesta conta ainda.",
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        state.statement.forEach { entry ->
                            StatementRow(entry, onClick = { selectedEntryForReceipt = entry })
                        }
                    }
                }
                Spacer(Modifier.height(72.dp))
            }
        }
    }
    }

    // Profile & Account Management ModalBottomSheet (Criar conta, Alternar conta, Encerrar conta, Logout)
    if (showProfileSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ProfileAvatar(
                        photoPath = state.photoPath,
                        photoVersion = state.photoVersion,
                        size = 52.dp,
                        iconSize = 28.dp,
                        backgroundColor = colors.primary,
                        iconTint = Color.White,
                        contentDescription = null
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.user?.name ?: "Cliente RuBank",
                            color = colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = state.user?.email.orEmpty(),
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    IconButton(
                        onClick = {
                            showProfileSheet = false
                            onOpenEditProfile()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar perfil",
                            tint = colors.primary
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        showProfileSheet = false
                        onOpenEditProfile()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Editar perfil e foto", color = colors.primary, fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(color = colors.outline)

                Text(
                    text = "Minhas contas bancárias",
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                state.accounts.forEach { acc ->
                    val isSelected = acc.id == selectedAccount?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) colors.primaryContainer else colors.surfaceVariant)
                            .clickable {
                                viewModel.selectAccount(acc.id)
                                showProfileSheet = false
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Ag. ${acc.agencyNumber} • Conta ${acc.accountNumber}",
                                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Saldo: ${acc.balance.toBrl()} (${acc.status})",
                                color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Selecionada",
                                tint = colors.onPrimaryContainer
                            )
                        }
                    }
                }

                // Create new bank account button inside Profile
                Button(
                    onClick = {
                        viewModel.createAccount()
                        showProfileSheet = false
                    },
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir nova conta bancária", color = Color.White, fontWeight = FontWeight.Bold)
                }

                // Close current active account button inside Profile
                if (selectedAccount != null && selectedAccount.isActive) {
                    OutlinedButton(
                        onClick = {
                            showProfileSheet = false
                            confirmClose = true
                        },
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = RuCoralRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Encerrar conta ${selectedAccount.accountNumber}",
                            color = RuCoralRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HorizontalDivider(color = colors.outline)

                Text(
                    text = "Preferências de Notificação",
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                NotificationToggleRow(
                    title = "Notificações por SMS",
                    subtitle = state.user?.phone?.takeIf { it.isNotBlank() } ?: "Receba alertas via SMS",
                    checked = state.notificationPreferences.smsEnabled,
                    onCheckedChange = viewModel::setSmsNotifications
                )

                NotificationToggleRow(
                    title = "Notificações por e-mail",
                    subtitle = state.user?.email.orEmpty().ifBlank { "Receba comprovantes por e-mail" },
                    checked = state.notificationPreferences.emailEnabled,
                    onCheckedChange = viewModel::setEmailNotifications
                )

                NotificationToggleRow(
                    title = "Notificações no app",
                    subtitle = if (state.notificationPreferences.pushEnabled && NotificationHelper.areNotificationsEnabled(context))
                        "Avisar sobre Pix enviado, recebido e segurança"
                    else
                        "Notificações desativadas",
                    checked = state.notificationPreferences.pushEnabled && NotificationHelper.areNotificationsEnabled(context),
                    onCheckedChange = { isChecked ->
                        viewModel.setPushNotifications(isChecked)
                        NotificationHelper.setNotificationsEnabled(context, isChecked)
                    }
                )

                if (biometricAvailable) {
                    HorizontalDivider(color = colors.outline)

                    Text(
                        text = "Segurança",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    NotificationToggleRow(
                        title = "Entrar com biometria (digital)",
                        subtitle = if (state.biometricEnabled) "Ativada para próximos logins" else "Use sua digital na tela de login",
                        checked = state.biometricEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                viewModel.disableBiometricLogin()
                            } else {
                                showProfileSheet = false
                                biometricPassword = ""
                                biometricDialogError = null
                                showEnableBiometricDialog = true
                            }
                        }
                    )
                }

                HorizontalDivider(color = colors.outline)

                // Logout button inside Profile
                TextButton(
                    onClick = {
                        showProfileSheet = false
                        viewModel.logout()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = RuCoralRed)
                    Spacer(Modifier.width(8.dp))
                    Text("Sair do aplicativo", color = RuCoralRed, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (confirmClose) {
        AlertDialog(
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            onDismissRequest = { confirmClose = false },
            title = { Text("Encerrar conta?") },
            text = { Text("Só é possível encerrar contas com saldo zero. Essa ação não pode ser desfeita.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClose = false
                        viewModel.closeSelectedAccount()
                    }
                ) { Text("Encerrar", color = RuCoralRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) {
                    Text("Cancelar", color = colors.onSurface)
                }
            }
        )
    }

    val entryForReceipt = selectedEntryForReceipt
    if (entryForReceipt != null) {
        val entry = entryForReceipt
        ModalBottomSheet(
            onDismissRequest = { selectedEntryForReceipt = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Comprovante Pix",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    IconButton(onClick = { selectedEntryForReceipt = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (entry.isDebit) "Transferência enviada" else "Transferência recebida",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = (if (entry.isDebit) "- " else "+ ") + entry.amount.toBrl(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (entry.isDebit) RuCoralRed else RuGreen,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Status: ${entry.status}",
                        style = MaterialTheme.typography.bodySmall,
                        color = RuGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceiptDetailRow("Data e hora", entry.displayDate)
                    val counterpartyLabel = if (entry.isDebit) "Destinatário" else "Remetente"
                    ReceiptDetailRow(counterpartyLabel, entry.counterparty.name ?: "Cliente RuBank")
                    entry.pixKeyUsed?.takeIf { it.isNotBlank() }?.let {
                        ReceiptDetailRow("Chave Pix utilizada", it)
                    }
                    entry.counterparty.docId?.takeIf { it.isNotBlank() }?.let {
                        ReceiptDetailRow("CPF / CNPJ", it)
                    }
                    entry.counterparty.accountNumber?.takeIf { it.isNotBlank() }?.let {
                        ReceiptDetailRow("Conta", it)
                    }
                    ReceiptDetailRow("Instituição", "RuBank Instituição de Pagamento S.A.")
                    val e2e = entry.endToEndId ?: "E${entry.id}RUBANK"
                    ReceiptDetailRow("ID da Transação", e2e)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val text = buildString {
                                appendLine("=== COMPROVANTE PIX - RUBANK ===")
                                appendLine("Tipo: ${if (entry.isDebit) "Transferência Enviada" else "Transferência Recebida"}")
                                appendLine("Valor: ${entry.amount.toBrl()}")
                                appendLine("Data: ${entry.displayDate}")
                                val label = if (entry.isDebit) "Destinatário" else "Remetente"
                                appendLine("$label: ${entry.counterparty.name ?: "Cliente RuBank"}")
                                entry.counterparty.docId?.let { appendLine("Documento: $it") }
                                entry.counterparty.accountNumber?.let { appendLine("Conta: $it") }
                                appendLine("ID Transação: ${entry.endToEndId ?: entry.id}")
                                appendLine("Status: ${entry.status}")
                                appendLine("================================")
                            }
                            PdfReportGenerator.shareText(context, text, "Compartilhar Comprovante")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartilhar", fontSize = 13.sp)
                    }

                    Button(
                        onClick = {
                            try {
                                val pdf = PdfReportGenerator.generateReceiptPdf(
                                    context = context,
                                    isDebit = entry.isDebit,
                                    amountBrl = entry.amount.toBrl(),
                                    counterpartyName = entry.counterparty.name ?: "Cliente RuBank",
                                    counterpartyAccount = entry.counterparty.accountNumber,
                                    myAccount = state.selectedAccount?.accountNumber,
                                    e2eId = entry.endToEndId ?: "E${entry.id}RUBANK",
                                    timestamp = entry.displayDate,
                                    status = entry.status
                                )
                                PdfReportGenerator.sharePdf(context, pdf, "Comprovante Pix - ${entry.amount.toBrl()}")
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar PDF", color = Color.White, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showEnableBiometricDialog) {
        AlertDialog(
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            onDismissRequest = { showEnableBiometricDialog = false },
            title = { Text("Ativar entrada por digital") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Confirme sua senha atual para vincular sua biometria a este aparelho.")
                    FormField(
                        value = biometricPassword,
                        onValueChange = {
                            biometricPassword = it
                            biometricDialogError = null
                        },
                        label = "Senha atual",
                        isPassword = true
                    )
                    ErrorText(biometricDialogError)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val activity = BiometricAuthHelper.findFragmentActivity(context)
                        if (activity == null) {
                            biometricDialogError = "Biometria indisponível."
                            return@TextButton
                        }
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            title = "Confirmar digital",
                            subtitle = "Toque no sensor para ativar a entrada por biometria",
                            negativeButtonText = "Cancelar",
                            onSuccess = {
                                viewModel.enableBiometricLogin(biometricPassword) { err ->
                                    if (err == null) {
                                        showEnableBiometricDialog = false
                                    } else {
                                        biometricDialogError = err
                                    }
                                }
                            },
                            onError = { err -> biometricDialogError = err }
                        )
                    }
                ) { Text("Confirmar", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEnableBiometricDialog = false }) {
                    Text("Cancelar", color = colors.onSurface)
                }
            }
        )
    }
}

@Composable
private fun HomeHeroHeader(
    userName: String,
    photoPath: String?,
    photoVersion: Int,
    isBalanceVisible: Boolean,
    isNotificationsEnabled: Boolean,
    onAvatarClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onToggleBalance: () -> Unit,
    onHelpClick: () -> Unit,
    onSecurityClick: () -> Unit,
    onCaixinhasClick: () -> Unit,
    onSummaryPromoClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RuRubyRed, RuRubyDark)
                )
            )
            .padding(top = 42.dp, bottom = 20.dp)
    ) {
        // Top row: Avatar (opens Profile) + Eye + Help + Shield (matches Figma Tela 1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.clickable(onClick = onAvatarClick)
            ) {
                ProfileAvatar(
                    photoPath = photoPath,
                    photoVersion = photoVersion,
                    size = 46.dp,
                    iconSize = 24.dp,
                    backgroundColor = Color.White.copy(alpha = 0.18f),
                    iconTint = Color.White,
                    contentDescription = "Perfil e contas"
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .align(Alignment.TopEnd)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNotificationsClick) {
                    Icon(
                        imageVector = if (isNotificationsEnabled) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                        contentDescription = "Configurar notificações",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onToggleBalance) {
                    Icon(
                        imageVector = if (isBalanceVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Ocultar ou mostrar saldo",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onHelpClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                        contentDescription = "Ajuda",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onSecurityClick) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = "Central de Segurança",
                        tint = Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = "Olá, ${userName.ifBlank { "Cliente" }}",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(Modifier.height(14.dp))

        // Figma Tela 1 Header Highlight Cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(175.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onCaixinhasClick)
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        Icons.Default.Savings,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Conheça as Caixinhas do RuBank",
                        color = Color.White,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(185.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .clickable(onClick = onSummaryPromoClick)
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RubyGemIcon(size = 24.dp)
                        Text(
                            text = "⋮",
                            color = RuRubyDark,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Chegou seu resumo financeiro mensal",
                        color = RuRubyRed,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceSection(
    account: AccountResponse,
    balanceVisible: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saldo em conta",
                color = colors.onBackground,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Ver histórico de movimentações",
                tint = colors.onSurfaceVariant
            )
        }
        Text(
            text = if (balanceVisible) account.balance.toBrl() else "••••",
            color = colors.onBackground,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )
        if (!account.isActive) {
            Text(
                text = "Conta ${account.status}",
                color = RuCoralRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun QuickActionsRow(
    enabled: Boolean,
    onAreaPix: () -> Unit,
    onTransfer: () -> Unit,
    onPay: () -> Unit,
    onRecharge: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CircularActionItem(
            icon = Icons.Default.Pix,
            label = "Área Pix",
            enabled = enabled,
            onClick = onAreaPix
        )
        CircularActionItem(
            icon = Icons.AutoMirrored.Filled.CompareArrows,
            label = "Transferir",
            enabled = enabled,
            onClick = onTransfer
        )
        CircularActionItem(
            icon = Icons.Default.QrCode2,
            label = "Pagar",
            enabled = true,
            onClick = onPay
        )
        CircularActionItem(
            icon = Icons.Default.Smartphone,
            label = "Recarga de\ncelular",
            enabled = true,
            onClick = onRecharge
        )
    }
}

@Composable
private fun CircularActionItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(74.dp)
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .clickable(enabled = enabled, onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.primary)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = colors.onBackground,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyAccountCard(
    isBusy: Boolean,
    onCreateAccount: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Abra sua primeira conta RuBank",
                color = colors.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = "Com ela você pode cadastrar chaves Pix, enviar e receber transferências instantâneas e visualizar o Resumo Financeiro.",
                color = colors.onSurfaceVariant,
                fontSize = 14.sp
            )
            Button(
                onClick = onCreateAccount,
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Criar minha primeira conta", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StatementRow(
    entry: StatementEntry,
    onClick: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(colors.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = null,
                        tint = if (entry.isDebit) RuCoralRed else RuGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = if (entry.isDebit) "Transferência enviada" else "Transferência recebida",
                        color = colors.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = entry.counterparty.name ?: "Pix • ${entry.status}",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
            Text(
                text = (if (entry.isDebit) "- " else "+ ") + entry.amount.toBrl(),
                color = if (entry.isDebit) RuCoralRed else RuGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
        HorizontalDivider(color = colors.outline)
    }
}

@Composable
private fun ReceiptDetailRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RuFloatingDock(
    onHomeClick: () -> Unit,
    onInvestmentsClick: () -> Unit,
    onShoppingClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(colors.surface.copy(alpha = 0.96f))
                .border(1.dp, colors.outline, RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onHomeClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = "Início",
                    tint = Color.White
                )
            }
            IconButton(onClick = onInvestmentsClick, modifier = Modifier.size(42.dp)) {
                Icon(
                    Icons.Default.AttachMoney,
                    contentDescription = "Investimentos",
                    tint = colors.onSurfaceVariant
                )
            }
            IconButton(onClick = onShoppingClick, modifier = Modifier.size(42.dp)) {
                Icon(
                    Icons.Default.ShoppingBag,
                    contentDescription = "Shopping",
                    tint = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.6f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = subtitle,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.primary
            )
        )
    }
}
