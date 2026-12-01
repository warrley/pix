package com.example.mobile.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserResponse(
    val id: Long,
    val name: String,
    val email: String,
    val phone: String? = null,
    @SerialName("doc_id") val docId: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class UserUpdateRequest(
    val name: String,
    val email: String,
    val phone: String? = null
)

@Serializable
data class UserUpdateBody(val user: UserUpdateRequest)

@Serializable
data class PasswordChangeRequest(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("new_password_confirmation") val newPasswordConfirmation: String
)

enum class FraudReportCategory(val apiValue: String, val label: String) {
    SCAM("scam", "Golpe / Fraude"),
    PHISHING("phishing", "Phishing / Link falso"),
    IMPERSONATION("impersonation", "Falsa identidade"),
    SUSPICIOUS_ACTIVITY("suspicious_activity", "Atividade suspeita"),
    OTHER("other", "Outro");

    companion object {
        fun labelFor(value: String?): String =
            entries.firstOrNull { it.apiValue == value }?.label ?: (value ?: "Outro")
    }
}

@Serializable
data class FraudReportCreateRequest(
    @SerialName("pix_key") val pixKey: String? = null,
    @SerialName("transaction_id") val transactionId: Long? = null,
    @SerialName("reported_account_id") val reportedAccountId: Long? = null,
    val category: String = FraudReportCategory.SCAM.apiValue,
    val description: String
)

@Serializable
data class FraudReportResponse(
    val id: Long,
    @SerialName("reported_account_id") val reportedAccountId: Long,
    @SerialName("reported_account_number") val reportedAccountNumber: String? = null,
    @SerialName("reported_owner_name") val reportedOwnerName: String? = null,
    @SerialName("transaction_id") val transactionId: Long? = null,
    @SerialName("transaction_end_to_end_id") val transactionEndToEndId: String? = null,
    val category: String = "scam",
    val description: String = "",
    val status: String = "pending",
    @SerialName("resolution_note") val resolutionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class SignUpRequest(
    val name: String,
    val email: String,
    @SerialName("doc_id") val docId: String,
    val phone: String,
    val password: String
)

@Serializable
data class SignUpBody(val user: SignUpRequest)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String
)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_at") val expiresAt: String? = null,
    val user: UserResponse
)

@Serializable
data class PixKeyResponse(
    val id: Long,
    @SerialName("key_type") val keyType: String,
    @SerialName("key_value") val keyValue: String,
    val status: String = "active"
)

@Serializable
data class PixKeyCreateRequest(
    @SerialName("key_type") val keyType: String,
    @SerialName("key_value") val keyValue: String? = null
)

@Serializable
data class PixKeyCreateBody(@SerialName("pix_key") val pixKey: PixKeyCreateRequest)

@Serializable
data class PixKeyReassociateRequest(@SerialName("account_id") val accountId: Long)

@Serializable
data class PixKeyLookupResponse(
    @SerialName("key_type") val keyType: String,
    @SerialName("key_value") val keyValue: String,
    @SerialName("account_id") val accountId: Long,
    @SerialName("account_number") val accountNumber: String,
    @SerialName("agency_number") val agencyNumber: String = "0001",
    @SerialName("recipient_name") val recipientName: String
)

@Serializable
data class TransferRequest(
    @SerialName("source_account_id") val sourceAccountId: Long,
    @SerialName("pix_key") val pixKey: String,
    /** Decimal string with at most two fraction digits, e.g. "10.50". */
    val amount: String,
    val description: String? = null,
    val latitude: String? = null,
    val longitude: String? = null
)

@Serializable
data class TransferBody(val transfer: TransferRequest)

@Serializable
data class TransferParty(
    @SerialName("account_number") val accountNumber: String = "",
    @SerialName("user_name") val userName: String = ""
)

@Serializable
data class TransferReceipt(
    val id: Long,
    @SerialName("end_to_end_id") val endToEndId: String? = null,
    val amount: String,
    val status: String,
    val description: String? = null,
    val latitude: String? = null,
    val longitude: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val sender: TransferParty = TransferParty(),
    val receiver: TransferParty = TransferParty()
)

@Serializable
data class StatementEntry(
    val id: Long,
    val amount: String,
    @SerialName("operation_type") val operationType: String,
    val status: String,
    @SerialName("end_to_end_id") val endToEndId: String? = null,
    @SerialName("pix_key_used") val pixKeyUsed: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val counterparty: Counterparty = Counterparty(),
    val refund: RefundRequestInfo? = null
) {
    val isDebit: Boolean get() = operationType == "debit"
}

@Serializable
data class Counterparty(
    val name: String? = null,
    @SerialName("doc_id") val docId: String? = null,
    @SerialName("account_number") val accountNumber: String? = null
)

@Serializable
data class StatementResponse(val transactions: List<StatementEntry> = emptyList())

@Serializable
data class RefundRequest(val reason: String)

@Serializable
data class RefundResponse(
    @SerialName("refund_request") val refundRequest: RefundRequestInfo? = null,
    val transaction: TransferReceipt? = null,
    val message: String? = null
)

@Serializable
data class RefundRequestInfo(
    val id: Long = 0L,
    @SerialName("transaction_id") val transactionId: Long = 0L,
    val status: String = "pending",
    val category: String? = null,
    val reason: String? = null,
    @SerialName("decision_note") val decisionNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class ScheduledTransferResponse(
    val id: Long,
    @SerialName("account_id") val accountId: Long,
    @SerialName("destination_account_id") val destinationAccountId: Long,
    @SerialName("pix_key_used") val pixKeyUsed: String,
    val amount: String,
    val description: String? = null,
    @SerialName("scheduled_for") val scheduledFor: String,
    val status: String,
    @SerialName("failure_reason") val failureReason: String? = null,
    @SerialName("transaction_id") val transactionId: Long? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class ScheduledTransferCreateRequest(
    @SerialName("pix_key") val pixKey: String,
    val amount: String,
    val description: String? = null,
    @SerialName("scheduled_for") val scheduledFor: String
)

@Serializable
data class ScheduledTransferCreateBody(
    @SerialName("scheduled_transfer") val scheduledTransfer: ScheduledTransferCreateRequest
)


