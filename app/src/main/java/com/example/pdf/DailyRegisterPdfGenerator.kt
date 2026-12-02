package com.example.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.logic.QrCodeGenerator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.Appointment
import com.example.domain.model.DailySummary
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.i18n.AppStrings
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object DailyRegisterPdfGenerator {

    // A4 Landscape in PostScript points (72 dpi): 842 x 595
    const val A4_LANDSCAPE_WIDTH = 842
    const val A4_LANDSCAPE_HEIGHT = 595

    private const val MARGIN_LEFT = 30f
    private const val MARGIN_RIGHT = 30f
    private const val MARGIN_TOP = 26f
    private const val FOOTER_BASELINE_Y = 578f
    private const val MAX_CONTENT_BOTTOM_Y = 556f

    private data class ColumnDef(
        val title: String,
        val width: Float,
        val alignRight: Boolean = false
    )

    fun generateDailyRegisterPdf(
        context: Context,
        hospital: Hospital,
        doctor: Doctor,
        dateIso: String,
        closingTimeDisplay: String,
        receptionistName: String,
        appointments: List<Appointment>,
        summary: DailySummary,
        strings: AppStrings
    ): File {
        val outputDir = File(context.filesDir, "registers").apply { mkdirs() }
        val safeDate = dateIso.replace("-", "")
        val outFile = File(outputDir, "DoctorVisit_Register_${hospital.id}_$safeDate.pdf")

        val sortedRows = appointments.sortedBy { it.queueNumber }
        val tableWidth = A4_LANDSCAPE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT // 782f

        // Exact 10 required columns (NO arrival time, NO consultation start time, NO status column)
        val columns = listOf(
            ColumnDef(strings.pdfColSerial, 34f),
            ColumnDef(strings.pdfColQueue, 42f),
            ColumnDef(strings.pdfColPatient, 128f),
            ColumnDef(strings.pdfColMobile, 86f),
            ColumnDef(strings.pdfColVillage, 96f),
            ColumnDef(strings.pdfColType, 68f),
            ColumnDef(strings.pdfColPayMode, 62f),
            ColumnDef(strings.pdfColTokenPaid, 64f, alignRight = true),
            ColumnDef(strings.pdfColBalanceDue, 64f, alignRight = true),
            ColumnDef(strings.pdfColNotes, tableWidth - 644f) // 138f
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 9.5f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#E7EFF1")
            style = Paint.Style.FILL
        }
        val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 8.5f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#8A9496")
            strokeWidth = 0.7f
            style = Paint.Style.STROKE
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6569")
            textSize = 8.5f
        }
        val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }

        // Pre-measure all rows so we know total page count upfront without clipping or splitting rows
        val rowContents = sortedRows.mapIndexed { index, appt ->
            listOf(
                "${index + 1}",
                "Q-${appt.queueNumber}",
                appt.patientName,
                appt.mobileNumber,
                appt.villagePlace,
                strings.bookingTypeText(appt.bookingType),
                strings.paymentModeText(appt.paymentMode),
                "₹${appt.tokenPaid}",
                "₹${appt.balanceDue}",
                appt.notes.ifBlank { "-" }
            )
        }

        val rowLayouts = rowContents.map { cells ->
            val layouts = cells.mapIndexed { colIdx, text ->
                val colWidth = (columns[colIdx].width - 8f).toInt().coerceAtLeast(16)
                StaticLayout.Builder.obtain(text, 0, text.length, cellTextPaint, colWidth)
                    .setAlignment(
                        if (columns[colIdx].alignRight) Layout.Alignment.ALIGN_OPPOSITE
                        else Layout.Alignment.ALIGN_NORMAL
                    )
                    .setLineSpacing(1f, 1.08f)
                    .build()
            }
            val height = (layouts.maxOfOrNull { it.height } ?: 12) + 10f
            layouts to height.coerceAtLeast(22f)
        }

        val headerHeight = 26f
        val topHeaderBlockHeight = 76f
        val summaryBlockHeight = 132f

        // Paginate deterministically
        data class PagePlan(
            val rowIndices: List<Int>,
            val includeSummaryOnThisPage: Boolean
        )

        val pages = mutableListOf<PagePlan>()
        var cursorIdx = 0
        while (cursorIdx < rowLayouts.size || pages.isEmpty()) {
            var y = MARGIN_TOP + topHeaderBlockHeight + headerHeight
            val indices = mutableListOf<Int>()
            while (cursorIdx < rowLayouts.size) {
                val rowHeight = rowLayouts[cursorIdx].second
                if (y + rowHeight <= MAX_CONTENT_BOTTOM_Y) {
                    indices.add(cursorIdx)
                    y += rowHeight
                    cursorIdx++
                } else {
                    break
                }
            }
            val isLastRows = cursorIdx >= rowLayouts.size
            if (isLastRows && y + summaryBlockHeight + 12f <= MAX_CONTENT_BOTTOM_Y) {
                pages.add(PagePlan(indices, includeSummaryOnThisPage = true))
                break
            } else {
                pages.add(PagePlan(indices, includeSummaryOnThisPage = false))
                if (isLastRows) {
                    // Add dedicated final summary & signatures page
                    pages.add(PagePlan(emptyList(), includeSummaryOnThisPage = true))
                    break
                }
            }
        }

        val totalPages = pages.size
        val pdfDocument = PdfDocument()

        pages.forEachIndexed { pageIdx, plan ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                A4_LANDSCAPE_WIDTH,
                A4_LANDSCAPE_HEIGHT,
                pageIdx + 1
            ).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            // Draw white page background
            canvas.drawColor(Color.WHITE)

            // Header Block
            var y = MARGIN_TOP + 12f
            canvas.drawText(hospital.name.uppercase(), MARGIN_LEFT, y, titlePaint)
            canvas.drawText(
                strings.pdfRegisterTitle,
                A4_LANDSCAPE_WIDTH - MARGIN_RIGHT - titlePaint.measureText(strings.pdfRegisterTitle),
                y,
                titlePaint
            )

            y += 16f
            canvas.drawText("${hospital.branchPlace}  |  ${hospital.contactNumber}", MARGIN_LEFT, y, metaPaint)
            val dateLine = "$dateIso  |  ${strings.pdfSessionLabel}: ${hospital.activeSessionName}"
            canvas.drawText(
                dateLine,
                A4_LANDSCAPE_WIDTH - MARGIN_RIGHT - metaPaint.measureText(dateLine),
                y,
                metaPaint
            )

            y += 15f
            canvas.drawText("${doctor.name} (${doctor.speciality})", MARGIN_LEFT, y, subtitlePaint)
            val closeLine = "${strings.pdfClosingTimeLabel}: $closingTimeDisplay"
            canvas.drawText(
                closeLine,
                A4_LANDSCAPE_WIDTH - MARGIN_RIGHT - metaPaint.measureText(closeLine),
                y,
                metaPaint
            )

            y += 10f
            canvas.drawLine(MARGIN_LEFT, y, A4_LANDSCAPE_WIDTH - MARGIN_RIGHT, y, borderPaint)
            y += 10f

            // Table Column Headings (Repeated on every page that has table rows, or first page)
            if (plan.rowIndices.isNotEmpty() || pageIdx == 0) {
                canvas.drawRect(
                    MARGIN_LEFT,
                    y,
                    MARGIN_LEFT + tableWidth,
                    y + headerHeight,
                    headerBgPaint
                )
                canvas.drawRect(
                    MARGIN_LEFT,
                    y,
                    MARGIN_LEFT + tableWidth,
                    y + headerHeight,
                    borderPaint
                )

                var colX = MARGIN_LEFT
                columns.forEach { col ->
                    val layout = StaticLayout.Builder.obtain(
                        col.title,
                        0,
                        col.title.length,
                        headerTextPaint,
                        (col.width - 8f).toInt().coerceAtLeast(16)
                    ).setAlignment(
                        if (col.alignRight) Layout.Alignment.ALIGN_OPPOSITE
                        else Layout.Alignment.ALIGN_NORMAL
                    ).build()

                    canvas.save()
                    canvas.translate(colX + 4f, y + (headerHeight - layout.height) / 2f)
                    layout.draw(canvas)
                    canvas.restore()

                    colX += col.width
                    canvas.drawLine(colX, y, colX, y + headerHeight, borderPaint)
                }
                y += headerHeight

                // Table Rows
                plan.rowIndices.forEach { idx ->
                    val (layouts, rowHeight) = rowLayouts[idx]
                    canvas.drawRect(MARGIN_LEFT, y, MARGIN_LEFT + tableWidth, y + rowHeight, borderPaint)
                    var cx = MARGIN_LEFT
                    layouts.forEachIndexed { colIdx, layout ->
                        canvas.save()
                        canvas.translate(cx + 4f, y + 5f)
                        layout.draw(canvas)
                        canvas.restore()
                        cx += columns[colIdx].width
                        canvas.drawLine(cx, y, cx, y + rowHeight, borderPaint)
                    }
                    y += rowHeight
                }
            }

            // Summary & Signature Section
            if (plan.includeSummaryOnThisPage) {
                y += 14f
                val boxHeight = 70f
                val leftBoxWidth = 375f
                val rightBoxX = MARGIN_LEFT + leftBoxWidth + 16f
                val rightBoxWidth = tableWidth - leftBoxWidth - 16f

                // Daily Booking Summary Box
                canvas.drawRect(MARGIN_LEFT, y, MARGIN_LEFT + leftBoxWidth, y + boxHeight, borderPaint)
                canvas.drawText(strings.dailySummaryTitle, MARGIN_LEFT + 8f, y + 15f, subtitlePaint)
                canvas.drawText(
                    "${strings.totalBookingsLabel}: ${summary.totalBookings}   |   ${strings.completedCountLabel}: ${summary.completed}   |   ${strings.waitingCountLabel}: ${summary.waitingInQueue}",
                    MARGIN_LEFT + 8f,
                    y + 34f,
                    metaPaint
                )
                canvas.drawText(
                    "${strings.cancelledCountLabel}: ${summary.cancelled}   |   ${strings.absentCountLabel}: ${summary.absent}",
                    MARGIN_LEFT + 8f,
                    y + 52f,
                    metaPaint
                )

                // Payment Summary Box
                canvas.drawRect(rightBoxX, y, rightBoxX + rightBoxWidth, y + boxHeight, borderPaint)
                canvas.drawText(strings.paymentInfoLabel, rightBoxX + 8f, y + 15f, subtitlePaint)
                canvas.drawText(
                    "${strings.tokenCollectedLabel}: ₹${summary.tokenAdvanceCollected}   |   ${strings.balanceCollectedLabel}: ₹${summary.balanceCollected}",
                    rightBoxX + 8f,
                    y + 34f,
                    metaPaint
                )
                val otherStr = if (hospital.otherPaymentEnabled) " | ${strings.otherCollectionLabel}: ₹${summary.otherCollection}" else ""
                canvas.drawText(
                    "${strings.cashCollectionLabel}: ₹${summary.cashCollection}  |  ${strings.upiCollectionLabel}: ₹${summary.upiCollection}$otherStr  |  ${strings.totalCollectionLabel}: ₹${summary.totalCollection}",
                    rightBoxX + 8f,
                    y + 52f,
                    subtitlePaint
                )

                // Signatures row
                val sigY = y + boxHeight + 36f
                canvas.drawLine(MARGIN_LEFT, sigY, MARGIN_LEFT + 220f, sigY, borderPaint)
                canvas.drawText(strings.pdfDoctorSignature, MARGIN_LEFT, sigY + 12f, metaPaint)

                val recSigX = A4_LANDSCAPE_WIDTH - MARGIN_RIGHT - 240f
                canvas.drawLine(recSigX, sigY, A4_LANDSCAPE_WIDTH - MARGIN_RIGHT, sigY, borderPaint)
                canvas.drawText(
                    "${strings.pdfReceptionSignature}: $receptionistName",
                    recSigX,
                    sigY + 12f,
                    metaPaint
                )
            }

            // MANDATORY DEVELOPER CREDIT AT LOWER-LEFT CORNER OF EVERY PDF PAGE
            canvas.drawText(strings.developerCredit, MARGIN_LEFT, FOOTER_BASELINE_Y, footerPaint)
            // Page Number at lower-right
            canvas.drawText(
                "${strings.pdfPagePrefix} ${pageIdx + 1} ${strings.pdfPageOf} $totalPages",
                A4_LANDSCAPE_WIDTH - MARGIN_RIGHT,
                FOOTER_BASELINE_Y,
                pageNumPaint
            )

            pdfDocument.finishPage(page)
        }

        FileOutputStream(outFile).use { stream ->
            pdfDocument.writeTo(stream)
        }
        pdfDocument.close()
        return outFile
    }

    fun generateBookingReceiptPdf(
        context: Context,
        hospital: Hospital,
        doctor: Doctor,
        appointment: Appointment,
        strings: AppStrings
    ): File {
        val outputDir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val outFile = File(outputDir, "Receipt_${appointment.bookingRef}.pdf")
        val pdfDocument = PdfDocument()
        val width = 420
        val height = 595
        val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 10.5f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6569")
            textSize = 8.5f
        }

        var y = 34f
        canvas.drawText("DOCTOR VISIT", 28f, y, titlePaint)
        y += 20f
        canvas.drawText(hospital.name, 28f, y, boldPaint)
        y += 15f
        canvas.drawText("${hospital.branchPlace}  |  ${hospital.contactNumber}", 28f, y, textPaint)
        y += 22f
        canvas.drawText("${strings.bookingRefLabel}: ${appointment.bookingRef}", 28f, y, boldPaint)
        y += 18f
        canvas.drawText("${strings.queueNumberLabel}: Q-${appointment.queueNumber}", 28f, y, titlePaint)
        y += 20f
        canvas.drawText("${strings.patientFullNameLabel}: ${appointment.patientName}", 28f, y, textPaint)
        y += 16f
        canvas.drawText("${strings.mobileNumberLabel}: ${appointment.mobileNumber}", 28f, y, textPaint)
        y += 16f
        canvas.drawText("${strings.villagePlaceLabel}: ${appointment.villagePlace}", 28f, y, textPaint)
        y += 16f
        canvas.drawText("${doctor.name} (${doctor.speciality})", 28f, y, boldPaint)
        y += 16f
        canvas.drawText("${strings.selectDateLabel}: ${appointment.dateIso}", 28f, y, textPaint)
        y += 16f
        canvas.drawText("${strings.arrivalWindowLabel}: ${appointment.sessionName.ifBlank { appointment.arrivalWindow.rangeLabel }}", 28f, y, textPaint)
        y += 16f
        canvas.drawText(
            "${strings.estimatedConsultTimeLabel}: ~${QueueCalculator.formatMinutesToClock(appointment.estimatedConsultMinutes)}",
            28f,
            y,
            textPaint
        )
        y += 20f
        canvas.drawText(
            "${strings.consultationFeeLabel}: ₹${appointment.feeTotal} | ${strings.pdfColTokenPaid}: ₹${appointment.tokenPaid} | ${strings.pdfColBalanceDue}: ₹${appointment.balanceDue}",
            28f,
            y,
            boldPaint
        )

        val qrBitmap = QrCodeGenerator.generateQrBitmap(
            "DOCTORVISIT:BOOKING:${appointment.bookingRef}:${hospital.id}",
            160
        )
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, 130f, y + 24f, null)
        }

        // Mandatory lower-left developer credit
        canvas.drawText(strings.developerCredit, 28f, height - 18f, footerPaint)
        canvas.drawText("${strings.pdfPagePrefix} 1 ${strings.pdfPageOf} 1", width - 78f, height - 18f, footerPaint)

        pdfDocument.finishPage(page)
        FileOutputStream(outFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
        return outFile
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String, landscape: Boolean = true) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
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
                val info = PrintDocumentInfo.Builder(pdfFile.name)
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
                    FileInputStream(pdfFile).use { input ->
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
        val mediaSize = if (landscape) {
            PrintAttributes.MediaSize.ISO_A4.asLandscape()
        } else {
            PrintAttributes.MediaSize.ISO_A5
        }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun sharePlainText(context: Context, text: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
