module Api
  module V1
    module Admin
      class AccountStatementsController < BaseController
        def show
          result = Reports::AccountPeriodService.call(
            account_id: params[:account_id],
            start_date: params[:start_date],
            end_date: params[:end_date],
            month: params[:month],
            year: params[:year]
          )

          return render_error(result.error) unless result.success?

          report = result.data
          filename = "statement_#{report[:account_number]}_#{report.dig(:period, :start_date)}_#{report.dig(:period, :end_date)}.pdf"
          send_data Reports::AccountStatementPdf.render(report),
            type: "application/pdf",
            disposition: %(attachment; filename="#{filename}")
        end
      end
    end
  end
end
