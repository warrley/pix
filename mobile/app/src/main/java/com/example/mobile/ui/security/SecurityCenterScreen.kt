package com.example.mobile.ui.security

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobile.model.FraudReportCategory
import com.example.mobile.model.FraudReportResponse
import com.example.mobile.ui.components.ErrorText
import com.example.mobile.ui.components.FormField
import com.example.mobile.ui.components.PixScaffold
import com.example.mobile.ui.components.ScreenColumn
import com.example.mobile.ui.theme.RuCoralRed
import com.example.mobile.ui.theme.RuGreen
import com.example.mobile.ui.theme.RuWarning
import com.example.mobile.util.formatIsoTimestampToBr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityCenterScreen(
    onOpenChangePassword: () -> Unit,
    onBack: () -> Unit,
    viewModel: SecurityCenterViewModel = viewModel(factory = SecurityCenterViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsState()
    val colors = MaterialTheme.colorScheme
    var showReportForm by remember { mutableStateOf(false) }

    PixScaffold(title = "", onBack = onBack) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = viewModel::loadReports,
            modifier = Modifier.fillMaxSize()
        ) {
            ScreenColumn(padding) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Central de Segurança",
                        color = colors.onBackground,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "Gerencie sua senha, denuncie contas suspeitas de golpe e acompanhe suas denúncias.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp
                )

                // Change password shortcut card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenChangePassword),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "Alterar senha",
                                    color = colors.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Atualize sua senha e encerre sessões antigas",
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant
                        )
                    }
                }

                // Fraud report section card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = null,
                                tint = RuCoralRed,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Denunciar fraude ou golpe",
                                    color = colors.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Reporte uma chave Pix suspeita para análise do time antifraude.",
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (!showReportForm) {
                            OutlinedButton(
                                onClick = { showReportForm = true },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, RuCoralRed.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Registrar nova denúncia",
                                    color = RuCoralRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            FormField(
                                value = state.pixKey,
                                onValueChange = viewModel::onPixKeyChange,
                                label = "Chave Pix denunciada",
                                placeholder = "CPF, CNPJ, e-mail, telefone ou chave aleatória",
                                enabled = !state.isSubmitting
                            )

                            Text(
                                text = "Tipo de ocorrência",
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FraudReportCategory.entries.forEach { category ->
                                    val selected = state.selectedCategory == category
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) colors.primary else colors.surfaceVariant)
                                            .border(
                                                1.dp,
                                                if (selected) colors.primary else colors.outline,
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { viewModel.onCategoryChange(category) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = category.label,
                                            color = if (selected) Color.White else colors.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = state.description,
                                onValueChange = viewModel::onDescriptionChange,
                                label = { Text("Descreva o ocorrido") },
                                placeholder = {
                                    Text(
                                        "Informe detalhes do golpe ou comportamento suspeito...",
                                        color = colors.onSurfaceVariant
                                    )
                                },
                                minLines = 3,
                                maxLines = 5,
                                enabled = !state.isSubmitting,
                                shape = RoundedCornerShape(14.dp),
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

                            ErrorText(state.formError)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showReportForm = false },
                                    enabled = !state.isSubmitting,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancelar", color = colors.onSurface)
                                }
                                Button(
                                    onClick = {
                                        viewModel.submitReport { showReportForm = false }
                                    },
                                    enabled = !state.isSubmitting,
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = RuCoralRed),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (state.isSubmitting) {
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
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RuGreen, modifier = Modifier.size(20.dp))
                            Text(msg, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                ErrorText(state.error)

                HorizontalDivider(color = colors.outline)

                Text(
                    text = "Minhas denúncias (${state.reports.size})",
                    color = colors.onBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                if (state.reports.isEmpty() && !state.isLoading) {
                    Text(
                        text = "Você ainda não enviou nenhuma denúncia. Também é possível denunciar diretamente nos detalhes de qualquer transferência no extrato.",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                } else {
                    state.reports.forEach { report ->
                        FraudReportCard(report = report)
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FraudReportCard(report: FraudReportResponse) {
    val colors = MaterialTheme.colorScheme
    val (badgeBg, badgeColor, statusText) = when (report.status) {
        "resolved" -> Triple(RuGreen.copy(alpha = 0.15f), RuGreen, "Resolvida")
        "under_review" -> Triple(RuWarning.copy(alpha = 0.15f), RuWarning, "Em análise")
        "dismissed" -> Triple(colors.outline.copy(alpha = 0.25f), colors.onSurfaceVariant, "Arquivada")
        else -> Triple(colors.primary.copy(alpha = 0.15f), colors.primary, "Pendente")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#${report.id} • ${FraudReportCategory.labelFor(report.category)}",
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = statusText,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            val targetLabel = buildString {
                report.reportedOwnerName?.takeIf { it.isNotBlank() }?.let { append(it) }
                report.reportedAccountNumber?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append(" • ")
                    append("Conta $it")
                }
            }.ifBlank { "Conta #${report.reportedAccountId}" }

            Text(
                text = "Denunciado: $targetLabel",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = report.description,
                color = colors.onSurface,
                fontSize = 13.sp
            )

            report.resolutionNote?.takeIf { it.isNotBlank() }?.let { note ->
                Surface(
                    color = colors.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Parecer: $note",
                        color = colors.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            report.createdAt?.let {
                Text(
                    text = "Enviada em ${formatIsoTimestampToBr(it)}",
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}
