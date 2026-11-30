module Pix
  class AccountStatementQuery
    STATUS_FILTERS = {
      "completed" => "completed",
      "cancelled" => "cancelled",
      "pending" => "processing"
    }.freeze

    def self.call(account_id:, page: 1, per_page: 20, start_date: nil, end_date: nil, status: nil)
      new(account_id: account_id, page: page, per_page: per_page, start_date: start_date, end_date: end_date, status: status).call
    end

    def initialize(account_id:, page:, per_page:, start_date: nil, end_date: nil, status: nil)
      @account_id = account_id
      @page = parse_positive_integer(page, default: 1, name: "page")
      @per_page = parse_positive_integer(per_page, default: 20, name: "per_page")
      raise ArgumentError, "per_page must not exceed 100" if @per_page > 100
      @start_time = parse_date_boundary(start_date, beginning: true)
      @end_time = parse_date_boundary(end_date, beginning: false)
      @status = parse_status(status)

      if @start_time && @end_time && @start_time > @end_time
        raise ArgumentError, "start_date must be before or equal to end_date"
      end
    end

    def call
      # Busca transações onde a conta é origem ou destino (exceto tentativas rejeitadas para quem não enviou, ou todas quando filtrado)
      relation = Transaction.where(source_account_id: @account_id)
                            .or(Transaction.where(destination_account_id: @account_id))
                            .order(created_at: :desc)
      relation = relation.where("created_at >= ?", @start_time) if @start_time
      relation = relation.where("created_at <= ?", @end_time) if @end_time
      relation = if @status
                   relation.where(status: @status)
      else
                   relation.where.not(status: "failed")
      end

      total_count = relation.count
      total_pages = (total_count.to_f / @per_page).ceil
      total_pages = 1 if total_pages.zero?

      offset = (@page - 1) * @per_page
      transactions = relation.includes(
        { source_account: :user },
        { destination_account: :user },
        :latest_refund_request
      ).limit(@per_page).offset(offset)

      formatted_transactions = transactions.map do |tx|
        is_debit = tx.source_account_id.to_s == @account_id.to_s
        counterparty_account = is_debit ? tx.destination_account : tx.source_account
        counterparty_user = counterparty_account&.user
        latest_refund = tx.latest_refund_request

        effective_status = if tx.status == "refunded" || latest_refund&.status == "approved"
          "refunded"
        elsif latest_refund&.status == "rejected"
          "refund_rejected"
        elsif latest_refund&.status == "pending"
          "refund_pending"
        else
          tx.status
        end

        refund_data = if latest_refund
          {
            id: latest_refund.id,
            status: latest_refund.status,
            category: latest_refund.category,
            reason: latest_refund.reason,
            decision_note: latest_refund.decision_note,
            reviewed_at: latest_refund.reviewed_at,
            created_at: latest_refund.created_at
          }
        end

        {
          id: tx.id,
          amount: Money.format_cents(tx.amount_cents),
          operation_type: is_debit ? "debit" : "credit",
          status: effective_status,
          raw_status: tx.status,
          refund: refund_data,
          pix_key_used: tx.pix_key_used,
          end_to_end_id: tx.end_to_end_id,
          created_at: tx.created_at,
          counterparty: {
            name: counterparty_user&.name,
            doc_id: mask_doc_id(counterparty_user&.doc_id),
            account_number: counterparty_account&.account_number
          }
        }
      end

      {
        transactions: formatted_transactions,
        pagination: {
          current_page: @page,
          per_page: @per_page,
          total_count: total_count,
          total_pages: total_pages
        }
      }
    end

    private

    def parse_date_boundary(value, beginning:)
      return if value.blank?

      if value.match?(/\A\d{4}-\d{2}-\d{2}\z/)
        date = Date.iso8601(value)
        time = beginning ? date.in_time_zone.beginning_of_day : date.in_time_zone.end_of_day
        time.utc
      else
        raise ArgumentError unless value.match?(/(?:Z|[+-]\d{2}:\d{2})\z/)
        Time.iso8601(value).utc
      end
    rescue ArgumentError, Date::Error
      raise ArgumentError, "invalid date: #{value}"
    end

    def parse_positive_integer(value, default:, name:)
      return default if value.blank?
      raise ArgumentError, "#{name} must be a positive integer" unless value.to_s.match?(/\A[1-9]\d*\z/)

      value.to_i
    end

    def parse_status(value)
      return if value.blank?

      STATUS_FILTERS[value.to_s].tap do |status|
        raise ArgumentError, "invalid status: #{value}" unless status
      end
    end

    def mask_doc_id(doc_id)
      return nil if doc_id.blank?
      # Exemplo simples de máscara para CPF/Documento (ex: ***.123.456-**)
      cleaned = doc_id.to_s.gsub(/\D/, "")
      if cleaned.length == 11
        "***.#{cleaned[3..5]}.#{cleaned[6..8]}-**"
      else
        "***"
      end
    end
  end
end
