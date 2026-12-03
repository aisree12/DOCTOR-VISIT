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
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.ClinicServerPreferences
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

    private fun scopedDirectory(root: File, context: Context, name: String): File {
        val partition = ClinicServerPreferences.localPartitionKey(context)
        val directory = if (partition == "legacy") {
            File(root, name)
        } else {
            File(File(File(root, "clinic_servers"), name), partition)
        }
        return directory.apply { mkdirs() }
    }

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

    private fun resolveTypeface(context: Context, strings: AppStrings): Typeface {
        val sample = strings.pdfRegisterTitle
        val fontResId = when {
            sample.any { it in '\u0C80'..'\u0CFF' } -> R.font.noto_sans_kannada
            sample.any { it in '\u0900'..'\u097F' } -> R.font.noto_sans_devanagari
            else -> R.font.plus_jakarta_sans
        }
        return try {
            ResourcesCompat.getFont(context, fontResId) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
    }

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
        val outputDir = scopedDirectory(context.filesDir, context, "registers")
        val safeDate = dateIso.replace("-", "")
        val outFile = File(outputDir, "DoctorAppointments_Register_${hospital.id}_$safeDate.pdf")

        val sortedRows = appointments.sortedBy { it.queueNumber }
        val tableWidth = A4_LANDSCAPE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT // 782f

        // Exact 10 required columns (NO arrival time, NO consultation start time, NO status column)
        val columns = listOf(
            ColumnDef(strings.pdfColSerial, 34f),
            ColumnDef(strings.pdfColQueue, 48f),
            ColumnDef(strings.pdfColPatient, 122f),
            ColumnDef(strings.pdfColMobile, 90f),
            ColumnDef(strings.pdfColVillage, 92f),
            ColumnDef(strings.pdfColType, 68f),
            ColumnDef(strings.pdfColPayMode, 68f),
            ColumnDef(strings.pdfColTokenPaid, 64f, alignRight = true),
            ColumnDef(strings.pdfColBalanceDue, 64f, alignRight = true),
            ColumnDef(strings.pdfColNotes, tableWidth - 650f) // 132f
        )

        val baseTypeface = resolveTypeface(context, strings)
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 15f
            typeface = boldTypeface
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 10f
            typeface = boldTypeface
        }
        val subtitleTextPaint = TextPaint(subtitlePaint)
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 9.5f
            typeface = baseTypeface
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#E7EFF1")
            style = Paint.Style.FILL
        }
        val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 8.5f
            typeface = boldTypeface
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 8.5f
            typeface = baseTypeface
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#8A9496")
            strokeWidth = 0.7f
            style = Paint.Style.STROKE
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6569")
            textSize = 8.5f
            typeface = baseTypeface
        }
        val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
            typeface = baseTypeface
        }

        val headerLayouts = columns.map { col ->
            val colWidth = (col.width - 8f).toInt().coerceAtLeast(16)
            StaticLayout.Builder.obtain(col.title, 0, col.title.length, headerTextPaint, colWidth)
                .setAlignment(
                    if (col.alignRight) Layout.Alignment.ALIGN_OPPOSITE
                    else Layout.Alignment.ALIGN_NORMAL
                )
                .setLineSpacing(1f, 1.05f)
                .build()
        }
        val headerHeight = ((headerLayouts.maxOfOrNull { it.height } ?: 14) + 12f).coerceAtLeast(28f)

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

        val topHeaderBlockHeight = 76f
        val summaryBlockHeight = 148f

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

            // Table Column Headings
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
                columns.forEachIndexed { colIdx, col ->
                    val layout = headerLayouts[colIdx]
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

            // Summary & Signature Section (wrapped cleanly via StaticLayout for Kannada/Hindi/English)
            if (plan.includeSummaryOnThisPage) {
                y += 14f
                val leftBoxWidth = 360f
                val rightBoxX = MARGIN_LEFT + leftBoxWidth + 16f
                val rightBoxWidth = tableWidth - leftBoxWidth - 16f

                val leftSummaryText = "${strings.totalBookingsLabel}: ${summary.totalBookings}   |   ${strings.completedCountLabel}: ${summary.completed}   |   ${strings.waitingCountLabel}: ${summary.waitingInQueue}\n" +
                    "${strings.cancelledCountLabel}: ${summary.cancelled}   |   ${strings.absentCountLabel}: ${summary.absent}"
                val leftLayout = StaticLayout.Builder.obtain(
                    leftSummaryText, 0, leftSummaryText.length, metaPaint, (leftBoxWidth - 16f).toInt()
                ).setLineSpacing(2f, 1.15f).build()

                val otherStr = if (hospital.otherPaymentEnabled) " | ${strings.otherCollectionLabel}: ₹${summary.otherCollection}" else ""
                val rightLine1 = "${strings.tokenCollectedLabel}: ₹${summary.tokenAdvanceCollected}   |   ${strings.balanceCollectedLabel}: ₹${summary.balanceCollected}"
                val rightLine2 = "${strings.cashCollectionLabel}: ₹${summary.cashCollection}  |  ${strings.upiCollectionLabel}: ₹${summary.upiCollection}$otherStr  |  ${strings.totalCollectionLabel}: ₹${summary.totalCollection}"
                val rightLayout1 = StaticLayout.Builder.obtain(
                    rightLine1, 0, rightLine1.length, metaPaint, (rightBoxWidth - 16f).toInt()
                ).setLineSpacing(2f, 1.1f).build()
                val rightLayout2 = StaticLayout.Builder.obtain(
                    rightLine2, 0, rightLine2.length, subtitleTextPaint, (rightBoxWidth - 16f).toInt()
                ).setLineSpacing(2f, 1.1f).build()

                val boxHeight = maxOf(
                    28f + leftLayout.height + 10f,
                    28f + rightLayout1.height + 4f + rightLayout2.height + 10f,
                    74f
                )

                // Daily Booking Summary Box
                canvas.drawRect(MARGIN_LEFT, y, MARGIN_LEFT + leftBoxWidth, y + boxHeight, borderPaint)
                canvas.drawText(strings.dailySummaryTitle, MARGIN_LEFT + 8f, y + 16f, subtitlePaint)
                canvas.save()
                canvas.translate(MARGIN_LEFT + 8f, y + 24f)
                leftLayout.draw(canvas)
                canvas.restore()

                // Payment Summary Box
                canvas.drawRect(rightBoxX, y, rightBoxX + rightBoxWidth, y + boxHeight, borderPaint)
                canvas.drawText(strings.paymentInfoLabel, rightBoxX + 8f, y + 16f, subtitlePaint)
                canvas.save()
                canvas.translate(rightBoxX + 8f, y + 24f)
                rightLayout1.draw(canvas)
                canvas.translate(0f, rightLayout1.height + 4f)
                rightLayout2.draw(canvas)
                canvas.restore()

                // Signatures row
                val sigY = y + boxHeight + 36f
                canvas.drawLine(MARGIN_LEFT, sigY, MARGIN_LEFT + 220f, sigY, borderPaint)
                canvas.drawText(strings.pdfDoctorSignature, MARGIN_LEFT, sigY + 13f, metaPaint)

                val recSigX = A4_LANDSCAPE_WIDTH - MARGIN_RIGHT - 240f
                canvas.drawLine(recSigX, sigY, A4_LANDSCAPE_WIDTH - MARGIN_RIGHT, sigY, borderPaint)
                canvas.drawText(
                    "${strings.pdfReceptionSignature}: $receptionistName",
                    recSigX,
                    sigY + 13f,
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
        val outputDir = scopedDirectory(context.cacheDir, context, "receipts")
        val outFile = File(outputDir, "Receipt_${appointment.bookingRef}.pdf")
        val pdfDocument = PdfDocument()
        val width = 420
        val height = 595
        val contentWidth = width - 56
        val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val baseTypeface = resolveTypeface(context, strings)
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#183B43")
            textSize = 16f
            typeface = boldTypeface
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2426")
            textSize = 11f
            typeface = boldTypeface
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374144")
            textSize = 10f
            typeface = baseTypeface
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6569")
            textSize = 8.5f
            typeface = baseTypeface
        }

        var y = 26f
        fun drawWrappedLine(text: String, paint: TextPaint, gapAfter: Float = 5f) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
                .setLineSpacing(1f, 1.08f)
                .build()
            canvas.save()
            canvas.translate(28f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + gapAfter
        }

        drawWrappedLine("DOCTOR APPOINTMENTS", titlePaint, 4f)
        drawWrappedLine(hospital.name, boldPaint, 2f)
        drawWrappedLine("${hospital.branchPlace}  |  ${hospital.contactNumber}", textPaint, 10f)
        drawWrappedLine("${strings.bookingRefLabel}: ${appointment.bookingRef}", boldPaint, 4f)
        drawWrappedLine("${strings.queueNumberLabel}: Q-${appointment.queueNumber}", titlePaint, 8f)
        drawWrappedLine("${strings.patientFullNameLabel}: ${appointment.patientName}", textPaint, 4f)
        drawWrappedLine("${strings.fullMobileLabel}: ${appointment.mobileNumber}", textPaint, 4f)
        drawWrappedLine("${strings.villagePlaceLabel}: ${appointment.villagePlace}", textPaint, 6f)
        drawWrappedLine("${doctor.name} (${doctor.speciality})", boldPaint, 4f)
        drawWrappedLine("${strings.selectDateLabel}: ${appointment.dateIso}", textPaint, 4f)
        val issuedTiming = appointment.issuedTimingDisplay.ifBlank {
            appointment.sessionName.ifBlank { hospital.activeSessionName }
        }
        drawWrappedLine("${strings.hospitalIssuedTimingLabel}: $issuedTiming", textPaint, 4f)
        drawWrappedLine(
            "${strings.estimatedConsultTimeLabel}: ~${QueueCalculator.formatMinutesToClock(appointment.estimatedConsultMinutes)}",
            textPaint,
            4f
        )
        if (appointment.actualConsultDurationSeconds > 0) {
            drawWrappedLine(
                "${strings.consultDurationLabel}: ${QueueCalculator.formatDuration(appointment.actualConsultDurationSeconds)}",
                textPaint,
                4f
            )
        }
        drawWrappedLine(
            "${strings.consultationFeeLabel}: ₹${appointment.feeTotal} | ${strings.pdfColTokenPaid}: ₹${appointment.tokenPaid} | ${strings.pdfColBalanceDue}: ₹${appointment.balanceDue}",
            boldPaint,
            8f
        )

        val qrSize = 148
        val maxQrY = (height - 36 - qrSize).toFloat()
        val qrY = minOf(y + 8f, maxQrY)
        val qrBitmap = QrCodeGenerator.generateQrBitmap(
            "DOCTORAPPOINTMENTS:BOOKING:${appointment.bookingRef}:${hospital.id}",
            qrSize
        )
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, (width - qrSize) / 2f, qrY, null)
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
