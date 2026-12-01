require "test_helper"

class Api::V1::FraudReportsTest < ActionDispatch::IntegrationTest
  setup do
    @reporter = users(:two)
    @reporter_account = Account.create!(user: @reporter, balance: 500.0, status: "active")
    @reported_user = users(:one)
    @reported_account = accounts(:one)
    @token = ApiAccessToken.issue!(user: @reporter).first
    @headers = { "Authorization" => "Bearer #{@token}" }
  end

  test "customer can submit a fraud report using a formatted CPF pix key and list their reports" do
    cpf = @reported_user.doc_id
    PixKey.find_or_create_by!(account: @reported_account, key_type: "cpf", key_value: cpf) do |k|
      k.status = "active"
    end
    formatted_cpf = "#{cpf[0..2]}.#{cpf[3..5]}.#{cpf[6..8]}-#{cpf[9..10]}"

    post "/api/v1/fraud_reports",
      params: {
        pix_key: formatted_cpf,
        category: "phishing",
        description: "Conta enviando links falsos pelo WhatsApp"
      },
      headers: @headers,
      as: :json

    assert_response :created
    data = response.parsed_body["data"]
    assert_equal @reported_account.id, data["reported_account_id"]
    assert_equal @reported_account.account_number, data["reported_account_number"]
    assert_equal @reported_user.name, data["reported_owner_name"]
    assert_equal "phishing", data["category"]
    assert_equal "pending", data["status"]

    get "/api/v1/fraud_reports", headers: @headers, as: :json
    assert_response :ok
    list = response.parsed_body["data"]
    assert_equal 1, list.length
    assert_equal data["id"], list.first["id"]
  end

  test "customer can submit a fraud report even after scammer cancels pix key" do
    PixKey.create!(
      account: @reported_account,
      key_type: "email",
      key_value: "golpe@example.com",
      status: "cancelled"
    )

    post "/api/v1/fraud_reports",
      params: {
        pix_key: "GOLPE@EXAMPLE.COM",
        category: "scam",
        description: "Recebeu o pagamento e excluiu a chave"
      },
      headers: @headers,
      as: :json

    assert_response :created
    assert_equal @reported_account.id, response.parsed_body.dig("data", "reported_account_id")
  end

  test "customer can report by transaction_id and duplicate open report returns 409" do
    tx = Transaction.create!(
      amount: 80.00,
      source_account: @reporter_account,
      destination_account: @reported_account,
      end_to_end_id: SecureRandom.hex(16),
      pix_key_used: "dest@example.com",
      status: :completed
    )

    post "/api/v1/fraud_reports",
      params: {
        transaction_id: tx.id,
        category: "scam",
        description: "Produto não entregue após pagamento Pix"
      },
      headers: @headers,
      as: :json

    assert_response :created
    data = response.parsed_body["data"]
    assert_equal @reported_account.id, data["reported_account_id"]
    assert_equal tx.id, data["transaction_id"]
    assert_equal tx.end_to_end_id, data["transaction_end_to_end_id"]

    post "/api/v1/fraud_reports",
      params: {
        transaction_id: tx.id,
        category: "scam",
        description: "Tentativa duplicada"
      },
      headers: @headers,
      as: :json

    assert_response :conflict
    assert_equal "fraud_report.duplicate", response.parsed_body["code"]
  end

  test "customer cannot report their own account" do
    post "/api/v1/fraud_reports",
      params: {
        reported_account_id: @reporter_account.id,
        category: "other",
        description: "Auto denúncia"
      },
      headers: @headers,
      as: :json

    assert_response :unprocessable_content
    assert_equal "fraud_report.invalid", response.parsed_body["code"]
  end
end
