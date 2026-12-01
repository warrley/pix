require "test_helper"

class Api::V1::AccountSecurityTest < ActionDispatch::IntegrationTest
  setup do
    @account = accounts(:one)
    @operator = users(:one)
    @operator.update!(role: "operator")
    authenticate_requests_as(@operator)
  end

  test "PATCH /api/v1/accounts/:id/block_fraud updates account status and reason" do
    patch block_fraud_api_v1_account_path(@account), params: { reason: "Suspected phishing attack" }, as: :json

    assert_response :ok
    assert_nil response.parsed_body["error"]
    assert response.parsed_body.dig("data", "fraud_blocked")
    assert_equal "Suspected phishing attack", response.parsed_body.dig("data", "fraud_block_reason")

    @account.reload
    assert @account.fraud_blocked
    assert_equal "Suspected phishing attack", @account.fraud_block_reason
    assert_not_nil @account.fraud_blocked_at
  end

  test "PATCH /api/v1/accounts/:id/block_fraud returns 422 when reason is missing" do
    patch block_fraud_api_v1_account_path(@account), params: {}, as: :json

    assert_response :unprocessable_entity
    assert_equal "Reason is required", response.parsed_body["error"]

    @account.reload
    assert_not @account.fraud_blocked
  end

  test "PATCH /api/v1/accounts/:id/unblock_fraud restores account to unblocked state" do
    @account.update!(fraud_blocked: true, fraud_blocked_at: Time.current, fraud_block_reason: "Investigating")

    patch unblock_fraud_api_v1_account_path(@account), as: :json

    assert_response :ok
    assert_nil response.parsed_body["error"]
    assert_equal false, response.parsed_body.dig("data", "fraud_blocked")
    assert_nil response.parsed_body.dig("data", "fraud_block_reason")

    @account.reload
    assert_not @account.fraud_blocked
    assert_nil @account.fraud_blocked_at
    assert_nil @account.fraud_block_reason
  end

  test "PATCH /api/v1/accounts/:id/block_fraud returns 404 when account does not exist" do
    patch block_fraud_api_v1_account_path(id: 999999), params: { reason: "Test" }, as: :json

    assert_response :not_found
    assert_equal "Record not found", response.parsed_body["error"]
  end

  test "PATCH /api/v1/accounts/:id/unblock_fraud returns 404 when account does not exist" do
    patch unblock_fraud_api_v1_account_path(id: 999999), as: :json

    assert_response :not_found
    assert_equal "Record not found", response.parsed_body["error"]
  end

  test "PUT /api/v1/accounts/:id/block applies fraud block when category is fraud" do
    put block_api_v1_account_path(@account),
      params: { category: "fraud", reason: "Confirmed social engineering scam" },
      as: :json

    assert_response :ok
    data = response.parsed_body["data"]
    assert_equal true, data["fraud_blocked"]
    assert_equal "fraud", data["block_category"]
    assert_equal "Confirmed social engineering scam", data["block_reason"]

    @account.reload
    assert @account.fraud_blocked?
    assert_equal "fraud", @account.block_category
    assert_equal "Confirmed social engineering scam", @account.block_reason
    assert_not_nil @account.blocked_at
  end

  test "PUT /api/v1/accounts/:id/block applies precautionary block when category is judicial" do
    put block_api_v1_account_path(@account),
      params: { category: "judicial", reason: "BACEN judicial order #1234" },
      as: :json

    assert_response :ok
    data = response.parsed_body["data"]
    assert_equal "blocked", data["status"]
    assert_equal false, data["fraud_blocked"]
    assert_equal "judicial", data["block_category"]
    assert_equal "BACEN judicial order #1234", data["block_reason"]

    @account.reload
    assert @account.blocked?
    assert_not @account.fraud_blocked?
  end

  test "PUT /api/v1/accounts/:id/block rejects invalid category and closed accounts" do
    put block_api_v1_account_path(@account),
      params: { category: "unknown", reason: "Test" },
      as: :json
    assert_response :unprocessable_entity
    assert_equal "account.invalid_block_category", response.parsed_body["code"]

    @account.update!(status: "closed")
    put block_api_v1_account_path(@account),
      params: { category: "fraud", reason: "Test" },
      as: :json
    assert_response :conflict
    assert_equal "account.closed", response.parsed_body["code"]
  end

  test "DELETE /api/v1/accounts/:id/block removes both precautionary and fraud blocks" do
    @account.apply_block(category: "judicial", reason: "Court freeze")
    assert @account.reload.blocked?

    delete block_api_v1_account_path(@account), as: :json
    assert_response :ok
    assert_equal "active", response.parsed_body.dig("data", "status")
    assert_nil response.parsed_body.dig("data", "block_category")
    assert_nil response.parsed_body.dig("data", "block_reason")

    @account.reload
    assert @account.active?
    assert_not @account.any_block?
  end
end
