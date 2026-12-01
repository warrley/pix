require "csv"
require "prawn"
require "time"

Prawn::Fonts::AFM.hide_m17n_warning = true

module Reports
  class AdminSummaryExport
    TRANSACTION_STATUS_LABELS = {
      "completed" => "Concluídas",
      "processing" => "Em processamento",
      "failed" => "Falhas",
      "cancelled" => "Canceladas",
      "refund_pending" => "Estorno pendente",
      "refund_rejected" => "Estorno recusado",
      "refunded" => "Estornadas"
    }.freeze

    def self.csv(report)
      new(report).csv
    end

    def self.pdf(report)
      new(report).pdf
    end

    def initialize(report)
      @report = report
    end

    def csv
      content = CSV.generate do |document|
        csv_row(document, "Relatório administrativo")
        csv_row(document, "Período", @report.dig(:period, :start_date), @report.dig(:period, :end_date))
        csv_row(
          document,
          "Período anterior equivalente",
          @report.dig(:comparison, :period, :start_date),
          @report.dig(:comparison, :period, :end_date)
        )
        csv_row(document)
        csv_row(document, "Comparação com período anterior")
        csv_row(document, "Indicador", "Atual", "Período anterior", "Variação")
        csv_comparison_row(document, "Valor movimentado", @report.dig(:comparison, :transactions, :total_moved_cents)) { |value| currency(value) }
        csv_comparison_row(document, "Pix concluídos", @report.dig(:comparison, :transactions, :completed_count))
        success_comparison = @report.dig(:comparison, :transactions, :success_rate)
        csv_row(
          document,
          "Taxa de sucesso",
          optional_percentage(success_comparison[:current], "Sem dados no período"),
          optional_percentage(success_comparison[:previous], "Sem dados no período"),
          percentage_point_delta(success_comparison)
        )
        csv_comparison_row(document, "Denúncias recebidas", @report.dig(:comparison, :fraud, :created_in_period))
        csv_comparison_row(document, "Valor devolvido", @report.dig(:comparison, :refunds, :refunded_cents)) { |value| currency(value) }
        csv_row(document)
        csv_row(document, "Movimentações")
        csv_row(document, "Valor movimentado", currency(@report.dig(:transactions, :total_moved_cents)))
        csv_row(document, "Transações no período", @report.dig(:transactions, :total))
        csv_row(document, "Concluídas", @report.dig(:transactions, :completed_count))
        csv_row(document, "Falhas", @report.dig(:transactions, :failed_count))
        csv_row(document, "Ticket médio", currency(@report.dig(:transactions, :average_ticket_cents)))
        csv_row(document, "Taxa de sucesso", optional_percentage(@report.dig(:transactions, :success_rate), "Sem dados no período"))
        csv_row(document, "Definição da taxa", "Concluídas ÷ (concluídas + falhas); canceladas, em processamento e estornadas são excluídas.")
        csv_row(document)
        csv_row(document, "Usuários e contas")
        csv_row(document, "Usuários cadastrados", @report.dig(:users, :total))
        csv_row(document, "Usuários com conta ativa", @report.dig(:users, :active))
        csv_row(document, "Novos usuários no período", @report.dig(:users, :created_in_period))
        csv_row(document, "Contas ativas", @report.dig(:accounts, :active))
        csv_row(document, "Contas encerradas", @report.dig(:accounts, :closed))
        csv_row(document, "Contas bloqueadas por fraude", @report.dig(:accounts, :fraud_blocked))
        csv_row(document, "Bloqueios antifraude no período", @report.dig(:accounts, :fraud_blocks_in_period))
        csv_row(document)
        csv_row(document, "Chaves Pix")
        csv_row(document, "Ativas", @report.dig(:pix_keys, :active))
        csv_row(document, "Suspensas", @report.dig(:pix_keys, :suspended))
        csv_row(document, "Canceladas", @report.dig(:pix_keys, :cancelled))
        csv_row(document, "Canceladas no período", @report.dig(:pix_keys, :cancelled_in_period))
        csv_row(document)
        csv_row(document, "Antifraude e estornos")
        csv_row(document, "Denúncias recebidas no período", @report.dig(:fraud, :created_in_period))
        csv_row(document, "Denúncias resolvidas no período", @report.dig(:fraud, :resolved_in_period))
        csv_row(document, "Denúncias arquivadas no período", @report.dig(:fraud, :dismissed_in_period))
        csv_row(document, "Denúncias pendentes ou em análise", @report.dig(:fraud, :open))
        csv_row(document, "Denúncias em aberto há 24h ou mais (fila atual)", @report.dig(:fraud, :open_over_24_hours))
        csv_row(document, "Denúncias em aberto há 72h ou mais (fila atual)", @report.dig(:fraud, :open_over_72_hours))
        csv_row(document, "Mediana até resolução (horas corridas)", duration_hours(@report.dig(:fraud, :median_resolution_hours)))
        csv_row(document, "Pedidos de estorno no período", @report.dig(:refunds, :requested_in_period))
        csv_row(document, "Estornos aprovados no período", @report.dig(:refunds, :approved_in_period))
        csv_row(document, "Estornos rejeitados no período", @report.dig(:refunds, :rejected_in_period))
        csv_row(document, "Taxa de aprovação", optional_percentage(@report.dig(:refunds, :approval_rate)))
        csv_row(document, "Taxa de rejeição", optional_percentage(@report.dig(:refunds, :rejection_rate)))
        csv_row(document, "Pedidos pendentes há 24h ou mais (fila atual)", @report.dig(:refunds, :pending_over_24_hours))
        csv_row(document, "Pedidos pendentes há 72h ou mais (fila atual)", @report.dig(:refunds, :pending_over_72_hours))
        csv_row(document, "Mediana até decisão (horas corridas)", duration_hours(@report.dig(:refunds, :median_review_hours)))
        csv_row(document, "Estornos realizados", @report.dig(:refunds, :refunded_count))
        csv_row(document, "Valor devolvido", currency(@report.dig(:refunds, :refunded_cents)))
        csv_row(document)
        csv_row(document, "Evolução das transferências concluídas (#{trend_granularity_label})")
        csv_row(document, "Período", "Valor atual", "Pix atuais", "Valor anterior", "Pix anteriores")
        @report.dig(:trend, :buckets).each do |bucket|
          csv_row(
            document,
            trend_period_label(bucket),
            currency(bucket[:amount_cents]),
            bucket[:completed_count],
            currency(bucket.dig(:comparison, :amount_cents)),
            bucket.dig(:comparison, :completed_count)
          )
        end
        csv_row(document)
        csv_row(document, "Últimas movimentações do período")
        csv_row(document, "ID", "Data", "Origem", "Destino", "Valor", "Status", "End-to-end")
        @report[:latest_transactions].each do |transaction|
          csv_row(
            document,
            transaction[:id],
            transaction[:created_at],
            transaction[:source_name],
            transaction[:destination_name],
            currency(transaction[:amount_cents]),
            status_label(transaction[:status]),
            transaction[:end_to_end_id]
          )
        end
      end

      "\uFEFF#{content}"
    end

    def pdf
      document = Prawn::Document.new(page_size: "A4", page_layout: :landscape, margin: 36)
      document.fill_color "CC0028"
      document.text("RELATÓRIO ADMINISTRATIVO", size: 18, style: :bold)
      document.fill_color "161618"
      document.move_down 6
      document.text("Período: #{@report.dig(:period, :start_date)} a #{@report.dig(:period, :end_date)}", size: 10)
      document.move_down 12
      document.stroke_color "CC0028"
      document.stroke_horizontal_rule

      draw_section(document, "Comparação com período anterior equivalente", [
        [
          "Período comparado",
          "#{@report.dig(:comparison, :period, :start_date)} a #{@report.dig(:comparison, :period, :end_date)}"
        ],
        [
          "Valor movimentado",
          comparison_summary(@report.dig(:comparison, :transactions, :total_moved_cents)) { |value| currency(value) }
        ],
        [
          "Pix concluídos",
          comparison_summary(@report.dig(:comparison, :transactions, :completed_count))
        ],
        [
          "Taxa de sucesso",
          success_rate_comparison_summary(@report.dig(:comparison, :transactions, :success_rate))
        ],
        [
          "Denúncias recebidas",
          comparison_summary(@report.dig(:comparison, :fraud, :created_in_period))
        ],
        [
          "Valor devolvido",
          comparison_summary(@report.dig(:comparison, :refunds, :refunded_cents)) { |value| currency(value) }
        ]
      ])
      draw_section(document, "Movimentações", [
        [ "Valor movimentado", currency(@report.dig(:transactions, :total_moved_cents)) ],
        [ "Transações no período", @report.dig(:transactions, :total) ],
        [ "Concluídas / falhas", "#{@report.dig(:transactions, :completed_count)} / #{@report.dig(:transactions, :failed_count)}" ],
        [ "Ticket médio", currency(@report.dig(:transactions, :average_ticket_cents)) ],
        [ "Taxa de sucesso", optional_percentage(@report.dig(:transactions, :success_rate), "Sem dados no período") ],
        [ "Definição da taxa", "Concluídas ÷ (concluídas + falhas); demais status são excluídos." ]
      ])
      draw_section(document, "Usuários e contas", [
        [ "Usuários cadastrados", @report.dig(:users, :total) ],
        [ "Usuários com conta ativa", @report.dig(:users, :active) ],
        [ "Novos usuários no período", @report.dig(:users, :created_in_period) ],
        [ "Contas ativas", @report.dig(:accounts, :active) ],
        [ "Contas encerradas", @report.dig(:accounts, :closed) ],
        [ "Contas bloqueadas por fraude", @report.dig(:accounts, :fraud_blocked) ],
        [ "Bloqueios antifraude no período", @report.dig(:accounts, :fraud_blocks_in_period) ]
      ])
      draw_section(document, "Chaves Pix", [
        [ "Ativas", @report.dig(:pix_keys, :active) ],
        [ "Suspensas", @report.dig(:pix_keys, :suspended) ],
        [ "Canceladas", @report.dig(:pix_keys, :cancelled) ],
        [ "Canceladas no período", @report.dig(:pix_keys, :cancelled_in_period) ]
      ])
      draw_section(document, "Antifraude e estornos", [
        [ "Denúncias recebidas / resolvidas", "#{@report.dig(:fraud, :created_in_period)} / #{@report.dig(:fraud, :resolved_in_period)}" ],
        [ "Denúncias pendentes ou em análise", @report.dig(:fraud, :open) ],
        [ "Denúncias em aberto há 24h ou mais (fila atual)", @report.dig(:fraud, :open_over_24_hours) ],
        [ "Denúncias em aberto há 72h ou mais (fila atual)", @report.dig(:fraud, :open_over_72_hours) ],
        [ "Mediana até resolução (horas corridas)", duration_hours(@report.dig(:fraud, :median_resolution_hours)) ],
        [ "Pedidos de estorno no período", @report.dig(:refunds, :requested_in_period) ],
        [ "Estornos aprovados / rejeitados", "#{@report.dig(:refunds, :approved_in_period)} / #{@report.dig(:refunds, :rejected_in_period)}" ],
        [ "Taxa de aprovação / rejeição", "#{optional_percentage(@report.dig(:refunds, :approval_rate))} / #{optional_percentage(@report.dig(:refunds, :rejection_rate))}" ],
        [ "Pedidos pendentes há 24h ou mais (fila atual)", @report.dig(:refunds, :pending_over_24_hours) ],
        [ "Pedidos pendentes há 72h ou mais (fila atual)", @report.dig(:refunds, :pending_over_72_hours) ],
        [ "Mediana até decisão (horas corridas)", duration_hours(@report.dig(:refunds, :median_review_hours)) ],
        [ "Valor devolvido", currency(@report.dig(:refunds, :refunded_cents)) ]
      ])

      trend_rows = @report.dig(:trend, :buckets).map do |bucket|
        current = "#{currency(bucket[:amount_cents])} / #{bucket[:completed_count]} Pix"
        previous = "#{currency(bucket.dig(:comparison, :amount_cents))} / #{bucket.dig(:comparison, :completed_count)} Pix"
        [ trend_period_label(bucket), "Atual: #{current} · anterior: #{previous}" ]
      end
      draw_section(document, "Evolução das transferências concluídas (#{trend_granularity_label})", trend_rows)

      document.move_down 14
      document.text("ÚLTIMAS MOVIMENTAÇÕES DO PERÍODO", size: 11, style: :bold)
      document.move_down 6
      if @report[:latest_transactions].empty?
        document.text("Nenhuma movimentação no período.", size: 9)
      else
        @report[:latest_transactions].each do |transaction|
          document.start_new_page if document.cursor < 60
          document.stroke_color "D8D8DC"
          document.stroke_horizontal_rule
          document.move_down 5
          document.text(
            "#{date_time(transaction[:created_at])}  |  #{currency(transaction[:amount_cents])}  |  #{text(status_label(transaction[:status]))}",
            size: 9,
            style: :bold
          )
          document.text(
            "#{text(transaction[:source_name])} -> #{text(transaction[:destination_name])}  |  End-to-end: #{text(transaction[:end_to_end_id])}",
            size: 8
          )
          document.move_down 6
        end
      end
      document.number_pages "Página <page> de <total>", at: [ document.bounds.right - 110, -18 ], width: 110, align: :right
      document.render
    end

    private

    def draw_section(document, title, rows)
      document.move_down 12
      document.text(text(title), size: 11, style: :bold)
      rows.each do |label, value|
        document.text("#{text(label)}: #{text(value)}", size: 9)
      end
    end

    def csv_row(document, *values)
      document << values.map do |value|
        cell = value.to_s
        cell.match?(/\A[\t\r=+\-@]/) ? "'#{cell}" : cell
      end
    end

    def csv_comparison_row(document, label, metric, &formatter)
      formatter ||= ->(value) { value }
      csv_row(
        document,
        label,
        formatter.call(metric[:current]),
        formatter.call(metric[:previous]),
        comparison_delta(metric)
      )
    end

    def comparison_summary(metric, &formatter)
      formatter ||= ->(value) { value }
      "#{formatter.call(metric[:current])} agora · #{formatter.call(metric[:previous])} no período anterior (#{comparison_delta(metric)})"
    end

    def comparison_delta(metric)
      return "Sem variação" if metric[:difference].zero?
      return "Sem base anterior" if metric[:previous].zero?

      direction = metric[:difference].positive? ? "Aumento de" : "Redução de"
      "#{direction} #{localized_percentage(metric[:change_percent].abs)}"
    end

    def localized_percentage(value)
      "#{localized_number(value)}%"
    end

    def localized_number(value)
      format("%.1f", value.to_f).sub(".", ",").sub(/,0\z/, "")
    end

    def optional_percentage(value, empty_label = "Sem decisões no período")
      value.nil? ? empty_label : localized_percentage(value)
    end

    def percentage_point_delta(metric)
      difference = metric[:difference_percentage_points]
      return "Sem base anterior" if metric[:previous].nil?
      return "Sem dados no período atual" if metric[:current].nil?
      return "Sem base anterior" if difference.nil?
      return "Sem variação" if difference.zero?

      "#{difference.positive? ? '+' : '-'}#{localized_number(difference.abs)} p.p."
    end

    def success_rate_comparison_summary(metric)
      "#{optional_percentage(metric[:current], 'Sem dados no período')} agora · #{optional_percentage(metric[:previous], 'Sem dados no período')} no período anterior (#{percentage_point_delta(metric)})"
    end

    def duration_hours(value)
      value.nil? ? "Sem decisões no período" : "#{localized_number(value)} h"
    end

    def trend_granularity_label
      @report.dig(:trend, :granularity) == "day" ? "diária" : "semanal"
    end

    def trend_period_label(bucket)
      start_date = Date.iso8601(bucket[:start_date]).strftime("%d/%m/%Y")
      end_date = Date.iso8601(bucket[:end_date]).strftime("%d/%m/%Y")
      start_date == end_date ? start_date : "#{start_date} a #{end_date}"
    end

    def currency(cents)
      ActiveSupport::NumberHelper.number_to_currency(
        cents.to_i / 100.0,
        unit: "R$ ",
        delimiter: ".",
        separator: ",",
        format: "%u%n"
      )
    end

    def status_label(status)
      TRANSACTION_STATUS_LABELS.fetch(status, status)
    end

    def date_time(value)
      Time.iso8601(value).in_time_zone.strftime("%d/%m/%Y %H:%M")
    end

    def text(value)
      value.to_s.encode(Encoding::Windows_1252, invalid: :replace, undef: :replace, replace: "?").encode(Encoding::UTF_8)
    end
  end
end
