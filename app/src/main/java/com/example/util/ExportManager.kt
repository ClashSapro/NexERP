package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.model.BusinessSettings
import com.example.model.Expense
import com.example.model.Product
import com.example.model.Purchase
import com.example.model.SalesInvoice
import com.example.model.SalesPayment
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object ExportManager {

    fun buildInventoryCsv(products: List<Product>, currencySymbol: String): String {
        val sb = StringBuilder()
        sb.appendLine(
            listOf(
                "Product ID",
                "SKU",
                "Product Name",
                "Category",
                "Stock Qty",
                "Unit",
                "Reorder Level",
                "Stock Status",
                "Purchase Price ($currencySymbol)",
                "Selling Price ($currencySymbol)",
                "Margin %",
                "Cost Valuation ($currencySymbol)",
                "Retail Valuation ($currencySymbol)",
                "Last Updated"
            ).joinToString(",") { csvEscape(it) }
        )
        products.sortedBy { it.name.lowercase() }.forEach { p ->
            sb.appendLine(
                listOf(
                    p.id,
                    p.sku.ifBlank { "-" },
                    p.name,
                    p.categoryName,
                    p.stockQty.toString(),
                    p.unit.ifBlank { "pcs" },
                    p.reorderLevel.toString(),
                    p.stockStatus.label,
                    String.format(Locale.US, "%.2f", p.purchasePrice),
                    String.format(Locale.US, "%.2f", p.sellingPrice),
                    String.format(Locale.US, "%.1f", p.marginPercent),
                    String.format(Locale.US, "%.2f", p.stockValuationCost),
                    String.format(Locale.US, "%.2f", p.stockValuationRetail),
                    formatDateTime(p.lastStockUpdatedAt ?: p.updatedAt ?: p.createdAt)
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun buildFinancialReportCsv(
        invoices: List<SalesInvoice>,
        purchases: List<Purchase>,
        expenses: List<Expense>,
        products: List<Product>,
        currencySymbol: String
    ): String {
        val activeInvoices = invoices.filter { it.paymentStatus != "CANCELLED" }
        val salesCollected = activeInvoices.sumOf { it.amountPaid }
        val salesBilled = activeInvoices.sumOf { it.totalAmount }
        val purchasePayments = purchases.filter { it.status != "CANCELLED" }.sumOf { it.amountPaid }
        val expenseTotal = expenses.sumOf { it.amount }
        val netCashFlow = salesCollected - purchasePayments - expenseTotal
        val stockCost = products.sumOf { it.stockValuationCost }

        val sb = StringBuilder()
        sb.appendLine("NexERP Financial & Operations Report")
        sb.appendLine("Metric,Amount ($currencySymbol)")
        sb.appendLine("Total Sales Billed,${String.format(Locale.US, "%.2f", salesBilled)}")
        sb.appendLine("Total Sales Cash Collected,${String.format(Locale.US, "%.2f", salesCollected)}")
        sb.appendLine("Outstanding Receivables,${String.format(Locale.US, "%.2f", (salesBilled - salesCollected).coerceAtLeast(0.0))}")
        sb.appendLine("Total Purchase Payments,${String.format(Locale.US, "%.2f", purchasePayments)}")
        sb.appendLine("Total Operational Expenses,${String.format(Locale.US, "%.2f", expenseTotal)}")
        sb.appendLine("Net Cash Flow (Cash Basis),${String.format(Locale.US, "%.2f", netCashFlow)}")
        sb.appendLine("Inventory Cost Valuation,${String.format(Locale.US, "%.2f", stockCost)}")
        sb.appendLine()
        sb.appendLine("Type,Reference,Party,Date,Method,Status,Total ($currencySymbol),Paid ($currencySymbol)")

        invoices.forEach { inv ->
            sb.appendLine(
                listOf(
                    "SALE",
                    inv.invoiceNumber,
                    inv.customerName,
                    formatDate(inv.invoiceDate ?: inv.createdAt),
                    inv.resolvedPaymentMethod.label,
                    inv.resolvedStatus.label,
                    String.format(Locale.US, "%.2f", inv.totalAmount),
                    String.format(Locale.US, "%.2f", inv.amountPaid)
                ).joinToString(",") { csvEscape(it) }
            )
        }
        purchases.forEach { po ->
            sb.appendLine(
                listOf(
                    "PURCHASE",
                    po.purchaseNumber,
                    po.supplierName,
                    formatDate(po.purchaseDate ?: po.createdAt),
                    po.resolvedPaymentMethod.label,
                    po.resolvedStatus.label,
                    String.format(Locale.US, "%.2f", po.totalCost),
                    String.format(Locale.US, "%.2f", po.amountPaid)
                ).joinToString(",") { csvEscape(it) }
            )
        }
        expenses.forEach { exp ->
            sb.appendLine(
                listOf(
                    "EXPENSE",
                    exp.category,
                    exp.description,
                    formatDate(exp.expenseDate ?: exp.createdAt),
                    exp.resolvedPaymentMethod.label,
                    "Recorded",
                    String.format(Locale.US, "%.2f", exp.amount),
                    String.format(Locale.US, "%.2f", exp.amount)
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun writeExportFile(context: Context, subDir: String, fileName: String, content: ByteArray): Pair<File, Uri> {
        val dir = File(context.cacheDir, subDir).apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { it.write(content) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun generateInvoicePdf(
        context: Context,
        invoice: SalesInvoice,
        settings: BusinessSettings,
        payments: List<SalesPayment>
    ): Pair<File, Uri> {
        val pageWidth = 595
        val pageHeight = 842
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F214D") }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E3A8A") }
        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 10f
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3A8A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.5f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        // Top executive banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 112f, navyPaint)
        canvas.drawText(settings.businessName.ifBlank { "NexERP" }, 36f, 44f, headerTitlePaint)
        canvas.drawText(settings.businessAddress.ifBlank { "Enterprise Operations Suite" }, 36f, 64f, headerSubPaint)
        canvas.drawText(
            listOf(settings.businessPhone, settings.businessEmail).filter { it.isNotBlank() }.joinToString("  •  "),
            36f,
            80f,
            headerSubPaint
        )

        val rightBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("TAX / SALES INVOICE", pageWidth - 36f, 44f, rightBadgePaint)
        val rightSubPaint = Paint(headerSubPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(invoice.invoiceNumber, pageWidth - 36f, 64f, rightSubPaint)
        canvas.drawText("Date: ${formatDate(invoice.invoiceDate ?: invoice.createdAt)}", pageWidth - 36f, 80f, rightSubPaint)

        // Bill To & Invoice Info Cards
        var y = 140f
        canvas.drawText("BILL TO", 36f, y, sectionTitlePaint)
        canvas.drawText("INVOICE SUMMARY", 340f, y, sectionTitlePaint)
        y += 18f
        canvas.drawText(invoice.customerName, 36f, y, boldPaint)
        canvas.drawText("Status: ${invoice.resolvedStatus.label}", 340f, y, boldPaint)
        y += 16f
        if (invoice.customerPhone.isNotBlank()) {
            canvas.drawText("Phone: ${invoice.customerPhone}", 36f, y, bodyPaint)
        } else {
            canvas.drawText("Walk-in / Direct Sale", 36f, y, mutedPaint)
        }
        canvas.drawText("Payment Method: ${invoice.resolvedPaymentMethod.label}", 340f, y, bodyPaint)
        y += 16f
        canvas.drawText("Handled by: ${invoice.employeeName}", 36f, y, mutedPaint)
        canvas.drawText("Invoice #: ${invoice.invoiceNumber}", 340f, y, mutedPaint)

        y += 28f
        // Table header
        val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EFF3F9") }
        canvas.drawRoundRect(RectF(36f, y, pageWidth - 36f, y + 26f), 4f, 4f, tableHeaderBg)
        val thTextY = y + 17f
        canvas.drawText("ITEM", 46f, thTextY, sectionTitlePaint)
        val rightAlignSection = Paint(sectionTitlePaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("QTY", 340f, thTextY, rightAlignSection)
        canvas.drawText("UNIT PRICE", 445f, thTextY, rightAlignSection)
        canvas.drawText("TOTAL", pageWidth - 46f, thTextY, rightAlignSection)

        y += 38f
        val currency = settings.currencySymbol.ifBlank { "₹" }
        val rightAlignBody = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightAlignBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }

        invoice.items.take(18).forEach { item ->
            canvas.drawText(item.productName.take(40), 46f, y, bodyPaint)
            canvas.drawText(item.quantity.toString(), 340f, y, rightAlignBody)
            canvas.drawText(formatCurrency(item.unitPrice, currency), 445f, y, rightAlignBody)
            canvas.drawText(formatCurrency(item.lineTotal, currency), pageWidth - 46f, y, rightAlignBold)
            y += 10f
            canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
            y += 18f
        }

        // Totals box
        y += 8f
        val totalsBox = RectF(320f, y, pageWidth - 36f, y + 86f)
        canvas.drawRoundRect(totalsBox, 8f, 8f, tableHeaderBg)
        var ty = y + 22f
        canvas.drawText("Grand Total", 336f, ty, boldPaint)
        canvas.drawText(formatCurrency(invoice.totalAmount, currency), pageWidth - 48f, ty, rightAlignBold)
        ty += 22f
        canvas.drawText("Amount Paid", 336f, ty, bodyPaint)
        canvas.drawText(formatCurrency(invoice.amountPaid, currency), pageWidth - 48f, ty, rightAlignBody)
        ty += 22f
        val balancePaint = Paint(boldPaint).apply {
            color = if (invoice.remainingBalance > 0.01) Color.parseColor("#DC2626") else Color.parseColor("#059669")
        }
        val balanceRightPaint = Paint(balancePaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Balance Due", 336f, ty, balancePaint)
        canvas.drawText(formatCurrency(invoice.remainingBalance, currency), pageWidth - 48f, ty, balanceRightPaint)

        // Payment history
        if (payments.isNotEmpty()) {
            y += 110f
            canvas.drawText("PAYMENT RECORDS", 36f, y, sectionTitlePaint)
            y += 16f
            payments.take(5).forEach { pay ->
                canvas.drawText(
                    "${formatDateTime(pay.paidAt ?: pay.createdAt)}  •  ${pay.resolvedPaymentMethod.label}  •  ${formatCurrency(pay.amount, currency)}",
                    36f,
                    y,
                    mutedPaint
                )
                y += 15f
            }
        }

        // Footer
        canvas.drawLine(36f, pageHeight - 54f, pageWidth - 36f, pageHeight - 54f, linePaint)
        canvas.drawText("Generated by NexERP • Real-time Business Operations", 36f, pageHeight - 34f, mutedPaint)
        val statusBadgePaint = Paint(accentPaint).apply {
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Thank you for your business!", pageWidth - 36f, pageHeight - 34f, statusBadgePaint)

        pdfDocument.finishPage(page)

        val dir = File(context.filesDir, "invoices").apply { mkdirs() }
        val safeNumber = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(dir, "$safeNumber.pdf")
        FileOutputStream(file).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun renderPdfPages(file: File): List<Bitmap> {
        val bitmaps = mutableListOf<Bitmap>()
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bitmap)
                    }
                }
            }
        }
        return bitmaps
    }

    fun shareFileUri(context: Context, uri: Uri, mimeType: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
