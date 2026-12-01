module Reports
  class AdminSummaryQuery
    Result = Struct.new(:success?, :data, :error, keyword_init: true)

    def self.call(...)
      new(...).call
    end

    def initialize(start_date: nil, end_date: nil)
      @start_date_param = start_date
      @end_date_param = end_date
    end

    def call
      period = resolve_period
      return Result.new(success?: false, data: nil, error: @period_error) unless period

      time_range = period[:start_time]..period[:end_time]
      previous_period = previous_period_for(period)
      previous_time_range = previous_period[:start_time]..previous_period[:end_time]
      transactions = Transaction.where(created_at: time_range)
      transaction_status_counts = transactions.group(:status).count
      completed_count = transaction_status_counts.fetch("completed", 0)
      failed_count = transaction_status_counts.fetch("failed", 0)
      total_moved_cents = transactions.where(status: "completed").sum(:amount_cents)
      finalized_count = completed_count + failed_count
      success_rate = finalized_count.positive? ? ((completed_count.to_f / finalized_count) * 100).round(1) : nil
      previous_transactions = Transaction.where(created_at: previous_time_range)
      previous_transaction_status_counts = previous_transactions.group(:status).count
      previous_completed_count = previous_transaction_status_counts.fetch("completed", 0)
      previous_failed_count = previous_transaction_status_counts.fetch("failed", 0)
      previous_finalized_count = previous_completed_count + previous_failed_count
      previous_success_rate = previous_finalized_count.positive? ? ((previous_completed_count.to_f / previous_finalized_count) * 100).round(1) : nil
      previous_total_moved_cents = previous_transactions.where(status: "completed").sum(:amount_cents)

      pix_key_status_counts = PixKey.group(:status).count
      refund_request_status_counts = RefundRequest.where(created_at: time_range).group(:status).count
      approved_refunds = RefundRequest.approved.where(reviewed_at: time_range)
      rejected_refunds = RefundRequest.rejected.where(reviewed_at: time_range)
      approved_refund_count = approved_refunds.count
      rejected_refund_count = rejected_refunds.count
      decided_refund_count = approved_refund_count + rejected_refund_count

      refunded_transactions = Transaction.refunded.where(refunded_at: time_range)
      previous_refunded_transactions = Transaction.refunded.where(refunded_at: previous_time_range)
      fraud_reports = FraudReport.where(created_at: time_range)
      previous_fraud_reports_count = FraudReport.where(created_at: previous_time_range).count
      refunded_cents = refunded_transactions.sum(:amount_cents)
      previous_refunded_cents = previous_refunded_transactions.sum(:amount_cents)
      open_fraud_reports = FraudReport.where(status: %w[pending under_review])
      open_refund_requests = RefundRequest.pending
      reviewed_fraud_reports = FraudReport.where(
        status: %w[resolved dismissed],
        reviewed_at: time_range
      ).where("reviewed_at >= created_at")
      reviewed_refund_requests = RefundRequest.where(
        status: %w[approved rejected],
        reviewed_at: time_range
      ).where("reviewed_at >= created_at")
      now = Time.current
      trend = transaction_trend(period, previous_period)
      current_comparison_success_rate = success_rate
      success_rate_difference = if current_comparison_success_rate && previous_success_rate
        (current_comparison_success_rate - previous_success_rate).round(1)
      end

      report = {
        period: {
          start_date: period[:start_date].iso8601,
          end_date: period[:end_date].iso8601
        },
        comparison: {
          period: {
            start_date: previous_period[:start_date].iso8601,
            end_date: previous_period[:end_date].iso8601
          },
          transactions: {
            total_moved_cents: comparison_metric(total_moved_cents, previous_total_moved_cents),
            completed_count: comparison_metric(completed_count, previous_completed_count),
            success_rate: {
              current: current_comparison_success_rate,
              previous: previous_success_rate,
              difference_percentage_points: success_rate_difference
            }
          },
          fraud: {
            created_in_period: comparison_metric(fraud_reports.count, previous_fraud_reports_count)
          },
          refunds: {
            refunded_cents: comparison_metric(refunded_cents, previous_refunded_cents)
          }
        },
        transactions: {
          total: transaction_status_counts.values.sum,
          status_counts: transaction_status_counts,
          completed_count: completed_count,
          failed_count: failed_count,
          total_moved_cents: total_moved_cents,
          average_ticket_cents: completed_count.positive? ? (total_moved_cents.to_f / completed_count).round : 0,
          success_rate: success_rate
        },
        trend: trend,
        users: {
          total: User.count,
          active: User.joins(:accounts).merge(Account.active).distinct.count,
          created_in_period: User.where(created_at: time_range).count
        },
        accounts: {
          total: Account.count,
          active: Account.active.count,
          closed: Account.closed.count,
          fraud_blocked: Account.where(fraud_blocked: true).count,
          fraud_blocks_in_period: AdminAuditLog.where(action: "account_fraud_blocked", created_at: time_range).count
        },
        pix_keys: {
          total: pix_key_status_counts.values.sum,
          active: pix_key_status_counts.fetch("active", 0),
          suspended: pix_key_status_counts.fetch("suspended", 0),
          cancelled: pix_key_status_counts.fetch("cancelled", 0),
          cancelled_in_period: PixKey.cancelled.where(updated_at: time_range).count,
          active_by_type: PixKey.active.group(:key_type).count
        },
        fraud: {
          created_in_period: fraud_reports.count,
          resolved_in_period: FraudReport.resolved.where(reviewed_at: time_range).count,
          dismissed_in_period: FraudReport.dismissed.where(reviewed_at: time_range).count,
          open: open_fraud_reports.count,
          open_over_24_hours: open_fraud_reports.where("created_at <= ?", now - 24.hours).count,
          open_over_72_hours: open_fraud_reports.where("created_at <= ?", now - 72.hours).count,
          median_resolution_hours: median_resolution_hours(reviewed_fraud_reports)
        },
        refunds: {
          requested_in_period: refund_request_status_counts.values.sum,
          approved_in_period: approved_refund_count,
          rejected_in_period: rejected_refund_count,
          approval_rate: decided_refund_count.positive? ? ((approved_refund_count.to_f / decided_refund_count) * 100).round(1) : nil,
          rejection_rate: decided_refund_count.positive? ? ((rejected_refund_count.to_f / decided_refund_count) * 100).round(1) : nil,
          pending: open_refund_requests.count,
          pending_over_24_hours: open_refund_requests.where("created_at <= ?", now - 24.hours).count,
          pending_over_72_hours: open_refund_requests.where("created_at <= ?", now - 72.hours).count,
          median_review_hours: median_resolution_hours(reviewed_refund_requests),
          refunded_count: refunded_transactions.count,
          refunded_cents: refunded_cents
        },
        latest_transactions: latest_transactions(transactions)
      }

      Result.new(success?: true, data: report, error: nil)
    end

    private

    def previous_period_for(period)
      duration_days = (period[:end_date] - period[:start_date]).to_i + 1
      end_date = period[:start_date] - 1
      start_date = end_date - duration_days + 1

      {
        start_date: start_date,
        end_date: end_date,
        start_time: start_date.in_time_zone.beginning_of_day,
        end_time: end_date.in_time_zone.end_of_day
      }
    end

    def comparison_metric(current, previous)
      difference = current - previous
      {
        current: current,
        previous: previous,
        difference: difference,
        change_percent: previous.zero? ? nil : ((difference.to_f / previous.abs) * 100).round(1)
      }
    end

    def transaction_trend(period, previous_period)
      duration_days = (period[:end_date] - period[:start_date]).to_i + 1
      granularity = duration_days <= 31 ? "day" : "week"
      bucket_days = granularity == "day" ? 1 : 7
      bucket_count = (duration_days.to_f / bucket_days).ceil
      current_metrics = transaction_trend_metrics(period, bucket_days)
      previous_metrics = transaction_trend_metrics(previous_period, bucket_days)

      {
        granularity: granularity,
        buckets: bucket_count.times.map do |index|
          current_start = period[:start_date] + (index * bucket_days)
          current_end = [ current_start + bucket_days - 1, period[:end_date] ].min
          previous_start = previous_period[:start_date] + (index * bucket_days)
          previous_end = [ previous_start + bucket_days - 1, previous_period[:end_date] ].min
          current = current_metrics.fetch(index, {})
          previous = previous_metrics.fetch(index, {})

          {
            start_date: current_start.iso8601,
            end_date: current_end.iso8601,
            amount_cents: current.fetch(:amount_cents, 0),
            completed_count: current.fetch(:completed_count, 0),
            comparison: {
              start_date: previous_start.iso8601,
              end_date: previous_end.iso8601,
              amount_cents: previous.fetch(:amount_cents, 0),
              completed_count: previous.fetch(:completed_count, 0)
            }
          }
        end
      }
    end

    def transaction_trend_metrics(period, bucket_days)
      connection = ActiveRecord::Base.connection
      timezone = connection.quote(Time.zone.tzinfo.name)
      start_date = connection.quote(period[:start_date])
      local_date = "(created_at AT TIME ZONE 'UTC' AT TIME ZONE #{timezone})::date"
      day_offset = "(#{local_date} - DATE #{start_date})"
      bucket_index = if bucket_days == 1
        day_offset
      else
        "FLOOR(#{day_offset} / #{bucket_days}.0)::integer"
      end

      Transaction.completed.where(created_at: period[:start_time]..period[:end_time])
        .group(Arel.sql(bucket_index))
        .pluck(Arel.sql("#{bucket_index}, SUM(amount_cents), COUNT(*)"))
        .each_with_object({}) do |(index, amount_cents, count), result|
          result[index.to_i] = { amount_cents: amount_cents.to_i, completed_count: count.to_i }
        end
    end

    def median_resolution_hours(relation)
      seconds = relation.pick(
        Arel.sql("PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY EXTRACT(EPOCH FROM (reviewed_at - created_at)))")
      )
      seconds ? (seconds.to_f / 3600).round(1) : nil
    end

    def resolve_period
      today = Date.current
      start_date = parse_date(@start_date_param) || today.beginning_of_month
      return if @period_error

      end_date = parse_date(@end_date_param) || today
      return if @period_error

      if start_date > end_date
        @period_error = Pix::DomainError.new(
          code: "period.invalid_range",
          message: "start_date cannot be after end_date",
          http_status: :bad_request
        )
        return
      end

      {
        start_date: start_date,
        end_date: end_date,
        start_time: start_date.in_time_zone.beginning_of_day,
        end_time: end_date.in_time_zone.end_of_day
      }
    end

    def parse_date(value)
      return if value.blank?
      raise ArgumentError unless value.to_s.match?(/\A\d{4}-\d{2}-\d{2}\z/)

      Date.iso8601(value.to_s)
    rescue ArgumentError
      @period_error = Pix::DomainError.new(
        code: "period.invalid",
        message: "Dates must use the YYYY-MM-DD format",
        http_status: :bad_request
      )
      nil
    end

    def latest_transactions(relation)
      relation.includes({ source_account: :user }, { destination_account: :user }, :latest_refund_request)
        .order(created_at: :desc)
        .limit(10)
        .map do |transaction|
          {
            id: transaction.id,
            end_to_end_id: transaction.end_to_end_id,
            amount_cents: transaction.amount_cents,
            status: transaction.effective_admin_status,
            created_at: transaction.created_at.iso8601,
            source_name: transaction.source_account.user.name,
            destination_name: transaction.destination_account.user.name
          }
        end
    end
  end
end
