require "test_helper"

class Api::V1::AdminReportsTest < ActionDispatch::IntegrationTest
  setup do
    @operator = users(:one)
    @operator.update!(role: "operator")
    @token = ApiAccessToken.issue!(user: @operator).first
    @headers = { "Authorization" => "Bearer #{@token}" }

    @customer = users(:two)
    @customer_account = Account.create!(user: @customer, balance: 500.0, status: "active")
    @range_start = Date.new(2001, 1, 1)
    @range_end = Date.new(2001, 1, 31)
    @event_time = Time.zone.local(2001, 1, 5, 12)
    @previous_event_time = Time.zone.local(2000, 12, 15, 12)
  end

  test "operator can view period metrics for transfers users keys fraud and refunds" do
    completed = create_transaction(status: :completed, amount: 100.0)
    create_transaction(status: :failed, amount: 50.0)
    create_transaction(status: :completed, amount: 50.0, created_at: @previous_event_time)
    create_period_data(completed)
    FraudReport.create!(
      reporter: @operator,
      reported_account: @customer_account,
      category: :suspicious_activity,
      description: "Denúncia do período anterior",
      status: :dismissed,
      created_at: @previous_event_time
    )

    get report_path, headers: @headers, as: :json

    assert_response :ok
    data = response.parsed_body.dig("data")
    assert_equal 2, data.dig("transactions", "total")
    assert_equal 1, data.dig("transactions", "completed_count")
    assert_equal 1, data.dig("transactions", "failed_count")
    assert_equal 10_000, data.dig("transactions", "total_moved_cents")
    assert_equal 50.0, data.dig("transactions", "success_rate")
    assert_equal 1, data.dig("users", "created_in_period")
    assert_equal 1, data.dig("pix_keys", "cancelled_in_period")
    assert_equal 1, data.dig("fraud", "created_in_period")
    assert_equal 1, data.dig("fraud", "resolved_in_period")
    assert_equal 24.0, data.dig("fraud", "median_resolution_hours")
    assert_equal 1, data.dig("accounts", "fraud_blocks_in_period")
    assert_equal 1, data.dig("refunds", "requested_in_period")
    assert_equal 1, data.dig("refunds", "approved_in_period")
    assert_equal 100.0, data.dig("refunds", "approval_rate")
    assert_equal 0.0, data.dig("refunds", "rejection_rate")
    assert_equal 24.0, data.dig("refunds", "median_review_hours")
    assert_equal User.joins(:accounts).merge(Account.active).distinct.count, data.dig("users", "active")
    assert_equal Account.closed.count, data.dig("accounts", "closed")
    assert_equal 2, data["latest_transactions"].length
    trend = data["trend"]
    assert_equal "day", trend["granularity"]
    assert_equal 31, trend["buckets"].length
    assert_equal 10_000, trend.dig("buckets", 4, "amount_cents")
    assert_equal 1, trend.dig("buckets", 4, "completed_count")
    assert_equal 5_000, trend.dig("buckets", 14, "comparison", "amount_cents")
    assert_equal 1, trend.dig("buckets", 14, "comparison", "completed_count")
    comparison = data["comparison"]
    assert_equal "2000-12-01", comparison.dig("period", "start_date")
    assert_equal "2000-12-31", comparison.dig("period", "end_date")
    assert_equal 10_000, comparison.dig("transactions", "total_moved_cents", "current")
    assert_equal 5_000, comparison.dig("transactions", "total_moved_cents", "previous")
    assert_equal 100.0, comparison.dig("transactions", "total_moved_cents", "change_percent")
    assert_equal 50.0, comparison.dig("transactions", "success_rate", "current")
    assert_equal 100.0, comparison.dig("transactions", "success_rate", "previous")
    assert_equal(-50.0, comparison.dig("transactions", "success_rate", "difference_percentage_points"))
    assert_equal 1, comparison.dig("fraud", "created_in_period", "previous")
    assert_equal 0.0, comparison.dig("fraud", "created_in_period", "change_percent")
  end

  test "long report periods group the trend by week and align the previous period" do
    create_transaction(status: :completed, amount: 125.0, created_at: Time.zone.local(2001, 2, 1, 0, 15))
    create_transaction(status: :completed, amount: 75.0, created_at: Time.zone.local(2000, 12, 18, 0, 15))

    get "/api/v1/admin/reports?start_date=2001-01-01&end_date=2001-02-15",
      headers: @headers,
      as: :json

    assert_response :ok
    data = response.parsed_body.dig("data")
    assert_equal 100.0, data.dig("transactions", "success_rate")
    assert_equal 100.0, data.dig("comparison", "transactions", "success_rate", "current")
    trend = data["trend"]
    assert_equal "week", trend["granularity"]
    assert_equal 7, trend["buckets"].length
    assert_equal "2001-02-12", trend.dig("buckets", 6, "start_date")
    assert_equal "2001-02-15", trend.dig("buckets", 6, "end_date")
    assert_equal 12_500, trend.dig("buckets", 4, "amount_cents")
    assert_equal 7_500, trend.dig("buckets", 4, "comparison", "amount_cents")
  end

  test "report backlog aging is a current snapshot independent of the selected period" do
    fraud_backlog = FraudReport.where(status: %w[pending under_review])
    refund_backlog = RefundRequest.pending
    fraud_over_24 = fraud_backlog.where("created_at <= ?", 24.hours.ago).count
    fraud_over_72 = fraud_backlog.where("created_at <= ?", 72.hours.ago).count
    refunds_over_24 = refund_backlog.where("created_at <= ?", 24.hours.ago).count
    refunds_over_72 = refund_backlog.where("created_at <= ?", 72.hours.ago).count

    [ 25, 73 ].each do |hours_ago|
      FraudReport.create!(
        reporter: @operator,
        reported_account: @customer_account,
        category: :suspicious_activity,
        description: "Denúncia pendente antiga",
        status: :pending,
        created_at: hours_ago.hours.ago
      )
      transaction = create_transaction(status: :completed, amount: 20.0)
      RefundRequest.create!(
        pix_transaction: transaction,
        requested_by: @customer,
        category: :fraud,
        reason: "Pedido pendente antigo",
        created_at: hours_ago.hours.ago
      )
    end

    get report_path, headers: @headers, as: :json

    assert_response :ok
    data = response.parsed_body.dig("data")
    assert_equal fraud_over_24 + 2, data.dig("fraud", "open_over_24_hours")
    assert_equal fraud_over_72 + 1, data.dig("fraud", "open_over_72_hours")
    assert_equal refunds_over_24 + 2, data.dig("refunds", "pending_over_24_hours")
    assert_equal refunds_over_72 + 1, data.dig("refunds", "pending_over_72_hours")
    assert_nil data.dig("fraud", "median_resolution_hours")
    assert_nil data.dig("refunds", "median_review_hours")
  end

  test "success rate is unavailable when there are no completed or failed transfers" do
    get "/api/v1/admin/reports?start_date=1900-01-01&end_date=1900-01-31",
      headers: @headers,
      as: :json

    assert_response :ok
    data = response.parsed_body.dig("data")
    assert_nil data.dig("transactions", "success_rate")
    assert_nil data.dig("comparison", "transactions", "success_rate", "current")
    assert_nil data.dig("comparison", "transactions", "success_rate", "previous")
  end

  test "comparison reports a missing baseline when the previous period has no activity" do
    create_transaction(status: :completed, amount: 25.0)

    get report_path, headers: @headers, as: :json

    assert_response :ok
    metric = response.parsed_body.dig(
      "data",
      "comparison",
      "transactions",
      "total_moved_cents"
    )
    assert_equal 0, metric["previous"]
    assert_equal 2_500, metric["difference"]
    assert_nil metric["change_percent"]
  end

  test "operator can export reports as CSV and PDF" do
    transaction = create_transaction(status: :completed, amount: 100.0)
    create_period_data(transaction)

    get "#{report_path}&format=csv", headers: @headers

    assert_response :ok
    assert_match(/text\/csv/, response.headers["Content-Type"])
    assert_includes response.body, "Relatório administrativo"
    assert_includes response.body, "Comparação com período anterior"
    assert_includes response.body, "Evolução das transferências concluídas"
    assert_includes response.body, "Denúncias em aberto há 24h ou mais"
    assert_includes response.body, "Taxa de sucesso"
    assert_includes response.body, "Sem base anterior"
    assert_includes response.body, transaction.end_to_end_id

    get "#{report_path}&format=pdf", headers: @headers

    assert_response :ok
    assert_equal "application/pdf", response.media_type
    assert_equal "%PDF-", response.body.byteslice(0, 5)
  end

  test "operator receives a validation error for invalid report dates" do
    get "/api/v1/admin/reports?start_date=2026-02-30&end_date=#{@range_end.iso8601}",
      headers: @headers,
      as: :json

    assert_response :bad_request
    assert_equal "period.invalid", response.parsed_body["code"]
  end

  test "latest transactions in reports reflect pending and rejected refund requests" do
    pending_tx = create_transaction(status: :completed, amount: 80.0, created_at: @event_time + 2.hours)
    rejected_tx = create_transaction(status: :completed, amount: 40.0, created_at: @event_time + 1.hour)

    RefundRequest.create!(
      pix_transaction: pending_tx,
      requested_by: @customer,
      category: :fraud,
      reason: "Estorno pendente",
      created_at: @event_time + 2.hours
    )
    rejected_request = RefundRequest.create!(
      pix_transaction: rejected_tx,
      requested_by: @customer,
      category: :fraud,
      reason: "Estorno recusado",
      created_at: @event_time + 1.hour
    )
    rejected_request.update!(status: :rejected, reviewed_by: @operator, reviewed_at: @event_time + 2.hours)

    get report_path, headers: @headers, as: :json

    assert_response :ok
    latest = response.parsed_body.dig("data", "latest_transactions")
    statuses_by_id = latest.index_by { |item| item["id"] }.transform_values { |item| item["status"] }
    assert_equal "refund_pending", statuses_by_id[pending_tx.id]
    assert_equal "refund_rejected", statuses_by_id[rejected_tx.id]

    get "#{report_path}&format=csv", headers: @headers
    assert_response :ok
    assert_includes response.body, "Estorno pendente"
    assert_includes response.body, "Estorno recusado"
  end

  private

  def report_path
    "/api/v1/admin/reports?start_date=#{@range_start.iso8601}&end_date=#{@range_end.iso8601}"
  end

  def create_transaction(status:, amount:, created_at: @event_time)
    Transaction.create!(
      amount: amount,
      source_account: accounts(:one),
      destination_account: @customer_account,
      end_to_end_id: SecureRandom.hex(16),
      pix_key_used: @customer.email,
      description: "Relatório administrativo",
      status: status,
      created_at: created_at
    )
  end

  def create_period_data(transaction)
    user = User.new(
      name: "Usuário no período",
      email: "report-period-#{SecureRandom.hex(4)}@example.com",
      doc_id: SecureRandom.hex(5)
    )
    user.created_at = @event_time
    user.save!(validate: false)

    PixKey.create!(
      account: @customer_account,
      key_type: :email,
      key_value: "cancelled-#{SecureRandom.hex(4)}@example.com",
      status: :cancelled,
      created_at: @event_time,
      updated_at: @event_time
    )
    FraudReport.create!(
      reporter: @operator,
      reported_account: @customer_account,
      category: :suspicious_activity,
      description: "Atividade suspeita reportada",
      status: :resolved,
      reviewed_by: @operator,
      created_at: @event_time,
      reviewed_at: @event_time + 1.day
    )
    AdminAuditLog.create!(
      operator: @operator,
      action: "account_fraud_blocked",
      target_type: "Account",
      target_id: @customer_account.id,
      created_at: @event_time
    )
    request = RefundRequest.create!(
      pix_transaction: transaction,
      requested_by: @customer,
      category: :fraud,
      reason: "Solicitação de estorno para relatório",
      created_at: @event_time
    )
    request.update!(status: :approved, reviewed_by: @operator, reviewed_at: @event_time + 1.day)
  end
end
