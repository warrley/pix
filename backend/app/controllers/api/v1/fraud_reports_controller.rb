module Api
  module V1
    class FraudReportsController < ApplicationController
      before_action -> { require_api_scope!("accounts:read") }

      def index
        reports = FraudReport.includes(:pix_transaction, reported_account: :user)
          .where(reporter: current_user)
          .order(created_at: :desc)
          .limit(50)
        render_success(reports.map { |report| serialize_report(report) })
      end

      def create
        transaction = resolve_user_transaction
        if report_params[:transaction_id].present? && transaction.nil?
          return render_error("Transaction not found", status: :not_found, code: "fraud_report.transaction_not_found")
        end

        if transaction && FraudReport.where(reporter: current_user, transaction_id: transaction.id, status: %w[pending under_review]).exists?
          return render_error("You already have an open report for this transaction", status: :conflict, code: "fraud_report.duplicate")
        end

        reported_account = resolve_reported_account(transaction)
        return render_error("Reported account not found", status: :not_found, code: "fraud_report.account_not_found") unless reported_account

        report = FraudReport.new(
          reporter: current_user,
          reported_account: reported_account,
          transaction_id: transaction&.id,
          category: report_params[:category].presence || "scam",
          description: report_params[:description].to_s.strip
        )

        if report.save
          Security::AuditLogger.record(event: "fraud_report_created", actor: current_user, resource: report, request: request)
          render_success(serialize_report(report), status: :created)
        else
          render_error(report.errors.full_messages.to_sentence, status: :unprocessable_content, code: "fraud_report.invalid")
        end
      end

      private

      def report_params
        nested = params[:fraud_report].is_a?(ActionController::Parameters) ? params[:fraud_report] : {}
        ActionController::Parameters.new(
          reported_account_id: nested[:reported_account_id].presence || params[:reported_account_id],
          pix_key: nested[:pix_key].presence || params[:pix_key],
          transaction_id: nested[:transaction_id].presence || params[:transaction_id],
          category: nested[:category].presence || params[:category],
          description: nested[:description].presence || params[:description]
        ).permit(:reported_account_id, :pix_key, :transaction_id, :category, :description)
      end

      def resolve_user_transaction
        return nil if report_params[:transaction_id].blank?

        tx = Transaction.includes(:source_account, :destination_account).find_by(id: report_params[:transaction_id])
        return nil unless tx && (tx.source_account.user_id == current_user.id || tx.destination_account.user_id == current_user.id)

        tx
      end

      def resolve_reported_account(transaction)
        if report_params[:reported_account_id].present?
          Account.find_by(id: report_params[:reported_account_id])
        elsif report_params[:pix_key].present?
          find_account_by_pix_key(report_params[:pix_key])
        elsif transaction
          transaction.source_account.user_id == current_user.id ? transaction.destination_account : transaction.source_account
        end
      end

      def find_account_by_pix_key(raw_key)
        cleaned = raw_key.to_s.strip
        return nil if cleaned.blank?

        candidates = [ cleaned.downcase, Pix::TransferService.normalize_key_value(cleaned) ]
        digits = cleaned.gsub(/\D/, "")
        if digits.length.between?(10, 11) && !cleaned.include?("@")
          candidates << "+55#{digits}"
        elsif digits.length.between?(12, 13) && digits.start_with?("55") && !cleaned.include?("@")
          candidates << "+#{digits}"
        end
        candidates = candidates.uniq

        pix_key = PixKey.active.find_by(key_value: candidates) ||
          PixKey.where(key_value: candidates).order(updated_at: :desc).first
        pix_key&.account
      end

      def serialize_report(report)
        account = report.reported_account
        {
          id: report.id,
          reported_account_id: report.reported_account_id,
          reported_account_number: account&.account_number,
          reported_owner_name: account&.user&.name,
          transaction_id: report.transaction_id,
          transaction_end_to_end_id: report.pix_transaction&.end_to_end_id,
          category: report.category,
          description: report.description,
          status: report.status,
          resolution_note: report.resolution_note,
          reviewed_at: report.reviewed_at&.iso8601,
          created_at: report.created_at.iso8601
        }
      end
    end
  end
end
