# This file is auto-generated from the current state of the database. Instead
# of editing this file, please use the migrations feature of Active Record to
# incrementally modify your database, and then regenerate this schema definition.
#
# This file is the source Rails uses to define your schema when running `bin/rails
# db:schema:load`. When creating a new database, `bin/rails db:schema:load` tends to
# be faster and is potentially less error prone than running all of your
# migrations from scratch. Old migrations may fail to apply correctly if those
# migrations use external dependencies or application code.
#
# It's strongly recommended that you check this file into your version control system.

ActiveRecord::Schema[8.1].define(version: 2026_12_01_120000) do
  # These are extensions that must be enabled in order to support this database
  enable_extension "pg_catalog.plpgsql"

  create_table "accounts", force: :cascade do |t|
    t.string "account_number", limit: 20, null: false
    t.string "agency_number", limit: 10, default: "0001", null: false
    t.datetime "created_at", null: false
    t.string "fraud_block_reason", limit: 255
    t.boolean "fraud_blocked", default: false, null: false
    t.datetime "fraud_blocked_at"
    t.string "status", limit: 20, default: "active", null: false
    t.datetime "updated_at", null: false
    t.bigint "user_id", null: false
    t.bigint "balance_cents", default: 0, null: false
    t.decimal "daily_limit", precision: 14, scale: 2, default: "5000.0", null: false
    t.string "block_category", limit: 30
    t.string "block_reason", limit: 255
    t.datetime "blocked_at"
    t.index ["account_number"], name: "index_accounts_on_account_number", unique: true
    t.index ["fraud_blocked"], name: "index_accounts_on_fraud_blocked"
    t.index ["user_id"], name: "index_accounts_on_user_id"
    t.check_constraint "balance_cents >= 0", name: "accounts_balance_cents_non_negative"
    t.check_constraint "block_category IS NULL OR (block_category::text = ANY (ARRAY['fraud'::character varying::text, 'suspicious_activity'::character varying::text, 'judicial'::character varying::text, 'administrative'::character varying::text, 'other'::character varying::text]))", name: "accounts_block_category_valid"
    t.check_constraint "daily_limit >= 0::numeric", name: "accounts_daily_limit_non_negative"
    t.check_constraint "status::text = ANY (ARRAY['active'::character varying::text, 'blocked'::character varying::text, 'closed'::character varying::text])", name: "accounts_status_valid"
  end

  create_table "admin_audit_logs", force: :cascade do |t|
    t.bigint "operator_id", null: false
    t.string "action", limit: 80, null: false
    t.string "target_type", limit: 60, null: false
    t.bigint "target_id", null: false
    t.jsonb "details", default: {}, null: false
    t.string "ip_address", limit: 64
    t.datetime "created_at", null: false
    t.index ["created_at"], name: "index_admin_audit_logs_on_created_at"
    t.index ["operator_id"], name: "index_admin_audit_logs_on_operator_id"
    t.index ["target_type", "target_id"], name: "index_admin_audit_logs_on_target_type_and_target_id"
  end

  create_table "api_access_tokens", force: :cascade do |t|
    t.datetime "created_at", null: false
    t.datetime "expires_at", null: false
    t.datetime "last_used_at"
    t.datetime "revoked_at"
    t.string "scopes", default: [], null: false, array: true
    t.string "token_digest", null: false
    t.datetime "updated_at", null: false
    t.bigint "user_id", null: false
    t.index ["token_digest"], name: "index_api_access_tokens_on_token_digest", unique: true
    t.index ["user_id", "expires_at"], name: "index_api_access_tokens_on_user_id_and_expires_at"
    t.index ["user_id"], name: "index_api_access_tokens_on_user_id"
  end

  create_table "fraud_reports", force: :cascade do |t|
    t.bigint "reporter_id", null: false
    t.bigint "reported_account_id", null: false
    t.bigint "transaction_id"
    t.bigint "reviewed_by_id"
    t.string "status", limit: 20, default: "pending", null: false
    t.string "category", limit: 30, default: "scam", null: false
    t.string "description", limit: 500, null: false
    t.string "resolution_note", limit: 255
    t.datetime "reviewed_at"
    t.datetime "created_at", null: false
    t.datetime "updated_at", null: false
    t.index ["reported_account_id"], name: "index_fraud_reports_on_reported_account_id"
    t.index ["reporter_id"], name: "index_fraud_reports_on_reporter_id"
    t.index ["reviewed_by_id"], name: "index_fraud_reports_on_reviewed_by_id"
    t.index ["status"], name: "index_fraud_reports_on_status"
    t.index ["transaction_id"], name: "index_fraud_reports_on_transaction_id"
  end

  create_table "pix_keys", force: :cascade do |t|
    t.bigint "account_id", null: false
    t.datetime "created_at", null: false
    t.string "key_type", limit: 10, null: false
    t.string "key_value", limit: 77, null: false
    t.string "status", limit: 20, default: "active", null: false
    t.datetime "updated_at", null: false
    t.index ["account_id"], name: "index_pix_keys_on_account_id"
    t.index ["key_value"], name: "index_pix_keys_on_key_value_active", unique: true, where: "((status)::text = 'active'::text)"
    t.check_constraint "key_type::text = ANY (ARRAY['cpf'::character varying::text, 'cnpj'::character varying::text, 'email'::character varying::text, 'phone'::character varying::text, 'random'::character varying::text])", name: "pix_keys_key_type_valid"
    t.check_constraint "status::text = ANY (ARRAY['active'::character varying::text, 'suspended'::character varying::text, 'cancelled'::character varying::text])", name: "pix_keys_status_valid"
  end

  create_table "refund_requests", force: :cascade do |t|
    t.bigint "transaction_id", null: false
    t.bigint "requested_by_id", null: false
    t.bigint "reviewed_by_id"
    t.string "status", limit: 20, default: "pending", null: false
    t.string "category", limit: 30, default: "disagreement", null: false
    t.string "reason", limit: 255, null: false
    t.string "decision_note", limit: 255
    t.datetime "reviewed_at"
    t.datetime "created_at", null: false
    t.datetime "updated_at", null: false
    t.index ["requested_by_id"], name: "index_refund_requests_on_requested_by_id"
    t.index ["reviewed_by_id"], name: "index_refund_requests_on_reviewed_by_id"
    t.index ["status"], name: "index_refund_requests_on_status"
    t.index ["transaction_id", "status"], name: "index_refund_requests_on_transaction_id_and_status"
    t.index ["transaction_id"], name: "index_refund_requests_on_transaction_id"
  end

  create_table "scheduled_transfers", force: :cascade do |t|
    t.bigint "account_id", null: false
    t.bigint "destination_account_id", null: false
    t.string "pix_key_used", limit: 77, null: false
    t.bigint "amount_cents", null: false
    t.string "description", limit: 140
    t.date "scheduled_for", null: false
    t.string "status", limit: 20, default: "pending", null: false
    t.datetime "processing_started_at"
    t.string "failure_reason", limit: 255
    t.bigint "transaction_id"
    t.string "execution_key", limit: 32, null: false
    t.datetime "created_at", null: false
    t.datetime "updated_at", null: false
    t.index ["account_id", "scheduled_for", "id"], name: "index_scheduled_transfers_for_account_listing"
    t.index ["account_id"], name: "index_scheduled_transfers_on_account_id"
    t.index ["destination_account_id"], name: "index_scheduled_transfers_on_destination_account_id"
    t.index ["execution_key"], name: "index_scheduled_transfers_on_execution_key", unique: true
    t.index ["status", "scheduled_for"], name: "index_scheduled_transfers_for_processing"
    t.index ["transaction_id"], name: "index_scheduled_transfers_on_transaction_id", unique: true
    t.check_constraint "account_id <> destination_account_id", name: "scheduled_transfers_no_self_transfer"
    t.check_constraint "amount_cents > 0", name: "scheduled_transfers_amount_positive"
    t.check_constraint "status::text = ANY (ARRAY['pending'::character varying, 'processing'::character varying, 'executed'::character varying, 'cancelled'::character varying, 'failed'::character varying]::text[])", name: "scheduled_transfers_status_valid"
  end

  create_table "transaction_events", force: :cascade do |t|
    t.datetime "created_at", null: false
    t.string "current_status", limit: 20, null: false
    t.bigint "destination_account_id", null: false
    t.string "previous_status", limit: 20
    t.string "reason", limit: 255
    t.bigint "source_account_id", null: false
    t.bigint "transaction_id", null: false
    t.bigint "amount_cents", null: false
    t.decimal "latitude", precision: 10, scale: 8
    t.decimal "longitude", precision: 11, scale: 8
    t.index ["destination_account_id"], name: "index_transaction_events_on_destination_account_id"
    t.index ["source_account_id"], name: "index_transaction_events_on_source_account_id"
    t.index ["transaction_id"], name: "index_transaction_events_on_transaction_id"
    t.check_constraint "latitude IS NULL AND longitude IS NULL OR latitude IS NOT NULL AND longitude IS NOT NULL", name: "transaction_events_location_complete"
    t.check_constraint "latitude IS NULL OR latitude >= '-90'::integer::numeric AND latitude <= 90::numeric", name: "transaction_events_latitude_valid"
    t.check_constraint "longitude IS NULL OR longitude >= '-180'::integer::numeric AND longitude <= 180::numeric", name: "transaction_events_longitude_valid"
  end

  create_table "transactions", force: :cascade do |t|
    t.datetime "cancelled_at"
    t.datetime "created_at", null: false
    t.string "description", limit: 140
    t.bigint "destination_account_id", null: false
    t.string "end_to_end_id", limit: 32, null: false
    t.string "failure_reason", limit: 255
    t.string "pix_key_used", limit: 77, null: false
    t.bigint "source_account_id", null: false
    t.string "status", limit: 20, default: "processing", null: false
    t.datetime "updated_at", null: false
    t.bigint "amount_cents", null: false
    t.datetime "refunded_at"
    t.decimal "latitude", precision: 10, scale: 8
    t.decimal "longitude", precision: 11, scale: 8
    t.index ["destination_account_id", "created_at"], name: "index_transactions_on_destination_account_id_and_created_at"
    t.index ["destination_account_id"], name: "index_transactions_on_destination_account_id"
    t.index ["end_to_end_id"], name: "index_transactions_on_end_to_end_id", unique: true
    t.index ["source_account_id", "created_at"], name: "index_transactions_on_source_account_id_and_created_at"
    t.index ["source_account_id"], name: "index_transactions_on_source_account_id"
    t.check_constraint "amount_cents > 0", name: "transactions_amount_cents_positive"
    t.check_constraint "latitude IS NULL AND longitude IS NULL OR latitude IS NOT NULL AND longitude IS NOT NULL", name: "transactions_location_complete"
    t.check_constraint "latitude IS NULL OR latitude >= '-90'::integer::numeric AND latitude <= 90::numeric", name: "transactions_latitude_valid"
    t.check_constraint "longitude IS NULL OR longitude >= '-180'::integer::numeric AND longitude <= 180::numeric", name: "transactions_longitude_valid"
    t.check_constraint "source_account_id <> destination_account_id", name: "transactions_no_self_transfer"
    t.check_constraint "status::text = ANY (ARRAY['processing'::character varying, 'completed'::character varying, 'failed'::character varying, 'cancelled'::character varying, 'refunded'::character varying]::text[])", name: "transactions_status_valid"
  end

  create_table "users", force: :cascade do |t|
    t.datetime "created_at", null: false
    t.string "doc_id", limit: 14, null: false
    t.string "email", null: false
    t.string "name", null: false
    t.string "password_digest"
    t.string "phone", limit: 15
    t.string "role", default: "customer", null: false
    t.datetime "updated_at", null: false
    t.index "lower((email)::text)", name: "index_users_on_lower_email", unique: true
    t.index ["doc_id"], name: "index_users_on_doc_id", unique: true
    t.check_constraint "role::text = ANY (ARRAY['customer'::character varying::text, 'operator'::character varying::text])", name: "users_role_valid"
  end

  add_foreign_key "accounts", "users"
  add_foreign_key "admin_audit_logs", "users", column: "operator_id"
  add_foreign_key "api_access_tokens", "users", on_delete: :cascade
  add_foreign_key "fraud_reports", "accounts", column: "reported_account_id"
  add_foreign_key "fraud_reports", "transactions"
  add_foreign_key "fraud_reports", "users", column: "reporter_id"
  add_foreign_key "fraud_reports", "users", column: "reviewed_by_id"
  add_foreign_key "pix_keys", "accounts"
  add_foreign_key "refund_requests", "transactions"
  add_foreign_key "refund_requests", "users", column: "requested_by_id"
  add_foreign_key "refund_requests", "users", column: "reviewed_by_id"
  add_foreign_key "scheduled_transfers", "accounts", column: "destination_account_id", on_delete: :restrict
  add_foreign_key "scheduled_transfers", "accounts", on_delete: :restrict
  add_foreign_key "scheduled_transfers", "transactions", on_delete: :restrict
  add_foreign_key "transaction_events", "accounts", column: "destination_account_id", on_delete: :restrict
  add_foreign_key "transaction_events", "accounts", column: "source_account_id", on_delete: :restrict
  add_foreign_key "transaction_events", "transactions", on_delete: :restrict
  add_foreign_key "transactions", "accounts", column: "destination_account_id"
  add_foreign_key "transactions", "accounts", column: "source_account_id"
end
