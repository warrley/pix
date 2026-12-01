module Api
  module V1
    module Admin
      class ReportsController < BaseController
        FORMATS = %w[json csv pdf].freeze

        def show
          format = params[:format].presence&.downcase || "json"
          unless FORMATS.include?(format)
            return render_error(
              "The requested response format is not supported",
              status: :not_acceptable,
              code: "request.not_acceptable"
            )
          end

          result = Reports::AdminSummaryQuery.call(
            start_date: params[:start_date],
            end_date: params[:end_date]
          )
          return render_error(result.error) unless result.success?

          report = result.data
          filename = "admin_report_#{report.dig(:period, :start_date)}_#{report.dig(:period, :end_date)}"

          case format
          when "csv"
            send_data Reports::AdminSummaryExport.csv(report),
              type: "text/csv; charset=utf-8",
              disposition: %(attachment; filename="#{filename}.csv")
          when "pdf"
            send_data Reports::AdminSummaryExport.pdf(report),
              type: "application/pdf",
              disposition: %(attachment; filename="#{filename}.pdf")
          else
            render_success(report)
          end
        end
      end
    end
  end
end
