require "prawn"

Prawn::Fonts::AFM.hide_m17n_warning = true

module Reports
  class AccountStatementPdf
    OPERATION_LABELS = {
      "debit" => "Débito",
      "credit" => "Crédito"
    }.freeze

    STATUS_LABELS = {
      "completed" => "Concluída",
      "processing" => "Em processamento",
      "failed" => "Falhou",
      "cancelled" => "Cancelada",
      "refunded" => "Estornada"
    }.freeze

    def self.render(report_data)
      new(report_data).render
    end

    def initialize(report_data)
      @report_data = report_data
    end

    def render
      document = Prawn::Document.new(page_size: "A4", page_layout: :landscape, margin: 36)
      document.fill_color "CC0028"
      document.text("EXTRATO DA CONTA PIX", size: 18, style: :bold)
      document.fill_color "161618"
      document.move_down 6
      document.text("Agência #{text(@report_data[:agency_number])}  |  Conta #{@report_data[:account_number]}", size: 10)
      document.text("Período: #{@report_data.dig(:period, :start_date)} a #{@report_data.dig(:period, :end_date)}", size: 10)
      document.move_down 12
      document.stroke_color "CC0028"
      document.stroke_horizontal_rule
      document.move_down 12
      document.text(
        [
          "Saldo inicial: #{money(@report_data[:opening_balance])}",
          "Créditos: #{money(@report_data[:total_inflows])}",
          "Débitos: #{money(@report_data[:total_outflows])}",
          "Saldo final: #{money(@report_data[:closing_balance])}"
        ].join("   |   "),
        size: 9,
        style: :bold
      )
      document.text("Movimentações: #{@report_data[:transactions_count]}", size: 9)
      document.move_down 14
      document.text("MOVIMENTAÇÕES", size: 11, style: :bold)
      document.move_down 6

      if @report_data[:transactions].empty?
        document.text("Nenhuma movimentação no período.", size: 9)
      else
        @report_data[:transactions].each do |transaction|
          document.start_new_page if document.cursor < 72
          draw_transaction(document, transaction)
        end
      end

      document.number_pages "Página <page> de <total>", at: [ document.bounds.right - 110, -18 ], width: 110, align: :right
      document.render
    end

    private

    def draw_transaction(document, transaction)
      counterparty = transaction.dig(:counterparty, :name).presence || "Não informado"
      document.stroke_color "D8D8DC"
      document.stroke_horizontal_rule
      document.move_down 5
      document.text(
        "#{date_time(transaction[:created_at])}  |  #{text(OPERATION_LABELS.fetch(transaction[:operation_type], transaction[:operation_type]))}  |  #{money(transaction[:amount])}",
        size: 9,
        style: :bold
      )
      document.text(
        "Contraparte: #{text(counterparty)}  |  Documento: #{text(transaction.dig(:counterparty, :doc_id).presence || "Não informado")}  |  Status: #{text(STATUS_LABELS.fetch(transaction[:status], transaction[:status]))}",
        size: 8
      )
      document.text("End-to-end: #{text(transaction[:end_to_end_id])}", size: 7) if transaction[:end_to_end_id].present?
      document.text("Descrição: #{text(transaction[:description])}", size: 8) if transaction[:description].present?
      document.move_down 8
    end

    def date_time(value)
      value.in_time_zone.strftime("%d/%m/%Y %H:%M")
    end

    def money(value)
      ActiveSupport::NumberHelper.number_to_currency(
        value,
        unit: "R$ ",
        delimiter: ".",
        separator: ",",
        format: "%u%n"
      )
    end

    def text(value)
      value.to_s.encode(Encoding::Windows_1252, invalid: :replace, undef: :replace, replace: "?").encode(Encoding::UTF_8)
    end
  end
end
