require "test_helper"

class Api::V1::UsersTest < ActionDispatch::IntegrationTest
  setup do
    @operator = users(:one)
    @operator.update!(role: "operator")
    authenticate_requests_as(@operator)
  end

  test "POST /api/v1/users creates a user with valid data" do
    post api_v1_users_path, params: {
      user: {
        name: "John Doe",
        email: "john@example.com",
        doc_id: "52998224725",
        phone: "+5511999999999",
        password: "correct horse battery staple"
      }
    }, as: :json

    assert_response :created
    assert response.parsed_body.dig("data", "id").present?
    refute response.parsed_body.dig("data").key?("password_digest")
    refute response.parsed_body.dig("data").key?("doc_id")
    assert_nil response.parsed_body["error"]
  end

  test "POST /api/v1/users returns 400 when user param is missing" do
    post api_v1_users_path, params: {}, as: :json

    assert_response :bad_request
    assert_nil response.parsed_body["data"]
    assert response.parsed_body["error"].present?
  end

  test "POST /api/v1/users returns 422 with validation errors" do
    post api_v1_users_path, params: {
      user: {
        name: "",
        email: "invalid-email",
        doc_id: "123",
        phone: "999",
        password: "correct horse battery staple"
      }
    }, as: :json

    assert_response :unprocessable_content
    assert_nil response.parsed_body["data"]
    assert response.parsed_body["errors"].is_a?(Hash)
    assert response.parsed_body["errors"].key?("name")
  end

  test "POST /api/v1/users requires an initial password" do
    post api_v1_users_path, params: {
      user: { name: "No Password", email: "no-password@example.com", doc_id: "52998224725" }
    }, as: :json

    assert_response :unprocessable_content
    assert response.parsed_body["errors"].is_a?(Hash)
    assert response.parsed_body["errors"].key?("password")
  end

  test "GET /api/v1/users/:id returns the user when it exists" do
    user = users(:one)

    get api_v1_user_path(user), as: :json

    assert_response :ok
    assert_equal user.name, response.parsed_body.dig("data", "name")
    assert_nil response.parsed_body["error"]
  end

  test "GET /api/v1/users/:id returns 404 when the user does not exist" do
    get api_v1_user_path(id: 999999), as: :json

    assert_response :not_found
    assert_nil response.parsed_body["data"]
    assert_equal "Record not found", response.parsed_body["error"]
  end

  test "PUT /api/v1/users/:id updates a user with valid data" do
    user = users(:one)

    put api_v1_user_path(user), params: {
      user: {
        name: "Updated Name",
        email: "new@example.com",
        doc_id: user.doc_id,
        phone: "+5511888888888"
      }
    }, as: :json

    assert_response :ok
    assert_equal "Updated Name", response.parsed_body.dig("data", "name")
    assert_equal "Updated Name", user.reload.name
    assert_nil response.parsed_body["error"]
  end

  test "PUT /api/v1/users/:id returns 422 when validation fails" do
    user = users(:one)

    put api_v1_user_path(user), params: {
      user: {
        name: "",
        email: "invalid-email",
        doc_id: "123"
      }
    }, as: :json

    assert_response :unprocessable_content
    assert_nil response.parsed_body["data"]
    assert response.parsed_body["errors"].is_a?(Hash)
  end

  test "DELETE /api/v1/users/:id deletes an existing user" do
    user = users(:two)
    authenticate_requests_as(user)

    delete api_v1_user_path(user), as: :json

    assert_response :no_content
    assert_equal "", response.body
    assert_nil User.find_by(id: user.id)
  end

  test "DELETE /api/v1/users/:id returns 422 when user has dependent accounts" do
    user = users(:one)

    delete api_v1_user_path(user), as: :json

    assert_response :unprocessable_content
    assert_nil response.parsed_body["data"]
    assert response.parsed_body["errors"].key?("base")
  end

  test "PATCH /api/v1/users/:id/password updates password, revokes previous tokens, and rotates current token" do
    user = users(:two)
    user.update!(password: "current-secret-passphrase")
    old_token = ApiAccessToken.issue!(user: user).first
    other_device_token = ApiAccessToken.issue!(user: user).first

    patch password_api_v1_user_path(user),
      params: {
        current_password: "current-secret-passphrase",
        new_password: "brand-new-secret-passphrase",
        new_password_confirmation: "brand-new-secret-passphrase"
      },
      headers: { "Authorization" => "Bearer #{old_token}" },
      as: :json

    assert_response :ok
    assert_equal "no-store", response.headers["Cache-Control"]
    rotated_token = response.parsed_body.dig("data", "access_token")
    assert rotated_token.present?
    assert_not_equal old_token, rotated_token
    assert_nil ApiAccessToken.authenticate(old_token)
    assert_nil ApiAccessToken.authenticate(other_device_token)
    assert_not_nil ApiAccessToken.authenticate(rotated_token)
    assert user.reload.authenticate_password("brand-new-secret-passphrase")
  end

  test "PATCH /api/v1/users/:id/password rejects wrong current password" do
    user = users(:two)
    user.update!(password: "current-secret-passphrase")
    token = ApiAccessToken.issue!(user: user).first

    patch password_api_v1_user_path(user),
      params: {
        current_password: "wrong-passphrase-123",
        new_password: "brand-new-secret-passphrase",
        new_password_confirmation: "brand-new-secret-passphrase"
      },
      headers: { "Authorization" => "Bearer #{token}" },
      as: :json

    assert_response :unprocessable_content
    assert_equal "password.invalid_current", response.parsed_body["code"]
    assert_not_nil ApiAccessToken.authenticate(token)
  end

  test "PATCH /api/v1/users/:id/password rejects mismatched confirmation and unchanged password" do
    user = users(:two)
    user.update!(password: "current-secret-passphrase")
    token = ApiAccessToken.issue!(user: user).first

    patch password_api_v1_user_path(user),
      params: {
        current_password: "current-secret-passphrase",
        new_password: "brand-new-secret-passphrase",
        new_password_confirmation: "something-else-123456"
      },
      headers: { "Authorization" => "Bearer #{token}" },
      as: :json

    assert_response :unprocessable_content
    assert_equal "password.confirmation_mismatch", response.parsed_body["code"]

    patch password_api_v1_user_path(user),
      params: {
        current_password: "current-secret-passphrase",
        new_password: "current-secret-passphrase",
        new_password_confirmation: "current-secret-passphrase"
      },
      headers: { "Authorization" => "Bearer #{token}" },
      as: :json

    assert_response :unprocessable_content
    assert_equal "password.unchanged", response.parsed_body["code"]
  end

  test "PATCH /api/v1/users/:id ignores password changes on general profile update" do
    user = users(:two)
    user.update!(password: "current-secret-passphrase")
    token = ApiAccessToken.issue!(user: user).first

    patch api_v1_user_path(user),
      params: {
        user: {
          name: "Renamed User",
          password: "sneaky-new-passphrase"
        }
      },
      headers: { "Authorization" => "Bearer #{token}" },
      as: :json

    assert_response :ok
    assert_equal "Renamed User", user.reload.name
    assert user.authenticate_password("current-secret-passphrase")
    assert_not user.authenticate_password("sneaky-new-passphrase")
  end
end
