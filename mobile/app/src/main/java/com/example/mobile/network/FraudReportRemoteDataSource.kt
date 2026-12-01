package com.example.mobile.network

import com.example.mobile.model.ApiResponse
import com.example.mobile.model.FraudReportCreateRequest
import com.example.mobile.model.FraudReportResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody

interface FraudReportRemoteDataSource {
    suspend fun listReports(): Result<List<FraudReportResponse>>
    suspend fun createReport(request: FraudReportCreateRequest): Result<FraudReportResponse>
}

class KtorFraudReportRemoteDataSource(
    private val client: HttpClient
) : FraudReportRemoteDataSource {

    override suspend fun listReports(): Result<List<FraudReportResponse>> = executeApiRequest(
        notFound = { ApiException("Serviço de denúncias indisponível.") },
        request = { client.get("fraud_reports") },
        onSuccess = { Result.success(it.body<ApiResponse<List<FraudReportResponse>>>().data ?: emptyList()) }
    )

    override suspend fun createReport(request: FraudReportCreateRequest): Result<FraudReportResponse> =
        executeApiRequest(
            notFound = { ApiException("Conta ou chave Pix informada não foi encontrada.") },
            defaultUnprocessableMessage = "Não foi possível registrar a denúncia. Verifique os dados informados.",
            request = {
                client.post("fraud_reports") {
                    setBody(request)
                }
            },
            onSuccess = { it.unwrap("Erro ao registrar denúncia.") }
        )
}
