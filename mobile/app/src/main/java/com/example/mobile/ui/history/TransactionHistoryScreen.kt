package com.example.mobile.ui.history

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDateRangePickerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobile.model.FraudReportCategory
import com.example.mobile.model.StatementEntry
import com.example.mobile.ui.components.ErrorText
import com.example.mobile.ui.components.FormField
import com.example.mobile.ui.components.LoadingBox
import com.example.mobile.ui.components.PixScaffold
import com.example.mobile.ui.components.ScreenColumn
import com.example.mobile.ui.theme.RuCoralRed
import com.example.mobile.ui.theme.RuGreen
import com.example.mobile.ui.theme.RuWarning
import com.example.mobile.util.PdfReportGenerator
import com.example.mobile.util.formatIsoDateToBr
import com.example.mobile.util.formatIsoTimestampToBr
import com.example.mobile.util.toBrl
import com.example.mobile.util.utcMillisToIsoDate
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionHistoryScreen(
    accountId: Long,
    accountBalance: String,
    onRefreshBalance: () -> Unit,
    onBack: () -> Unit
) {
    val viewModel: TransactionHistoryViewModel = viewModel(
        key = "history-$accountId",
        factory = TransactionHistoryViewModel.factory(accountId)
    )
    val state by viewModel.uiState.collectAsState()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current

    var selectedEntry by remember { mutableStateOf<StatementEntry?>(null) }
    var showRefundForm by remember { mutableStateOf(false) }
    var refundReason by remember { mutableStateOf("") }
    var showReportForm by remember { mutableStateOf(false) }
    var reportCategory by remember { mutableStateOf(FraudReportCategory.SCAM) }
    var reportDescription by remember { mutableStateOf("") }
    var showDateRangePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    PixScaffold(title = "", onBack = onBack) { padding ->
        if (state.isLoading && state.entries.isEmpty()) {
            LoadingBox()
            return@PixScaffold
        }

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = viewModel::load,
            modifier = Modifier.fillMaxSize()
        ) {
            ScreenColumn(padding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Histórico de movimentações",
                        color = colors.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    if (state.entries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val credits = state.entries.filter { !it.isDebit }.fold(BigDecimal.ZERO) { acc, tx -> acc + (tx.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                                    val debits = state.entries.filter { it.isDebit }.fold(BigDecimal.ZERO) { acc, tx -> acc + (tx.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                                    val file = PdfReportGenerator.generateStatementPdf(
                                        context = context,
                                        accountNumber = accountId.toString(),
                                        balanceBrl = accountBalance.toBrl(),
                                        totalCreditsBrl = credits.toBrl(),
                                        totalDebitsBrl = debits.toBrl(),
                                        entries = state.entries
                                    )
                                    PdfReportGenerator.sharePdf(context, file, "Extrato RuBank - Conta $accountId")
                                } catch (_: Exception) {}
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Extrato PDF",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
                    }
                }

            // Current balance summary card (Nubank style)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Saldo disponível",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = accountBalance.toBrl(),
                        color = colors.onSurface,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Search by person / CPF / key
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = {
                    Text("Buscar por pessoa, CPF/CNPJ ou chave", color = colors.onSurfaceVariant, fontSize = 14.sp)
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.onSurfaceVariant)
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.onSurface,
                    unfocusedTextColor = colors.onSurface,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outline
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Period filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryPeriodFilter.entries.forEach { period ->
                    val selected = state.periodFilter == period
                    val label = if (period == HistoryPeriodFilter.CUSTOM &&
                        state.customStartDate != null && state.customEndDate != null
                    ) {
                        "${formatIsoDateToBr(state.customStartDate!!)} – ${formatIsoDateToBr(state.customEndDate!!)}"
                    } else {
                        period.label
                    }
                    FilterChipItem(
                        label = label,
                        selected = selected,
                        onClick = {
                            if (period == HistoryPeriodFilter.CUSTOM) {
                                showDateRangePicker = true
                            } else {
                                viewModel.setPeriodFilter(period)
                            }
                        }
                    )
                }
            }

            // Direction / status filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryTypeFilter.entries.forEach { type ->
                    FilterChipItem(
                        label = type.label,
                        selected = state.typeFilter == type,
                        onClick = { viewModel.setTypeFilter(type) }
                    )
                }
            }

            state.message?.let { msg ->
                Surface(
                    color = RuGreen.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RuGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = RuGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = msg,
                            color = colors.onBackground,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = viewModel::clearMessage,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar mensagem",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            ErrorText(state.error)

            HorizontalDivider(color = colors.outline)

            val visible = state.filteredEntries
            if (visible.isEmpty()) {
                Text(
                    text = "Nenhuma movimentação encontrada para os filtros selecionados.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp
                )
            } else {
                visible.forEach { entry ->
                    HistoryTransactionRow(
                        entry = entry,
                        onClick = {
                            selectedEntry = entry
                            showRefundForm = false
                            refundReason = ""
                            showReportForm = false
                            reportCategory = FraudReportCategory.SCAM
                            reportDescription = ""
                            viewModel.clearRefundError()
                            viewModel.clearReportError()
                        }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

    // Transaction Details & Refund Bottom Sheet
    selectedEntry?.let { entry ->
        ModalBottomSheet(
            onDismissRequest = { if (!state.isRefunding && !state.isReportingFraud) selectedEntry = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (entry.isDebit) "Transferência enviada" else "Transferência recebida",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = entry.amount.toBrl(),
                    color = if (entry.isDebit) RuCoralRed else RuGreen,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                HorizontalDivider(color = colors.outline)

                DetailLine("Pessoa", entry.counterparty.name ?: "Não informado")
                entry.counterparty.docId?.takeIf { it.isNotBlank() }?.let {
                    DetailLine("CPF / CNPJ", it)
                }
                DetailLine("Status", statusLabel(entry.status))
                entry.createdAt?.let {
                    DetailLine("Data", formatIsoTimestampToBr(it))
                }
                entry.pixKeyUsed?.takeIf { it.isNotBlank() }?.let {
                    DetailLine("Chave Pix", it)
                }
                entry.endToEndId?.takeIf { it.isNotBlank() }?.let {
                    DetailLine("ID E2E", it)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val text = buildString {
                                appendLine("=== COMPROVANTE PIX - RUBANK ===")
                                appendLine("Tipo: ${if (entry.isDebit) "Transferência Enviada" else "Transferência Recebida"}")
                                appendLine("Valor: ${entry.amount.toBrl()}")
                                entry.createdAt?.let { appendLine("Data: ${formatIsoTimestampToBr(it)}") }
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
                                    myAccount = accountId.toString(),
                                    e2eId = entry.endToEndId ?: "E${entry.id}RUBANK",
                                    timestamp = formatIsoTimestampToBr(entry.createdAt),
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

                if (entry.status == "refunded") {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = RuWarning.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RuWarning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Replay, contentDescription = null, tint = RuWarning, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Transação Estornada", color = RuWarning, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            entry.refund?.reason?.takeIf { it.isNotBlank() }?.let {
                                Text("Motivo do estorno: $it", color = colors.onSurface, fontSize = 13.sp)
                            }
                            entry.refund?.decisionNote?.takeIf { it.isNotBlank() }?.let {
                                Text("Mensagem do operador: $it", color = colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else if (entry.status == "refund_rejected") {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = RuCoralRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RuCoralRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RuCoralRed, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Estorno não deu certo", color = RuCoralRed, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            entry.refund?.decisionNote?.takeIf { it.isNotBlank() }?.let {
                                Text("Motivo da recusa: $it", color = colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            entry.refund?.reason?.takeIf { it.isNotBlank() }?.let {
                                Text("Motivo solicitado: $it", color = colors.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    }
                } else if (entry.status == "refund_pending" || entry.status == "refund_requested") {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = colors.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Estorno em análise", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text(
                                text = "Sua solicitação de estorno foi enviada e está sob análise administrativa.",
                                color = colors.onSurface,
                                fontSize = 13.sp
                            )
                            entry.refund?.reason?.takeIf { it.isNotBlank() }?.let {
                                Text("Motivo informado: $it", color = colors.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    }
                } else if (entry.status == "completed" && entry.refund?.status != "pending" && entry.refund?.status != "approved") {
                    Spacer(Modifier.height(4.dp))
                    if (!showRefundForm) {
                        OutlinedButton(
                            onClick = { showRefundForm = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, tint = colors.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Devolver / Estornar Pix",
                                color = colors.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = "Motivo do estorno",
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Transferência duplicada",
                                "Valor incorreto",
                                "Desacordo comercial"
                            ).forEach { preset ->
                                FilterChipItem(
                                    label = preset,
                                    selected = refundReason == preset,
                                    onClick = { refundReason = preset }
                                )
                            }
                        }
                        FormField(
                            value = refundReason,
                            onValueChange = { refundReason = it },
                            label = "Motivo",
                            placeholder = "Descreva o motivo da devolução",
                            enabled = !state.isRefunding
                        )
                        ErrorText(state.refundError)
                        Button(
                            onClick = {
                                viewModel.refundTransaction(entry, refundReason) { updated ->
                                    selectedEntry = updated
                                    showRefundForm = false
                                    onRefreshBalance()
                                }
                            },
                            enabled = !state.isRefunding,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = RuCoralRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (state.isRefunding) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text("Confirmar estorno", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                val existingReport = state.reportsByTransactionId[entry.id]
                if (existingReport != null) {
                    val reportStatusLabel = when (existingReport.status) {
                        "resolved" -> "Resolvida"
                        "under_review" -> "Em análise"
                        "dismissed" -> "Arquivada"
                        else -> "Pendente"
                    }
                    val reportTone = when (existingReport.status) {
                        "resolved" -> RuGreen
                        "dismissed" -> colors.onSurfaceVariant
                        else -> RuWarning
                    }
                    Surface(
                        color = reportTone.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, reportTone.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Flag, contentDescription = null, tint = reportTone, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Denúncia #${existingReport.id} • $reportStatusLabel",
                                    color = reportTone,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${FraudReportCategory.labelFor(existingReport.category)}: ${existingReport.description}",
                                color = colors.onSurface,
                                fontSize = 12.sp
                            )
                            existingReport.resolutionNote?.takeIf { it.isNotBlank() }?.let { note ->
                                Text(
                                    text = "Parecer: $note",
                                    color = colors.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else if (!showReportForm) {
                    OutlinedButton(
                        onClick = {
                            showReportForm = true
                            showRefundForm = false
                            viewModel.clearReportError()
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, RuCoralRed.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = RuCoralRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Denunciar fraude / golpe",
                            color = RuCoralRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    HorizontalDivider(color = colors.outline)
                    Text(
                        text = "Denunciar fraude ou golpe",
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FraudReportCategory.entries.forEach { cat ->
                            FilterChipItem(
                                label = cat.label,
                                selected = reportCategory == cat,
                                onClick = { reportCategory = cat }
                            )
                        }
                    }
                    FormField(
                        value = reportDescription,
                        onValueChange = { reportDescription = it.take(500) },
                        label = "Descreva o ocorrido",
                        placeholder = "Explique o motivo da denúncia contra esta conta",
                        enabled = !state.isReportingFraud
                    )
                    ErrorText(state.reportError)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showReportForm = false },
                            enabled = !state.isReportingFraud,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancelar", color = colors.onSurface)
                        }
                        Button(
                            onClick = {
                                viewModel.reportFraud(entry, reportCategory, reportDescription) {
                                    showReportForm = false
                                    reportDescription = ""
                                }
                            },
                            enabled = !state.isReportingFraud,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = RuCoralRed),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isReportingFraud) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text("Enviar denúncia", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showDateRangePicker) {
        val dateRangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = dateRangeState.selectedStartDateMillis?.let(::utcMillisToIsoDate)
                        val end = dateRangeState.selectedEndDateMillis?.let(::utcMillisToIsoDate) ?: start
                        if (start != null && end != null) {
                            viewModel.setCustomDateRange(start, end)
                        }
                        showDateRangePicker = false
                    }
                ) {
                    Text("Aplicar", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("Cancelar", color = colors.onSurfaceVariant)
                }
            }
        ) {
            DateRangePicker(
                state = dateRangeState,
                title = {
                    Text(
                        text = "Filtrar por período",
                        modifier = Modifier.padding(16.dp),
                        fontWeight = FontWeight.Bold
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.primary else colors.surface)
            .border(1.dp, if (selected) colors.primary else colors.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else colors.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun HistoryTransactionRow(
    entry: StatementEntry,
    onClick: () -> Unit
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
                .padding(vertical = 12.dp),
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (entry.isDebit) "Transferência enviada" else "Transferência recebida",
                        color = colors.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = entry.counterparty.name ?: "Cliente RuBank",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.createdAt?.let {
                            Text(
                                text = formatIsoTimestampToBr(it),
                                color = colors.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        if (entry.status != "completed") {
                            StatusPillBadge(status = entry.status)
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = (if (entry.isDebit) "- " else "+ ") + entry.amount.toBrl(),
                color = if (entry.isDebit) RuCoralRed else RuGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
        HorizontalDivider(color = colors.outline)
    }
}

@Composable
private fun StatusPillBadge(status: String) {
    val colors = MaterialTheme.colorScheme
    val (bgColor, textColor, label) = when (status) {
        "refunded" -> Triple(RuWarning.copy(alpha = 0.15f), RuWarning, "Estornada")
        "refund_rejected" -> Triple(RuCoralRed.copy(alpha = 0.15f), RuCoralRed, "Estorno não deu certo")
        "refund_pending", "refund_requested" -> Triple(colors.primary.copy(alpha = 0.15f), colors.primary, "Estorno em análise")
        "cancelled" -> Triple(colors.outline.copy(alpha = 0.2f), colors.onSurfaceVariant, "Cancelada")
        "processing" -> Triple(colors.primary.copy(alpha = 0.15f), colors.primary, "Processando")
        "failed" -> Triple(RuCoralRed.copy(alpha = 0.15f), RuCoralRed, "Falhou")
        else -> Triple(colors.surface, colors.onSurface, statusLabel(status))
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = colors.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = colors.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

private fun statusLabel(status: String): String = when (status) {
    "completed" -> "Concluída"
    "refunded" -> "Estornada"
    "refund_pending", "refund_requested" -> "Estorno em análise"
    "refund_rejected" -> "Estorno não deu certo"
    "in_review" -> "Em análise"
    "cancelled" -> "Cancelada"
    "processing" -> "Processando"
    "failed" -> "Falhou"
    else -> status
}
