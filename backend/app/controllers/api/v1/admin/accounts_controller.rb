module Api
  module V1
    module Admin
      class AccountsController < BaseController
        before_action :set_account

        def block
          category = params[:category].to_s.strip
          unless Account::BLOCK_CATEGORIES.include?(category)
            return render_error(
              "Category must be one of: #{Account::BLOCK_CATEGORIES.join(', ')}",
              status: :unprocessable_entity,
              code: "account.invalid_block_category"
            )
          end

          perform_block(category: category)
        end

        def unblock
          if @account.release_block
            Security::AuditLogger.record(event: "account_unblocked", actor: current_user, resource: @account, request: request)
            log_admin_action!(action: "account_unblocked", target: @account)
            render_success(serialize_account(@account))
          else
            render_error(@account.errors.full_messages.to_sentence, status: :unprocessable_entity)
          end
        end

        # Legacy alias kept for backward compatibility.
        def block_fraud
          perform_block(category: "fraud")
        end

        # Legacy alias kept for backward compatibility.
        def unblock_fraud
          if @account.release_block
            Security::AuditLogger.record(event: "account_fraud_unblocked", actor: current_user, resource: @account, request: request)
            log_admin_action!(action: "account_fraud_unblocked", target: @account)
            render_success(serialize_account(@account))
          else
            render_error(@account.errors.full_messages.to_sentence, status: :unprocessable_entity)
          end
        end

        def update_limit
          limit = params[:daily_limit]
          if limit.blank? || limit.to_d <= 0
            return render_error("daily_limit must be greater than zero", status: :unprocessable_entity)
          end

          old_limit = @account.daily_limit.to_s
          if @account.update(daily_limit: limit.to_d)
            log_admin_action!(
              action: "account_limit_updated",
              target: @account,
              details: { previous_limit: old_limit, new_limit: @account.daily_limit.to_s }
            )
            render_success(serialize_account(@account))
          else
            render_error(@account.errors.full_messages.to_sentence, status: :unprocessable_entity)
          end
        end

        def close
          unless @account.balance_cents.zero?
            return render_error("Cannot close account with existing balance", status: :conflict)
          end

          ActiveRecord::Base.transaction do
            @account.pix_keys.where.not(status: "cancelled").find_each(&:cancelled!)
            @account.update!(status: "closed")
          end

          Security::AuditLogger.record(event: "account_closed", actor: current_user, resource: @account, request: request)
          log_admin_action!(action: "account_closed", target: @account)
          render_success(serialize_account(@account))
        end

        def reopen
          if @account.update(status: "active")
            log_admin_action!(action: "account_reopened", target: @account)
            render_success(serialize_account(@account))
          else
            render_error(@account.errors.full_messages.to_sentence, status: :unprocessable_entity)
          end
        end

        private

        def perform_block(category:)
          if @account.closed?
            return render_error("Cannot block a closed account", status: :conflict, code: "account.closed")
          end

          reason = params[:reason].to_s.strip
          return render_error("Reason is required", status: :unprocessable_entity) if reason.blank?

          if @account.apply_block(category: category, reason: reason)
            event = Account::FRAUD_BLOCK_CATEGORIES.include?(category) ? "account_fraud_blocked" : "account_blocked"
            Security::AuditLogger.record(event: event, actor: current_user, resource: @account, request: request)
            log_admin_action!(action: event, target: @account, details: { category: category, reason: reason })
            render_success(serialize_account(@account))
          else
            render_error(@account.errors.full_messages.to_sentence, status: :unprocessable_entity)
          end
        end

        def set_account
          @account = Account.find(params[:id])
        end

        def serialize_account(account)
          {
            id: account.id,
            account_number: account.account_number,
            status: account.status,
            fraud_blocked: account.fraud_blocked,
            fraud_block_reason: account.fraud_block_reason,
            block_category: account.block_category,
            block_reason: account.block_reason,
            blocked_at: account.blocked_at&.iso8601,
            balance_cents: account.balance_cents,
            daily_limit: account.daily_limit.to_s
          }
        end
      end
    end
  end
end
