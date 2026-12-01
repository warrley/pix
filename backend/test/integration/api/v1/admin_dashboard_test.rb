require "test_helper"

class Api::V1::AdminDashboardTest < ActionDispatch::IntegrationTest
  setup do
    @operator = users(:one)
    @operator.update!(role: "operator")
    @token = ApiAccessToken.issue!(user: @operator).first
    @headers = { "Authorization" => "Bearer #{@token}" }

    @customer = users(:two)
    @customer_account = Account.create!(user: @customer, balance: 500.0, status: "active")
  end

  test "operator can load admin overview with queues and insights" do
    get "/api/v1/admin/overview", headers: @headers, as: :json

    assert_response :ok
    data = response.parsed_body["data"]
    assert data.key?("total_users")
    assert data.key?("total_moved_cents")
    assert data.key?("total_balance_cents")
    assert data.key?("average_ticket_cents")
    assert data.key?("success_rate")
    assert data.key?("pix_keys")
    assert data.key?("scheduled_transfers")
    assert data.key?("queues")
    assert data.key?("insights")
    assert data.key?("top_failure_reasons")
    assert data.key?("top_accounts")
  end

  test "operator can list users, transactions, and audit logs" do
    get "/api/v1/admin/users", headers: @headers, as: :json
    assert_response :ok
    assert response.parsed_body.dig("data", "items").is_a?(Array)

    get "/api/v1/admin/transactions", headers: @headers, as: :json
    assert_response :ok
    assert response.parsed_body.dig("data", "items").is_a?(Array)

    get "/api/v1/admin/audit_logs", headers: @headers, as: :json
    assert_response :ok
    assert response.parsed_body.dig("data", "items").is_a?(Array)
  end

  test "last user activity remains visible after logout" do
    raw_token, access_token = ApiAccessToken.issue!(user: @customer)
    last_activity = 2.minutes.ago.change(usec: 0)
    access_token.update!(last_used_at: last_activity)

    delete "/api/v1/auth/token",
      headers: { "Authorization" => "Bearer #{raw_token}" },
      as: :json
    assert_response :no_content

    get "/api/v1/admin/users?search=#{ERB::Util.url_encode(@customer.email)}",
      headers: @headers,
      as: :json

    assert_response :ok
    user_data = response.parsed_body.dig("data", "items").first
    assert_equal last_activity.iso8601, user_data["last_active_at"]
    assert_not user_data["online"]
  end

  test "operator can load complete transaction details" do
    source_account = accounts(:one)
    transaction = Transaction.create!(
      amount: 125.50,
      source_account: source_account,
      destination_account: @customer_account,
      end_to_end_id: SecureRandom.hex(16),
      pix_key_used: @customer.email,
      description: "Demonstração de transferência",
      status: :completed,
      latitude: -23.55,
      longitude: -46.63
    )
    TransactionEvent.create!(
      transaction_record: transaction,
      source_account: source_account,
      destination_account: @customer_account,
      amount: transaction.amount,
      previous_status: "processing",
      current_status: "completed",
      reason: "Transferência concluída"
    )
    RefundRequest.create!(
      pix_transaction: transaction,
      requested_by: @operator,
      category: "operational_error",
      reason: "Solicitação para teste"
    )
    FraudReport.create!(
      reporter: @customer,
      reported_account: source_account,
      pix_transaction: transaction,
      category: "suspicious_activity",
      description: "Denúncia vinculada para teste"
    )

    get "/api/v1/admin/transactions/#{transaction.id}", headers: @headers, as: :json

    assert_response :ok
    data = response.parsed_body.dig("data")
    assert_equal transaction.end_to_end_id, data["end_to_end_id"]
    assert_equal "Demonstração de transferência", data["description"]
    assert_equal @customer.email, data["pix_key_used"]
    assert_equal @operator.email, data.dig("source", "owner_email")
    assert_equal @customer.email, data.dig("destination", "owner_email")
    assert_equal 1, data["events"].length
    assert_equal 1, data["refund_requests"].length
    assert_equal 1, data["fraud_reports"].length
    assert_equal "-23.55", data["latitude"]
    assert_equal "-46.63", data["longitude"]
  end

  test "operator can download an account statement as PDF" do
    period = Date.current
    Transaction.create!(
      amount: 25.50,
      source_account: accounts(:one),
      destination_account: @customer_account,
      end_to_end_id: SecureRandom.hex(16),
      pix_key_used: @customer.email,
      description: "Transferência para teste",
      status: :completed,
      created_at: Time.current
    )

    get "/api/v1/admin/accounts/#{@customer_account.id}/reports/statement?month=#{period.month}&year=#{period.year}",
      headers: @headers.merge("Accept" => "application/json")

    assert_response :ok
    assert_equal "application/pdf", response.media_type
    assert_includes response.headers["Content-Disposition"], "attachment"
    assert_equal "%PDF-", response.body.byteslice(0, 5)
  end

  test "operator can manage user, revoke sessions, and manage accounts" do
    ApiAccessToken.issue!(user: @customer)

    get "/api/v1/admin/users/#{@customer.id}", headers: @headers, as: :json
    assert_response :ok
    assert_equal @customer.id, response.parsed_body.dig("data", "id")

    patch "/api/v1/admin/users/#{@customer.id}",
      params: { name: "Updated Customer" },
      headers: @headers,
      as: :json
    assert_response :ok
    assert_equal "Updated Customer", @customer.reload.name

    post "/api/v1/admin/users/#{@customer.id}/revoke_sessions", headers: @headers, as: :json
    assert_response :ok
    assert_equal 0, @customer.api_access_tokens.active.count

    put "/api/v1/admin/accounts/#{@customer_account.id}/block",
      params: { category: "fraud", reason: "Suspected fraud" },
      headers: @headers,
      as: :json
    assert_response :ok
    assert @customer_account.reload.fraud_blocked?

    delete "/api/v1/admin/accounts/#{@customer_account.id}/block",
      headers: @headers,
      as: :json
    assert_response :ok
    assert_not @customer_account.reload.fraud_blocked?

    put "/api/v1/admin/accounts/#{@customer_account.id}/block",
      params: { category: "administrative", reason: "KYC review pending" },
      headers: @headers,
      as: :json
    assert_response :ok
    assert_equal "blocked", @customer_account.reload.status
    assert_equal "administrative", @customer_account.block_category
    assert_equal "KYC review pending", @customer_account.block_reason

    delete "/api/v1/admin/accounts/#{@customer_account.id}/block",
      headers: @headers,
      as: :json
    assert_response :ok
    assert_equal "active", @customer_account.reload.status
    assert_nil @customer_account.block_category

    patch "/api/v1/admin/accounts/#{@customer_account.id}/limit",
      params: { daily_limit: "9500.00" },
      headers: @headers,
      as: :json
    assert_response :ok
    assert_equal 9500.0, @customer_account.reload.daily_limit.to_f
  end

  test "customer can submit fraud report and operator can resolve and block account" do
    customer_token = ApiAccessToken.issue!(user: @customer).first
    target_account = accounts(:one)

    post "/api/v1/fraud_reports",
      params: { reported_account_id: target_account.id, category: "scam", description: "Phishing attempt" },
      headers: { "Authorization" => "Bearer #{customer_token}" },
      as: :json
    assert_response :created
    report_id = response.parsed_body.dig("data", "id")

    get "/api/v1/admin/fraud_reports", headers: @headers, as: :json
    assert_response :ok
    assert response.parsed_body.dig("data", "items").any? { |r| r["id"] == report_id }

    patch "/api/v1/admin/fraud_reports/#{report_id}/resolve",
      params: { status: "resolved", resolution_note: "Confirmed scam account", block_account: true },
      headers: @headers,
      as: :json
    assert_response :ok
    assert_equal "resolved", response.parsed_body.dig("data", "status")
    assert target_account.reload.fraud_blocked?
  end

  test "operator can list, suspend, unblock, and cancel pix keys" do
    key = pix_keys(:default_email)

    get "/api/v1/admin/pix_keys", headers: @headers, as: :json
    assert_response :ok

    patch "/api/v1/admin/pix_keys/#{key.id}/suspend", headers: @headers, as: :json
    assert_response :ok
    assert_equal "suspended", key.reload.status

    patch "/api/v1/admin/pix_keys/#{key.id}/unblock", headers: @headers, as: :json
    assert_response :ok
    assert_equal "active", key.reload.status

    delete "/api/v1/admin/pix_keys/#{key.id}", headers: @headers, as: :json
    assert_response :ok
    assert_equal "cancelled", key.reload.status
  end

  test "customer cannot access admin dashboard endpoints" do
    token = ApiAccessToken.issue!(user: @customer).first
    headers = { "Authorization" => "Bearer #{token}" }

    get "/api/v1/admin/overview", headers: headers, as: :json
    assert_response :forbidden

    get "/api/v1/admin/refund_requests", headers: headers, as: :json
    assert_response :forbidden

    get "/api/v1/admin/fraud_reports", headers: headers, as: :json
    assert_response :forbidden
  end
end
