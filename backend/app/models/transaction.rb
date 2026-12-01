class Transaction < ApplicationRecord
  enum :status, {
    processing: "processing",
    completed:  "completed",
    failed:     "failed",
    cancelled:  "cancelled",
    refunded:   "refunded"
  }, default: :processing, validate: true

  belongs_to :source_account, class_name: "Account"
  belongs_to :destination_account, class_name: "Account"
  has_many :transaction_events, dependent: :restrict_with_error
  has_many :refund_requests, foreign_key: :transaction_id, dependent: :nullify
  has_one :latest_refund_request, -> { order(created_at: :desc) }, class_name: "RefundRequest", foreign_key: :transaction_id

  validates :end_to_end_id, presence: true, uniqueness: true, length: { is: 32 }
  validates :pix_key_used, presence: true, length: { maximum: 77 }
  validates :amount, numericality: { greater_than: 0 }
  validates :description, length: { maximum: 140 }, allow_nil: true
  validates :failure_reason, length: { maximum: 255 }, allow_nil: true
  validate :prevent_self_transfer
  validate :validate_location

  def amount
    Pix::Money.decimal_from_cents(amount_cents)
  end

  def amount=(value)
    self.amount_cents = Pix::Money.cents_from_decimal(value)
  end

  def as_json(options = {})
    super(options).except("amount_cents").merge("amount" => Pix::Money.format_cents(amount_cents))
  end

  # Returns the transaction status enriched with its latest refund request state for admin views.
  def effective_admin_status
    refund_status = latest_refund_request&.status
    return "refunded" if status == "refunded" || refund_status == "approved"
    return "refund_rejected" if refund_status == "rejected"
    return "refund_pending" if refund_status == "pending"

    status
  end

  private

  def prevent_self_transfer
    if source_account_id.present? && source_account_id == destination_account_id
      errors.add(:destination_account_id, "cannot be the same as source account")
    end
  end

  def validate_location
    if latitude.present? != longitude.present?
      errors.add(:base, "latitude and longitude must be provided together")
      return
    end

    return if latitude.blank?

    errors.add(:latitude, "must be between -90 and 90") unless latitude.between?(-90, 90)
    errors.add(:longitude, "must be between -180 and 180") unless longitude.between?(-180, 180)
  end
end
