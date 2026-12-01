module Api
  module V1
    class AccountSecurityController < ApplicationController
      before_action :set_account
      before_action :authorize_operator!
      before_action -> { require_api_scope!("accounts:admin") }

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
          render_success(@account)
        else
          render_error(@account.errors.to_hash)
        end
      end

      # Legacy alias kept for backward compatibility (defaults category to "fraud").
      def block_fraud
        perform_block(category: "fraud")
      end

      # Legacy alias kept for backward compatibility.
      def unblock_fraud
        if @account.release_block
          Security::AuditLogger.record(event: "account_fraud_unblocked", actor: current_user, resource: @account, request: request)
          render_success(@account)
        else
          render_error(@account.errors.to_hash)
        end
      end

      private

      def perform_block(category:)
        if @account.closed?
          return render_error("Cannot block a closed account", status: :conflict, code: "account.closed")
        end

        reason = params[:reason].to_s.strip
        if reason.blank?
          return render_error("Reason is required", status: :unprocessable_entity)
        end

        if @account.apply_block(category: category, reason: reason)
          event = Account::FRAUD_BLOCK_CATEGORIES.include?(category) ? "account_fraud_blocked" : "account_blocked"
          Security::AuditLogger.record(event: event, actor: current_user, resource: @account, request: request)
          render_success(@account)
        else
          render_error(@account.errors.to_hash)
        end
      end

      def set_account
        @account = Account.find(params[:id])
      end
    end
  end
end
