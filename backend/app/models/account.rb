class Account < ApplicationRecord
  BLOCK_CATEGORIES = %w[fraud suspicious_activity judicial administrative other].freeze
  FRAUD_BLOCK_CATEGORIES = %w[fraud suspicious_activity].freeze

  attribute :agency_number, :string, default: "0001"

  enum :status, {
    active:  "active",
    blocked: "blocked",
    closed:  "closed"
  }, default: :active, validate: true

  belongs_to :user
  has_many :pix_keys, dependent: :restrict_with_error
  has_many :sent_transactions, class_name: "Transaction", foreign_key: :source_account_id, dependent: :restrict_with_error
  has_many :received_transactions, class_name: "Transaction", foreign_key: :destination_account_id, dependent: :restrict_with_error
  has_many :scheduled_transfers, dependent: :restrict_with_error

  before_validation :generate_account_number, on: :create

  validates :user, presence: true
  validates :account_number, presence: true, uniqueness: true
  validates :agency_number, presence: true, length: { maximum: 10 }
  validates :balance, numericality: { greater_than_or_equal_to: 0 }
  validates :daily_limit, numericality: { greater_than_or_equal_to: 0 }
  validates :block_category, inclusion: { in: BLOCK_CATEGORIES }, allow_nil: true
  validates :block_reason, length: { maximum: 255 }, allow_nil: true

  def any_block?
    fraud_blocked? || blocked?
  end

  def apply_block(category:, reason:)
    now = Time.current
    normalized_category = category.to_s
    attributes = {
      block_category: normalized_category,
      block_reason: reason,
      blocked_at: now
    }

    if FRAUD_BLOCK_CATEGORIES.include?(normalized_category)
      attributes.merge!(
        fraud_blocked: true,
        fraud_blocked_at: now,
        fraud_block_reason: reason
      )
      attributes[:status] = "active" if blocked?
    else
      attributes.merge!(
        status: "blocked",
        fraud_blocked: false,
        fraud_blocked_at: nil,
        fraud_block_reason: nil
      )
    end

    update(attributes)
  end

  def release_block
    attributes = {
      fraud_blocked: false,
      fraud_blocked_at: nil,
      fraud_block_reason: nil,
      block_category: nil,
      block_reason: nil,
      blocked_at: nil
    }
    attributes[:status] = "active" if blocked?
    update(attributes)
  end

  def balance
    Pix::Money.decimal_from_cents(balance_cents)
  end

  def balance=(value)
    self.balance_cents = Pix::Money.cents_from_decimal(value)
  end

  def as_json(options = {})
    super(options).except("balance_cents").merge(
      "balance" => Pix::Money.format_cents(balance_cents),
      "daily_limit" => Pix::Money.format_cents(Pix::DailyTransferLimit.limit_cents(account: self))
    )
  end

  private

  def generate_account_number
    return if account_number.present?

    loop do
      self.account_number = rand(100_000..999_999).to_s
      break unless Account.exists?(account_number: account_number)
    end
  end
end
