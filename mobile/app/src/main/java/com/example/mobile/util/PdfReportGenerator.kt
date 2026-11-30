package com.example.mobile.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.mobile.model.StatementEntry
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val COLOR_RUBANK_PRIMARY = -0x63fff8 // #9C0028 deep ruby
    private const val COLOR_RUBANK_DARK = -0x111112    // #1E1E1E
    private const val COLOR_GRAY_MUTED = -0x666667     // #999999
    private const val COLOR_GREEN = -0xd342d7          // #2CD329
    private const val COLOR_CORAL = -0x1af07           // #FE5059

    /**
     * Generates a professional single-page Pix receipt PDF.
     */
    fun generateReceiptPdf(
        context: Context,
        isDebit: Boolean,
        amountBrl: String,
        counterpartyName: String,
        counterpartyAccount: String? = null,
        myAccount: String? = null,
        e2eId: String? = null,
        timestamp: String? = null,
        status: String = "Concluída"
    ): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint().apply { isAntiAlias = true }

        // Top decorative bar
        paint.color = Color.parseColor("#9C0028")
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 12f, paint)

        // Header
        var y = 60f
        paint.color = Color.parseColor("#9C0028")
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("RuBank", 40f, y, paint)

        paint.color = Color.parseColor("#666666")
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Comprovante de Transferência Pix", 40f, y + 20f, paint)

        val dateStr = timestamp ?: SimpleDateFormat("dd/MM/yyyy - HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(Date())
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(dateStr, (PAGE_WIDTH - 40).toFloat(), y + 10f, paint)
        paint.textAlign = Paint.Align.LEFT

        // Divider
        y += 45f
        paint.color = Color.parseColor("#DDDDDD")
        paint.strokeWidth = 1f
        canvas.drawLine(40f, y, (PAGE_WIDTH - 40).toFloat(), y, paint)

        // Value Card Banner
        y += 25f
        paint.color = Color.parseColor("#F8F9FA")
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(40f, y, (PAGE_WIDTH - 40).toFloat(), y + 90f, 16f, 16f, paint)

        paint.color = Color.parseColor("#666666")
        paint.textSize = 13f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val operationTitle = if (isDebit) "Valor enviado" else "Valor recebido"
        canvas.drawText(operationTitle, 60f, y + 32f, paint)

        paint.color = if (isDebit) Color.parseColor("#1E1E1E") else Color.parseColor("#1B7F43")
        paint.textSize = 30f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(amountBrl, 60f, y + 68f, paint)

        // Status badge
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#1B7F43")
        paint.textSize = 13f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("✓ $status", (PAGE_WIDTH - 60).toFloat(), y + 55f, paint)
        paint.textAlign = Paint.Align.LEFT

        // Details Section
        y += 125f
        fun drawSectionRow(label: String, value: String) {
            paint.color = Color.parseColor("#777777")
            paint.textSize = 11f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(label.uppercase(Locale.ROOT), 40f, y, paint)

            y += 18f
            paint.color = Color.parseColor("#222222")
            paint.textSize = 14f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(value, 40f, y, paint)

            y += 12f
            paint.color = Color.parseColor("#EEEEEE")
            paint.strokeWidth = 1f
            canvas.drawLine(40f, y, (PAGE_WIDTH - 40).toFloat(), y, paint)
            y += 18f
        }

        val counterpartyLabel = if (isDebit) "Destinatário" else "Remetente"
        drawSectionRow(counterpartyLabel, counterpartyName)

        counterpartyAccount?.takeIf { it.isNotBlank() }?.let {
            drawSectionRow("Conta $counterpartyLabel", it)
        }

        myAccount?.takeIf { it.isNotBlank() }?.let {
            val myLabel = if (isDebit) "Conta de Origem" else "Conta de Destino"
            drawSectionRow(myLabel, it)
        }

        drawSectionRow("Instituição", "RuBank Instituição de Pagamento S.A.")

        val e2e = e2eId?.takeIf { it.isNotBlank() } ?: "E${System.currentTimeMillis()}RUBANK"
        drawSectionRow("ID da Transação (End-to-End)", e2e)

        // Footer
        val footerY = (PAGE_HEIGHT - 45).toFloat()
        paint.color = Color.parseColor("#AAAAAA")
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("RuBank Pix • Documento gerado eletronicamente para fins de comprovação bancária", PAGE_WIDTH / 2f, footerY, paint)

        document.finishPage(page)

        val outputFile = File(context.cacheDir, "comprovante_pix_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outputFile).use { out ->
            document.writeTo(out)
        }
        document.close()

        return outputFile
    }

    /**
     * Generates a complete Financial Statement (Extrato) report in PDF format.
     */
    fun generateStatementPdf(
        context: Context,
        accountNumber: String,
        balanceBrl: String,
        totalCreditsBrl: String,
        totalDebitsBrl: String,
        entries: List<StatementEntry>
    ): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint().apply { isAntiAlias = true }

        // Top decorative bar
        paint.color = Color.parseColor("#9C0028")
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 12f, paint)

        var y = 55f
        paint.color = Color.parseColor("#9C0028")
        paint.textSize = 22f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("RuBank • Extrato de Conta", 40f, y, paint)

        val genDate = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")).format(Date())
        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.parseColor("#777777")
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Emitido em $genDate", (PAGE_WIDTH - 40).toFloat(), y, paint)
        paint.textAlign = Paint.Align.LEFT

        y += 20f
        paint.color = Color.parseColor("#444444")
        paint.textSize = 12f
        canvas.drawText("Conta: $accountNumber  |  Saldo Atual: $balanceBrl", 40f, y, paint)

        y += 15f
        paint.color = Color.parseColor("#DDDDDD")
        canvas.drawLine(40f, y, (PAGE_WIDTH - 40).toFloat(), y, paint)

        // Summary cards
        y += 18f
        paint.color = Color.parseColor("#F8F9FA")
        canvas.drawRoundRect(40f, y, (PAGE_WIDTH - 40).toFloat(), y + 45f, 10f, 10f, paint)

        paint.color = Color.parseColor("#1B7F43")
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("Entradas: + $totalCreditsBrl", 55f, y + 28f, paint)

        paint.color = Color.parseColor("#C62828")
        canvas.drawText("Saídas: - $totalDebitsBrl", 300f, y + 28f, paint)

        // Transactions table header
        y += 75f
        paint.color = Color.parseColor("#EEEEEE")
        canvas.drawRect(40f, y - 18f, (PAGE_WIDTH - 40).toFloat(), y + 8f, paint)

        paint.color = Color.parseColor("#333333")
        paint.textSize = 11f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("DATA", 50f, y, paint)
        canvas.drawText("DESCRIÇÃO / CONTRA-PARTE", 140f, y, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("VALOR (R$)", (PAGE_WIDTH - 50).toFloat(), y, paint)
        paint.textAlign = Paint.Align.LEFT

        y += 20f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val maxRows = 24
        val displayEntries = entries.take(maxRows)

        for (entry in displayEntries) {
            paint.color = Color.parseColor("#555555")
            paint.textSize = 11f
            canvas.drawText(entry.displayDate, 50f, y, paint)

            val desc = entry.counterparty.name ?: if (entry.isDebit) "Pix Enviado" else "Pix Recebido"
            val trimmedDesc = if (desc.length > 30) desc.take(28) + "…" else desc
            paint.color = Color.parseColor("#222222")
            canvas.drawText(trimmedDesc, 140f, y, paint)

            paint.textAlign = Paint.Align.RIGHT
            paint.color = if (entry.isDebit) Color.parseColor("#C62828") else Color.parseColor("#1B7F43")
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val valText = (if (entry.isDebit) "- " else "+ ") + entry.amount.toBrl()
            canvas.drawText(valText, (PAGE_WIDTH - 50).toFloat(), y, paint)
            paint.textAlign = Paint.Align.LEFT
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

            y += 8f
            paint.color = Color.parseColor("#F4F4F4")
            canvas.drawLine(40f, y, (PAGE_WIDTH - 40).toFloat(), y, paint)
            y += 18f
        }

        if (entries.size > maxRows) {
            paint.color = Color.parseColor("#888888")
            paint.textSize = 10f
            canvas.drawText("(Exibindo as primeiras $maxRows de ${entries.size} movimentações)", 50f, y, paint)
        }

        // Footer
        val footerY = (PAGE_HEIGHT - 35).toFloat()
        paint.color = Color.parseColor("#999999")
        paint.textSize = 10f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("RuBank • Extrato bancário para simples conferência", PAGE_WIDTH / 2f, footerY, paint)

        document.finishPage(page)

        val outputFile = File(context.cacheDir, "extrato_rubank_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outputFile).use { out ->
            document.writeTo(out)
        }
        document.close()

        return outputFile
    }

    /**
     * Shares a PDF file with other apps via Intent.ACTION_SEND.
     */
    fun sharePdf(context: Context, file: File, subject: String = "Comprovante Pix - RuBank") {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(intent, "Compartilhar documento PDF"))
    }

    /**
     * Shares a formatted text summary via Intent.ACTION_SEND.
     */
    fun shareText(context: Context, text: String, title: String = "Compartilhar Comprovante") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
