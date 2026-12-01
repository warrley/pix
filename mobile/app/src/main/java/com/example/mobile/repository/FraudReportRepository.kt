package com.example.mobile.repository

import com.example.mobile.model.FraudReportCreateRequest
import com.example.mobile.model.FraudReportResponse
import com.example.mobile.network.FraudReportRemoteDataSource

interface FraudReportRepository {
    suspend fun listReports(): Result<List<FraudReportResponse>>
    suspend fun reportByPixKey(pixKey: String, category: String, description: String): Result<FraudReportResponse>
    suspend fun reportByTransaction(transactionId: Long, category: String, description: String): Result<FraudReportResponse>
}

class DefaultFraudReportRepository(
    private val remote: FraudReportRemoteDataSource
) : FraudReportRepository {

    override suspend fun listReports(): Result<List<FraudReportResponse>> = remote.listReports()

    override suspend fun reportByPixKey(
        pixKey: String,
        category: String,
        description: String
    ): Result<FraudReportResponse> = remote.createReport(
        FraudReportCreateRequest(
            pixKey = pixKey.trim(),
            category = category,
            description = description.trim()
        )
    )

    override suspend fun reportByTransaction(
        transactionId: Long,
        category: String,
        description: String
    ): Result<FraudReportResponse> = remote.createReport(
        FraudReportCreateRequest(
            transactionId = transactionId,
            category = category,
            description = description.trim()
        )
    )
}
