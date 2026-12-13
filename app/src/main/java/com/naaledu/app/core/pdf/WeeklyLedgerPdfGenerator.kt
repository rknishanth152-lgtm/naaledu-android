package com.naaledu.app.core.pdf

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.naaledu.app.R
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.core.i18n.DateFormatter
import com.naaledu.app.core.i18n.DayCountFormatter
import com.naaledu.app.core.i18n.RupeeFormatter
import com.naaledu.app.domain.model.MoneyType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.max

/**
 * Offline-first, native Android [PdfDocument] generator for Naaledu's
 * "Sunlit Field Ledger" A4 Landscape Weekly Attendance & Pay Register.
 *
 * Uses bundled Plus Jakarta Sans + Noto Sans Tamil via [Typeface.CustomFallbackBuilder]
 * and [StaticLayout] for crisp HarfBuzz Tamil shaping and multi-line name wrapping
 * with zero third-party PDF dependencies.
 */
@Singleton
class WeeklyLedgerPdfGenerator @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {

    data class GeneratedPdfInfo(
        val file: File,
        val pageCount: Int,
        val byteCount: Long,
    )

    internal interface PdfPageSink {
        fun startPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas
        fun finishPage()
        fun writeTo(outputFile: File)
        fun close()
    }

    private class AndroidPdfDocumentSink : PdfPageSink {
        private val document = PdfDocument()
        private var activePage: PdfDocument.Page? = null

        override fun startPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
            val info = PdfDocument.PageInfo.Builder(widthPt, heightPt, pageNumber).create()
            val page = document.startPage(info)
            activePage = page
            return page.canvas
        }

        override fun finishPage() {
            activePage?.let { document.finishPage(it) }
            activePage = null
        }

        override fun writeTo(outputFile: File) {
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { stream ->
                document.writeTo(stream)
            }
        }

        override fun close() {
            document.close()
        }
    }

    fun generate(
        data: WeeklyLedgerPdfData,
        language: AppLanguage,
        outputFile: File,
    ): GeneratedPdfInfo = generateWithSink(
        data = data,
        language = language,
        outputFile = outputFile,
        sinkFactory = { AndroidPdfDocumentSink() },
    )

    internal fun generateWithSink(
        data: WeeklyLedgerPdfData,
        language: AppLanguage,
        outputFile: File,
        sinkFactory: () -> PdfPageSink,
    ): GeneratedPdfInfo {
        val localized = localizedContext(appContext, language)
        val palette = PdfPalette.fromDesignSystem()
        val fonts = loadFonts(localized, language)
        val logoBitmap = renderLogoBitmap(localized)

        try {
            // Pass 1: measure exact page count so every page footer prints exact "Page X of Y".
            val totalPages = renderAll(
                sink = null,
                data = data,
                language = language,
                ctx = localized,
                palette = palette,
                fonts = fonts,
                logoBitmap = logoBitmap,
                totalPages = 1,
            )

            // Pass 2: draw final document pages.
            val sink = sinkFactory()
            try {
                renderAll(
                    sink = sink,
                    data = data,
                    language = language,
                    ctx = localized,
                    palette = palette,
                    fonts = fonts,
                    logoBitmap = logoBitmap,
                    totalPages = totalPages,
                )
                sink.writeTo(outputFile)
            } finally {
                sink.close()
            }
            return GeneratedPdfInfo(
                file = outputFile,
                pageCount = totalPages,
                byteCount = outputFile.length(),
            )
        } finally {
            logoBitmap?.recycle()
        }
    }

    /**
     * Renders every PDF page onto high-DPI [Bitmap]s through the exact same layout and Canvas
     * pipeline used by [generate] — used in unit tests and visual verification previews.
     */
    internal fun renderPagesToBitmaps(
        data: WeeklyLedgerPdfData,
        language: AppLanguage,
        scale: Float = 2f,
    ): List<Bitmap> {
        val pages = mutableListOf<Bitmap>()
        val bitmapSink = object : PdfPageSink {
            override fun startPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
                val bmp = Bitmap.createBitmap(
                    (widthPt * scale).toInt(),
                    (heightPt * scale).toInt(),
                    Bitmap.Config.ARGB_8888,
                )
                pages += bmp
                return Canvas(bmp).apply { scale(scale, scale) }
            }

            override fun finishPage() = Unit
            override fun writeTo(outputFile: File) = Unit
            override fun close() = Unit
        }
        val localized = localizedContext(appContext, language)
        val palette = PdfPalette.fromDesignSystem()
        val fonts = loadFonts(localized, language)
        val logoBitmap = renderLogoBitmap(localized)
        try {
            val totalPages = renderAll(
                sink = null,
                data = data,
                language = language,
                ctx = localized,
                palette = palette,
                fonts = fonts,
                logoBitmap = logoBitmap,
                totalPages = 1,
            )
            renderAll(
                sink = bitmapSink,
                data = data,
                language = language,
                ctx = localized,
                palette = palette,
                fonts = fonts,
                logoBitmap = logoBitmap,
                totalPages = totalPages,
            )
        } finally {
            logoBitmap?.recycle()
        }
        return pages
    }

    private fun renderAll(
        sink: PdfPageSink?,
        data: WeeklyLedgerPdfData,
        language: AppLanguage,
        ctx: Context,
        palette: PdfPalette,
        fonts: PdfFonts,
        logoBitmap: Bitmap?,
        totalPages: Int,
    ): Int {
        val session = PageSession(
            sink = sink,
            data = data,
            language = language,
            ctx = ctx,
            palette = palette,
            fonts = fonts,
            logoBitmap = logoBitmap,
            totalPages = totalPages,
        )

        session.startFirstPage()
        session.drawMasthead()
        session.drawScorecard()
        session.drawLegendStrip()
        session.drawTableHeader()

        if (data.sections.isEmpty()) {
            session.drawEmptyTableRow()
        } else {
            data.sections.forEach { section ->
                if (data.hasGroups) {
                    session.drawGroupHeader(section)
                }
                section.rows.forEachIndexed { idx, row ->
                    session.drawWorkerRow(row = row, shaded = idx % 2 == 1)
                }
                if (data.hasGroups) {
                    session.drawGroupSubtotal(section)
                }
            }
            session.drawGrandTotalRow()
        }

        if (data.conflicts.isNotEmpty()) {
            session.drawConflictWarningBox()
        }
        if (data.moneyLog.isNotEmpty()) {
            session.drawMoneyLogSection()
        }
        session.drawAuditAndFootnotes()
        session.drawSignOffLine()
        session.finishCurrentPage()
        return session.pageNumber
    }

    private class PageSession(
        private val sink: PdfPageSink?,
        private val data: WeeklyLedgerPdfData,
        private val language: AppLanguage,
        private val ctx: Context,
        private val palette: PdfPalette,
        private val fonts: PdfFonts,
        private val logoBitmap: Bitmap?,
        private val totalPages: Int,
    ) {
        var pageNumber: Int = 0
            private set
        private var canvas: Canvas? = null
        private var cursorY: Float = MARGIN
        private var insideLedgerTable: Boolean = false

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private val weekRangeText: String = buildString {
            append(DateFormatter.weekRange(data.week.start, data.week.end, language))
            append(' ')
            append(data.week.end.year)
        }
        private val farmTitleText: String = data.farmName.ifBlank { ctx.getString(R.string.app_name) }
        private val generatedText: String = ctx.getString(
            R.string.pdf_generated_on,
            "${DateFormatter.shortDateWithYear(data.today, language)}, ${DateFormatter.shortTime(data.generatedAtEpochMs)}",
        )

        fun startFirstPage() {
            beginPage()
        }

        private fun beginPage() {
            pageNumber++
            if (sink != null) {
                val c = sink.startPage(PAGE_WIDTH, PAGE_HEIGHT, pageNumber)
                canvas = c
                fillPaint.color = palette.cardWhite
                c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), fillPaint)
            }
            cursorY = MARGIN
        }

        fun finishCurrentPage() {
            drawFooter()
            if (sink != null) {
                sink.finishPage()
            }
            canvas = null
        }

        private fun ensureSpace(neededHeight: Float, repeatTableHeader: Boolean = insideLedgerTable) {
            if (cursorY + neededHeight <= CONTENT_BOTTOM) return
            finishCurrentPage()
            beginPage()
            drawContinuationHeader()
            if (repeatTableHeader) {
                drawTableHeader()
            }
        }

        // ---------------------------------------------------------------- Masthead & Scorecard

        fun drawMasthead() {
            val h = 66f
            val rect = RectF(MARGIN, cursorY, MARGIN + USABLE_WIDTH, cursorY + h)
            canvas?.let { c ->
                fillPaint.color = palette.paddyGreen
                c.drawRoundRect(rect, 10f, 10f, fillPaint)

                // Logo badge on the left
                val logoBoxSize = 44f
                val logoLeft = MARGIN + 12f
                val logoTop = cursorY + (h - logoBoxSize) / 2f
                val logoOuter = RectF(logoLeft, logoTop, logoLeft + logoBoxSize, logoTop + logoBoxSize)
                fillPaint.color = palette.cardWhite
                c.drawRoundRect(logoOuter, 10f, 10f, fillPaint)
                if (logoBitmap != null) {
                    val inset = 2.5f
                    val dst = RectF(
                        logoOuter.left + inset,
                        logoOuter.top + inset,
                        logoOuter.right - inset,
                        logoOuter.bottom - inset,
                    )
                    c.drawBitmap(logoBitmap, null, dst, bitmapPaint)
                }

                // Farm name & subtitle
                val textLeft = logoOuter.right + 12f
                val rightColWidth = 220f
                val titleMaxW = (rect.right - rightColWidth - textLeft - 12f).coerceAtLeast(180f)

                val titlePaint = textPaint(size = 15.5f, color = palette.cardWhite, bold = true)
                val titleLayout = staticLayout(farmTitleText, titlePaint, titleMaxW, maxLines = 1)
                drawLayout(c, titleLayout, textLeft, cursorY + 11f)

                val subPaint = textPaint(size = 9.2f, color = palette.presentSurface, bold = false)
                val subText = ctx.getString(R.string.pdf_header_subtitle)
                val subLayout = staticLayout(subText, subPaint, titleMaxW, maxLines = 1)
                drawLayout(c, subLayout, textLeft, cursorY + 32f)

                val settleLabel = ctx.getString(
                    R.string.pay_settle_day,
                    ctx.getString(DateFormatter.dayOfWeekRes(data.settleDay)),
                )
                val metaPaint = textPaint(size = 8.4f, color = palette.cardWhite, bold = true, tabular = true)
                val metaLayout = staticLayout("$weekRangeText   •   $settleLabel", metaPaint, titleMaxW + 40f, maxLines = 1)
                drawLayout(c, metaLayout, textLeft, cursorY + 47f)

                // Right metadata block
                val rightPaint = textPaint(size = 8.2f, color = palette.presentSurface, bold = false, align = Paint.Align.RIGHT)
                val brandPaint = textPaint(size = 10f, color = palette.cardWhite, bold = true, align = Paint.Align.RIGHT)
                c.drawText(ctx.getString(R.string.pdf_footer_brand), rect.right - 14f, cursorY + 25f, brandPaint)
                c.drawText(generatedText, rect.right - 14f, cursorY + 41f, rightPaint)
                val statusRatio = ctx.getString(R.string.pay_paid_progress, data.paidWorkerCount, data.payableWorkerCount)
                c.drawText(statusRatio, rect.right - 14f, cursorY + 55f, rightPaint)
            }
            cursorY += h + 10f
        }

        private fun drawContinuationHeader() {
            val h = 24f
            canvas?.let { c ->
                fillPaint.color = palette.paperSubtle
                val rect = RectF(MARGIN, cursorY, MARGIN + USABLE_WIDTH, cursorY + h)
                c.drawRoundRect(rect, 6f, 6f, fillPaint)
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.8f
                c.drawRoundRect(rect, 6f, 6f, strokePaint)

                val leftPaint = textPaint(size = 9f, color = palette.paddyGreen, bold = true)
                val contLabel = "$farmTitleText  •  $weekRangeText  ${ctx.getString(R.string.pdf_cont_suffix)}"
                c.drawText(contLabel, MARGIN + 10f, cursorY + 15.5f, leftPaint)

                val rightPaint = textPaint(size = 8.2f, color = palette.inkMuted, bold = false, align = Paint.Align.RIGHT)
                c.drawText(ctx.getString(R.string.pdf_header_subtitle), MARGIN + USABLE_WIDTH - 10f, cursorY + 15.5f, rightPaint)
            }
            cursorY += h + 8f
        }

        fun drawScorecard() {
            val gap = 8f
            val cardW = (USABLE_WIDTH - gap * 3f) / 4f
            val cardH = 54f
            val top = cursorY

            val workersStr = ctx.resources.getQuantityString(
                R.plurals.group_workers_count_plural,
                data.totalWorkers,
                data.totalWorkers,
            )
            val daysQty = DayCountFormatter.pluralQuantity(data.totalHalfDayUnits)
            val daysStr = ctx.resources.getQuantityString(
                R.plurals.pay_days_worked_plural,
                daysQty,
                DayCountFormatter.fraction(data.totalHalfDayUnits),
            )

            // Card 1: Workers & Days
            drawSummaryCard(
                left = MARGIN,
                top = top,
                width = cardW,
                height = cardH,
                label = ctx.getString(R.string.pdf_card_workers_days),
                primaryValue = "$workersStr • $daysStr",
                primarySize = 11.2f,
                subLine = ctx.getString(R.string.pay_paid_progress, data.paidWorkerCount, data.payableWorkerCount),
                bgColor = palette.cardWhite,
                borderColor = palette.borderHairline,
                borderWidth = 0.9f,
                valueColor = palette.inkPrimary,
            )

            // Card 2: Total Wages Earned
            drawSummaryCard(
                left = MARGIN + (cardW + gap),
                top = top,
                width = cardW,
                height = cardH,
                label = ctx.getString(R.string.pdf_card_wages),
                primaryValue = RupeeFormatter.format(data.totalWagesPaise),
                primarySize = 13.5f,
                subLine = ctx.getString(R.string.pdf_card_wages_sub),
                bgColor = palette.cardWhite,
                borderColor = palette.borderHairline,
                borderWidth = 0.9f,
                valueColor = palette.inkPrimary,
            )

            // Card 3: Adjustments
            val extraCutLine = ctx.getString(
                R.string.pdf_card_extra_cut,
                RupeeFormatter.format(data.totalExtrasPaise),
                RupeeFormatter.format(data.totalCutsPaise),
            )
            val advLine = ctx.getString(
                R.string.pdf_card_adv,
                RupeeFormatter.format(data.totalAdvancesPaise),
            )
            drawSummaryCard(
                left = MARGIN + (cardW + gap) * 2f,
                top = top,
                width = cardW,
                height = cardH,
                label = ctx.getString(R.string.pdf_card_adjustments),
                primaryValue = extraCutLine,
                primarySize = 8.6f,
                subLine = advLine,
                bgColor = palette.cardWhite,
                borderColor = palette.borderHairline,
                borderWidth = 0.9f,
                valueColor = palette.inkSecondary,
            )

            // Card 4: Highlighted Net Pay
            drawSummaryCard(
                left = MARGIN + (cardW + gap) * 3f,
                top = top,
                width = cardW,
                height = cardH,
                label = ctx.getString(R.string.pdf_card_net_pay),
                primaryValue = RupeeFormatter.format(data.totalNetPayPaise),
                primarySize = 14f,
                subLine = ctx.getString(
                    R.string.pdf_card_paid_pending,
                    RupeeFormatter.format(data.totalPaidPaise),
                    RupeeFormatter.format(data.totalPendingPaise),
                ),
                bgColor = palette.presentSurface,
                borderColor = palette.paddyGreen,
                borderWidth = 1.4f,
                valueColor = palette.paddyGreen,
            )

            cursorY += cardH + 8f
        }

        private fun drawSummaryCard(
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            label: String,
            primaryValue: String,
            primarySize: Float,
            subLine: String,
            bgColor: Int,
            borderColor: Int,
            borderWidth: Float,
            valueColor: Int,
        ) {
            canvas?.let { c ->
                val rect = RectF(left, top, left + width, top + height)
                fillPaint.color = bgColor
                c.drawRoundRect(rect, 7f, 7f, fillPaint)
                strokePaint.color = borderColor
                strokePaint.strokeWidth = borderWidth
                c.drawRoundRect(rect, 7f, 7f, strokePaint)

                val padX = 9f
                val innerW = width - padX * 2f
                val labelPaint = textPaint(size = 7.6f, color = palette.inkMuted, bold = true)
                val labelLayout = staticLayout(label, labelPaint, innerW, maxLines = 1)
                drawLayout(c, labelLayout, left + padX, top + 6f)

                val valPaint = textPaint(size = primarySize, color = valueColor, bold = true, tabular = true)
                val valLayout = staticLayout(primaryValue, valPaint, innerW, maxLines = 1)
                val valY = top + 19f + ((16f - valLayout.height).coerceAtLeast(0f) / 2f)
                drawLayout(c, valLayout, left + padX, valY)

                val subPaint = textPaint(size = 7.5f, color = palette.inkSecondary, bold = false, tabular = true)
                val subLayout = staticLayout(subLine, subPaint, innerW, maxLines = 1)
                drawLayout(c, subLayout, left + padX, top + height - subLayout.height - 5f)
            }
        }

        fun drawLegendStrip() {
            val h = 14f
            canvas?.let { c ->
                val paint = textPaint(size = 7.8f, color = palette.inkMuted, bold = false)
                c.drawText(ctx.getString(R.string.pdf_legend_line), MARGIN + 2f, cursorY + 10f, paint)
            }
            cursorY += h + 4f
        }

        // ---------------------------------------------------------------- Notebook Table

        fun drawTableHeader() {
            insideLedgerTable = true
            val headerH = 28f
            val top = cursorY
            canvas?.let { c ->
                fillPaint.color = palette.paperSubtle
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + headerH, fillPaint)

                // Outer top border
                strokePaint.color = palette.borderStrong
                strokePaint.strokeWidth = 1f
                c.drawLine(MARGIN, top, MARGIN + USABLE_WIDTH, top, strokePaint)

                val headerPaintLeft = textPaint(size = 7.8f, color = palette.inkSecondary, bold = true)
                val headerPaintCenter = textPaint(size = 7.8f, color = palette.inkSecondary, bold = true)
                val headerPaintRight = textPaint(size = 7.8f, color = palette.inkSecondary, bold = true)

                drawCellText(c, ctx.getString(R.string.pdf_col_serial), X_SERIAL, COL_SERIAL, top, headerH, headerPaintCenter, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                drawCellText(c, ctx.getString(R.string.pdf_col_worker), X_NAME + 5f, COL_NAME - 10f, top, headerH, headerPaintLeft, Layout.Alignment.ALIGN_NORMAL, maxLines = 2)

                // 7 weekday headers
                data.gridDays.forEachIndexed { idx, day ->
                    val dayX = X_DAYS_START + idx * COL_DAY
                    val isToday = day == data.today
                    if (isToday) {
                        fillPaint.color = palette.presentSurface
                        c.drawRect(dayX, top + 0.5f, dayX + COL_DAY, top + headerH - 0.5f, fillPaint)
                    }
                    val dayLabel = ctx.getString(DateFormatter.registerDayHeaderRes(day.dayOfWeek))
                    val dayPaint = textPaint(
                        size = 8.2f,
                        color = if (isToday) palette.paddyGreen else palette.inkPrimary,
                        bold = true,
                    )
                    drawCellText(c, dayLabel, dayX, COL_DAY, top, headerH, dayPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                }

                drawCellText(c, ctx.getString(R.string.pdf_col_days), X_TOTAL_DAYS, COL_TOTAL_DAYS - 4f, top, headerH, headerPaintRight, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
                drawCellText(c, ctx.getString(R.string.pdf_col_rate), X_RATE, COL_RATE - 4f, top, headerH, headerPaintRight, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 2)
                drawCellText(c, ctx.getString(R.string.pdf_col_wages), X_WAGES, COL_WAGES - 4f, top, headerH, headerPaintRight, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 2)
                drawCellText(c, ctx.getString(R.string.pdf_col_adjustments), X_ADJ + 2f, COL_ADJ - 6f, top, headerH, headerPaintRight, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 2)
                drawCellText(c, ctx.getString(R.string.pdf_col_net_pay), X_NET, COL_NET - 4f, top, headerH, headerPaintRight, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 2)
                drawCellText(c, ctx.getString(R.string.pdf_col_status), X_STATUS, COL_STATUS, top, headerH, headerPaintCenter, Layout.Alignment.ALIGN_CENTER, maxLines = 1)

                drawVerticalGridGuides(c, top, top + headerH, isHeader = true)

                // Ledger double rule under header
                strokePaint.color = palette.borderStrong
                strokePaint.strokeWidth = 1.1f
                c.drawLine(MARGIN, top + headerH, MARGIN + USABLE_WIDTH, top + headerH, strokePaint)
                strokePaint.strokeWidth = 0.7f
                c.drawLine(MARGIN, top + headerH + 2f, MARGIN + USABLE_WIDTH, top + headerH + 2f, strokePaint)
            }
            cursorY += headerH + 2.5f
        }

        fun drawGroupHeader(section: PdfGroupSection) {
            val h = 21f
            // Keep group header with at least its first worker row (avoid orphan group header at page bottom)
            ensureSpace(h + 26f, repeatTableHeader = true)
            val top = cursorY
            canvas?.let { c ->
                val accentColor = NaaleduColors.groupOrNeutral(section.groupColor).toArgb()
                fillPaint.color = palette.paperSubtle
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + h, fillPaint)

                // Left group color swatch bar
                fillPaint.color = accentColor
                c.drawRect(MARGIN, top, MARGIN + 4f, top + h, fillPaint)

                val groupTitle = section.groupName ?: ctx.getString(R.string.group_ungrouped)
                val countStr = ctx.resources.getQuantityString(
                    R.plurals.group_workers_count_plural,
                    section.rows.size,
                    section.rows.size,
                )
                val titlePaint = textPaint(size = 8.8f, color = accentColor, bold = true)
                c.drawText("$groupTitle  ($countStr)", MARGIN + 10f, top + 13.8f, titlePaint)

                // Subtle outer side borders + bottom rule
                drawOuterSideBorders(c, top, top + h)
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.7f
                c.drawLine(MARGIN, top + h, MARGIN + USABLE_WIDTH, top + h, strokePaint)
            }
            cursorY += h
        }

        fun drawWorkerRow(row: PdfWorkerRow, shaded: Boolean) {
            val namePaint = textPaint(size = 8.8f, color = palette.inkPrimary, bold = false)
            val nameLayout = staticLayout(row.workerName, namePaint, COL_NAME - 10f, maxLines = 2)

            val adjText = formatAdjustmentColumn(row)
            val adjPaint = textPaint(size = 7.4f, color = palette.inkSecondary, bold = false, tabular = true)
            val adjLayout = staticLayout(adjText, adjPaint, COL_ADJ - 8f, maxLines = 2, align = Layout.Alignment.ALIGN_OPPOSITE)

            val rowH = max(22f, max(nameLayout.height + 8f, adjLayout.height + 8f))
            ensureSpace(rowH, repeatTableHeader = true)

            val top = cursorY
            canvas?.let { c ->
                fillPaint.color = if (shaded) palette.paperCanvas else palette.cardWhite
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + rowH, fillPaint)

                // Serial #
                val serialPaint = textPaint(size = 8f, color = palette.inkMuted, bold = false, tabular = true)
                drawCellText(c, row.serialNumber.toString(), X_SERIAL, COL_SERIAL, top, rowH, serialPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)

                // Worker Name (full 1–2 lines, never clipped)
                drawLayout(c, nameLayout, X_NAME + 5f, top + (rowH - nameLayout.height) / 2f)

                // 7 Day cells
                row.dayMarks.forEachIndexed { idx, mark ->
                    val dayX = X_DAYS_START + idx * COL_DAY
                    val cellBg = when (mark) {
                        PdfDayMark.PRESENT -> palette.presentSurface
                        PdfDayMark.HALF -> palette.halfSurface
                        PdfDayMark.CONFLICT -> palette.warningSurface
                        PdfDayMark.ABSENT, PdfDayMark.FUTURE -> null
                    }
                    if (cellBg != null) {
                        fillPaint.color = cellBg
                        c.drawRect(dayX + 0.5f, top + 0.5f, dayX + COL_DAY - 0.5f, top + rowH - 0.5f, fillPaint)
                    }
                    val (glyph, glyphColor, isBold) = when (mark) {
                        PdfDayMark.PRESENT -> Triple("X", palette.paddyGreen, true)
                        PdfDayMark.HALF -> Triple("½", palette.halfInk, true)
                        PdfDayMark.CONFLICT -> Triple("!", palette.warningInk, true)
                        PdfDayMark.ABSENT -> Triple("–", palette.inkMuted, false)
                        PdfDayMark.FUTURE -> Triple("", palette.inkMuted, false)
                    }
                    if (glyph.isNotEmpty()) {
                        val markPaint = textPaint(size = 9f, color = glyphColor, bold = isBold)
                        drawCellText(c, glyph, dayX, COL_DAY, top, rowH, markPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                    }
                }

                // Days total
                val daysText = DayCountFormatter.fraction(row.halfDayUnits)
                val daysPaint = textPaint(
                    size = 8.6f,
                    color = if (row.halfDayUnits > 0) palette.inkPrimary else palette.inkMuted,
                    bold = row.halfDayUnits > 0,
                    tabular = true,
                )
                drawCellText(c, daysText, X_TOTAL_DAYS, COL_TOTAL_DAYS - 5f, top, rowH, daysPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                // Daily Rate
                val ratePaint = textPaint(
                    size = if (row.hasMidWeekWageChange) 7.4f else 8.2f,
                    color = if (row.hasMidWeekWageChange) palette.advanceInk else palette.inkSecondary,
                    bold = row.hasMidWeekWageChange,
                    tabular = true,
                )
                drawCellText(c, row.dailyRateDisplay, X_RATE + 2f, COL_RATE - 6f, top, rowH, ratePaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                // Wages
                val wagesStr = if (row.wagesPaise > 0L) RupeeFormatter.format(row.wagesPaise) else "—"
                val wagesPaint = textPaint(
                    size = 8.4f,
                    color = if (row.wagesPaise > 0L) palette.inkPrimary else palette.inkMuted,
                    bold = false,
                    tabular = true,
                )
                drawCellText(c, wagesStr, X_WAGES + 2f, COL_WAGES - 6f, top, rowH, wagesPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                // Extra / Cut / Adv
                drawLayout(c, adjLayout, X_ADJ + 3f, top + (rowH - adjLayout.height) / 2f)

                // Net Pay
                val netStr = if (row.netPayPaise > 0L || row.status == PdfWorkerPayStatus.PAID) {
                    RupeeFormatter.format(row.netPayPaise)
                } else {
                    "—"
                }
                val netColor = when {
                    row.status == PdfWorkerPayStatus.PAID -> palette.paddyGreen
                    row.netPayPaise > 0L -> palette.inkPrimary
                    else -> palette.inkMuted
                }
                val netPaint = textPaint(size = 8.8f, color = netColor, bold = true, tabular = true)
                drawCellText(c, netStr, X_NET + 2f, COL_NET - 6f, top, rowH, netPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                // Status pill
                drawStatusPill(c, row.status, X_STATUS, COL_STATUS, top, rowH)

                drawVerticalGridGuides(c, top, top + rowH, isHeader = false)

                // Horizontal hairline rule
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.55f
                c.drawLine(MARGIN, top + rowH, MARGIN + USABLE_WIDTH, top + rowH, strokePaint)
            }
            cursorY += rowH
        }

        fun drawGroupSubtotal(section: PdfGroupSection) {
            val groupLabel = section.groupName ?: ctx.getString(R.string.group_ungrouped)
            val labelText = ctx.getString(R.string.pdf_group_subtotal, groupLabel)
            val labelPaint = textPaint(size = 8.2f, color = palette.inkPrimary, bold = true)
            val labelLayout = staticLayout(labelText, labelPaint, COL_NAME - 10f, maxLines = 2)
            val h = max(22f, labelLayout.height + 8f)
            ensureSpace(h, repeatTableHeader = true)
            val top = cursorY
            canvas?.let { c ->
                fillPaint.color = palette.paperSubtle
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + h, fillPaint)

                drawLayout(c, labelLayout, X_NAME + 5f, top + (h - labelLayout.height) / 2f)

                val numPaint = textPaint(size = 8.2f, color = palette.inkPrimary, bold = true, tabular = true)
                drawCellText(c, DayCountFormatter.fraction(section.totalHalfDayUnits), X_TOTAL_DAYS, COL_TOTAL_DAYS - 5f, top, h, numPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
                drawCellText(c, RupeeFormatter.format(section.totalWagesPaise), X_WAGES + 2f, COL_WAGES - 6f, top, h, numPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                val netAdj = section.totalExtrasPaise - section.totalCutsPaise - section.totalAdvancesPaise
                val adjStr = if (netAdj == 0L) "—" else RupeeFormatter.formatSigned(netAdj, isCredit = netAdj > 0L)
                val adjPaint = textPaint(size = 7.8f, color = palette.inkSecondary, bold = true, tabular = true)
                drawCellText(c, adjStr, X_ADJ + 2f, COL_ADJ - 6f, top, h, adjPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                drawCellText(c, RupeeFormatter.format(section.totalNetPayPaise), X_NET + 2f, COL_NET - 6f, top, h, numPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                drawVerticalGridGuides(c, top, top + h, isHeader = false)
                strokePaint.color = palette.borderStrong
                strokePaint.strokeWidth = 0.8f
                c.drawLine(MARGIN, top + h, MARGIN + USABLE_WIDTH, top + h, strokePaint)
            }
            cursorY += h
        }

        fun drawGrandTotalRow() {
            val h = 26f
            ensureSpace(h + 4f, repeatTableHeader = true)
            val top = cursorY
            canvas?.let { c ->
                fillPaint.color = palette.presentSurface
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + h, fillPaint)

                // Bold Paddy Green accent rule above
                strokePaint.color = palette.paddyGreen
                strokePaint.strokeWidth = 1.5f
                c.drawLine(MARGIN, top, MARGIN + USABLE_WIDTH, top, strokePaint)

                val labelPaint = textPaint(size = 9f, color = palette.paddyGreen, bold = true)
                drawCellText(c, ctx.getString(R.string.pdf_grand_total), X_NAME + 5f, COL_NAME - 10f, top, h, labelPaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)

                // Daily totals ("People came") across 7 day columns
                val dayTotPaint = textPaint(size = 8.2f, color = palette.paddyGreen, bold = true, tabular = true)
                data.dailyTotalHalfUnits.forEachIndexed { idx, units ->
                    val day = data.gridDays.getOrNull(idx)
                    val display = if (day != null && (day.isAfter(data.week.end) || day.isAfter(data.today))) {
                        ""
                    } else {
                        DayCountFormatter.fraction(units)
                    }
                    if (display.isNotEmpty()) {
                        drawCellText(c, display, X_DAYS_START + idx * COL_DAY, COL_DAY, top, h, dayTotPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                    }
                }

                val totPaint = textPaint(size = 9f, color = palette.paddyGreen, bold = true, tabular = true)
                drawCellText(c, DayCountFormatter.fraction(data.totalHalfDayUnits), X_TOTAL_DAYS, COL_TOTAL_DAYS - 5f, top, h, totPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
                drawCellText(c, RupeeFormatter.format(data.totalWagesPaise), X_WAGES + 2f, COL_WAGES - 6f, top, h, totPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                val netAdj = data.totalExtrasPaise - data.totalCutsPaise - data.totalAdvancesPaise
                val adjStr = if (netAdj == 0L) "—" else RupeeFormatter.formatSigned(netAdj, isCredit = netAdj > 0L)
                val adjPaint = textPaint(size = 8.2f, color = palette.paddyGreen, bold = true, tabular = true)
                drawCellText(c, adjStr, X_ADJ + 2f, COL_ADJ - 6f, top, h, adjPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                drawCellText(c, RupeeFormatter.format(data.totalNetPayPaise), X_NET + 2f, COL_NET - 6f, top, h, totPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                val paidStr = "${data.paidWorkerCount}/${data.payableWorkerCount}"
                val statusPaint = textPaint(size = 8f, color = palette.paddyGreen, bold = true, tabular = true)
                drawCellText(c, paidStr, X_STATUS, COL_STATUS, top, h, statusPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)

                drawVerticalGridGuides(c, top, top + h, isHeader = true)

                // Double rule below Grand Total
                strokePaint.color = palette.paddyGreen
                strokePaint.strokeWidth = 1.2f
                c.drawLine(MARGIN, top + h, MARGIN + USABLE_WIDTH, top + h, strokePaint)
                strokePaint.strokeWidth = 0.8f
                c.drawLine(MARGIN, top + h + 2.2f, MARGIN + USABLE_WIDTH, top + h + 2.2f, strokePaint)
            }
            insideLedgerTable = false
            cursorY += h + 12f
        }

        fun drawEmptyTableRow() {
            val h = 34f
            ensureSpace(h, repeatTableHeader = true)
            val top = cursorY
            canvas?.let { c ->
                fillPaint.color = palette.cardWhite
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + h, fillPaint)
                val emptyPaint = textPaint(size = 9f, color = palette.inkMuted, bold = false)
                drawCellText(c, ctx.getString(R.string.reg_empty), MARGIN, USABLE_WIDTH, top, h, emptyPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.8f
                c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + h, strokePaint)
            }
            insideLedgerTable = false
            cursorY += h + 12f
        }

        // ---------------------------------------------------------------- Below-Table Sections

        fun drawConflictWarningBox() {
            insideLedgerTable = false
            val conflictList = data.conflicts.joinToString(", ") {
                "${it.workerName} (${DateFormatter.shortDate(it.date, language)})"
            }
            val title = ctx.getString(R.string.pdf_conflict_warning_title)
            val body = ctx.getString(R.string.pdf_conflict_warning_body, conflictList)

            val titlePaint = textPaint(size = 8.8f, color = palette.warningInk, bold = true)
            val bodyPaint = textPaint(size = 8.2f, color = palette.inkPrimary, bold = false)
            val innerW = USABLE_WIDTH - 24f
            val titleLayout = staticLayout(title, titlePaint, innerW, maxLines = 1)
            val bodyLayout = staticLayout(body, bodyPaint, innerW, maxLines = 6)
            val boxH = titleLayout.height + bodyLayout.height + 18f

            ensureSpace(boxH, repeatTableHeader = false)
            val top = cursorY
            canvas?.let { c ->
                val rect = RectF(MARGIN, top, MARGIN + USABLE_WIDTH, top + boxH)
                fillPaint.color = palette.warningSurface
                c.drawRoundRect(rect, 6f, 6f, fillPaint)
                strokePaint.color = palette.warningInk
                strokePaint.strokeWidth = 1.2f
                c.drawRoundRect(rect, 6f, 6f, strokePaint)

                drawLayout(c, titleLayout, MARGIN + 12f, top + 7f)
                drawLayout(c, bodyLayout, MARGIN + 12f, top + 10f + titleLayout.height)
            }
            cursorY += boxH + 10f
        }

        fun drawMoneyLogSection() {
            insideLedgerTable = false
            val headerBlockH = 38f
            ensureSpace(headerBlockH + 22f, repeatTableHeader = false)

            fun drawMoneyLogHeader() {
                val titleTop = cursorY
                canvas?.let { c ->
                    val titlePaint = textPaint(size = 9.4f, color = palette.inkPrimary, bold = true)
                    c.drawText(ctx.getString(R.string.pdf_money_log_title), MARGIN, titleTop + 11f, titlePaint)
                }
                cursorY += 16f

                val colH = 20f
                val top = cursorY
                canvas?.let { c ->
                    fillPaint.color = palette.paperSubtle
                    c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + colH, fillPaint)
                    strokePaint.color = palette.borderStrong
                    strokePaint.strokeWidth = 0.8f
                    c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + colH, strokePaint)

                    val hPaint = textPaint(size = 7.8f, color = palette.inkSecondary, bold = true)
                    drawCellText(c, ctx.getString(R.string.pdf_money_col_date), MONEY_X_DATE + 6f, MONEY_COL_DATE - 10f, top, colH, hPaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)
                    drawCellText(c, ctx.getString(R.string.pdf_money_col_worker), MONEY_X_WORKER + 6f, MONEY_COL_WORKER - 10f, top, colH, hPaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)
                    drawCellText(c, ctx.getString(R.string.pdf_money_col_type), MONEY_X_TYPE + 6f, MONEY_COL_TYPE - 10f, top, colH, hPaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)
                    drawCellText(c, ctx.getString(R.string.pdf_money_col_amount), MONEY_X_AMOUNT, MONEY_COL_AMOUNT - 6f, top, colH, hPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
                    drawCellText(c, ctx.getString(R.string.pdf_money_col_note), MONEY_X_NOTE + 8f, MONEY_COL_NOTE - 12f, top, colH, hPaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)
                }
                cursorY += colH
            }

            drawMoneyLogHeader()

            data.moneyLog.forEachIndexed { idx, item ->
                val reasonLabel = item.reason?.let { ctx.getString(DateFormatter.reasonRes(it)) }
                val fullNote = when {
                    !reasonLabel.isNullOrBlank() && !item.note.isNullOrBlank() -> "$reasonLabel — ${item.note}"
                    !reasonLabel.isNullOrBlank() -> reasonLabel
                    !item.note.isNullOrBlank() -> item.note
                    else -> "—"
                }
                val workerPaint = textPaint(size = 8.2f, color = palette.inkPrimary, bold = false)
                val notePaint = textPaint(size = 8f, color = palette.inkSecondary, bold = false)
                val workerLayout = staticLayout(item.workerName, workerPaint, MONEY_COL_WORKER - 12f, maxLines = 2)
                val noteLayout = staticLayout(fullNote, notePaint, MONEY_COL_NOTE - 16f, maxLines = 2)
                val rowH = max(20f, max(workerLayout.height + 6f, noteLayout.height + 6f))

                if (cursorY + rowH > CONTENT_BOTTOM) {
                    finishCurrentPage()
                    beginPage()
                    drawContinuationHeader()
                    drawMoneyLogHeader()
                }

                val top = cursorY
                canvas?.let { c ->
                    fillPaint.color = if (idx % 2 == 1) palette.paperCanvas else palette.cardWhite
                    c.drawRect(MARGIN, top, MARGIN + USABLE_WIDTH, top + rowH, fillPaint)

                    val datePaint = textPaint(size = 8f, color = palette.inkSecondary, bold = false, tabular = true)
                    drawCellText(c, DateFormatter.shortDate(item.date, language), MONEY_X_DATE + 6f, MONEY_COL_DATE - 10f, top, rowH, datePaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)

                    drawLayout(c, workerLayout, MONEY_X_WORKER + 6f, top + (rowH - workerLayout.height) / 2f)

                    val (typeLabel, typeColor) = when (item.type) {
                        MoneyType.EXTRA -> ctx.getString(R.string.money_type_extra) to palette.paddyGreen
                        MoneyType.CUT -> ctx.getString(R.string.money_type_cut) to palette.cutInk
                        MoneyType.ADVANCE -> ctx.getString(R.string.money_type_advance) to palette.advanceInk
                    }
                    val typePaint = textPaint(size = 8f, color = typeColor, bold = true)
                    drawCellText(c, typeLabel, MONEY_X_TYPE + 6f, MONEY_COL_TYPE - 10f, top, rowH, typePaint, Layout.Alignment.ALIGN_NORMAL, maxLines = 1)

                    val amtText = RupeeFormatter.formatSigned(item.amountPaise, isCredit = item.type == MoneyType.EXTRA)
                    val amtPaint = textPaint(size = 8.4f, color = typeColor, bold = true, tabular = true)
                    drawCellText(c, amtText, MONEY_X_AMOUNT, MONEY_COL_AMOUNT - 6f, top, rowH, amtPaint, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)

                    drawLayout(c, noteLayout, MONEY_X_NOTE + 8f, top + (rowH - noteLayout.height) / 2f)

                    drawOuterSideBorders(c, top, top + rowH)
                    strokePaint.color = palette.borderHairline
                    strokePaint.strokeWidth = 0.55f
                    c.drawLine(MARGIN, top + rowH, MARGIN + USABLE_WIDTH, top + rowH, strokePaint)
                }
                cursorY += rowH
            }
            cursorY += 10f
        }

        fun drawAuditAndFootnotes() {
            insideLedgerTable = false
            val lines = mutableListOf<String>()
            if (data.paidAuditEntries.isNotEmpty()) {
                val paidSummary = data.paidAuditEntries.joinToString(", ") { (workerName, byName) ->
                    ctx.getString(R.string.pdf_audit_paid_item, workerName, byName)
                }
                lines += "${ctx.getString(R.string.pdf_audit_paid_prefix).trimEnd()} $paidSummary"
            }
            if (data.hasAnyMidWeekWageChange) {
                lines += ctx.getString(R.string.pdf_wage_change_footnote)
            }
            if (lines.isEmpty()) return

            val notePaint = textPaint(size = 8f, color = palette.inkSecondary, bold = false)
            val layouts = lines.map { staticLayout(it, notePaint, USABLE_WIDTH - 20f, maxLines = 6) }
            val boxH = layouts.sumOf { it.height + 4 } + 14f

            ensureSpace(boxH, repeatTableHeader = false)
            val top = cursorY
            canvas?.let { c ->
                val rect = RectF(MARGIN, top, MARGIN + USABLE_WIDTH, top + boxH)
                fillPaint.color = palette.paperCanvas
                c.drawRoundRect(rect, 6f, 6f, fillPaint)
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.8f
                c.drawRoundRect(rect, 6f, 6f, strokePaint)

                var y = top + 7f
                layouts.forEach { layout ->
                    drawLayout(c, layout, MARGIN + 10f, y)
                    y += layout.height + 4f
                }
            }
            cursorY += boxH + 10f
        }

        fun drawSignOffLine() {
            insideLedgerTable = false
            val h = 26f
            ensureSpace(h, repeatTableHeader = false)
            val baseline = cursorY + 18f
            canvas?.let { c ->
                val labelPaint = textPaint(size = 8.4f, color = palette.inkSecondary, bold = true)
                val checkedLabel = "${ctx.getString(R.string.pdf_signoff_checked)}:"
                val dateLabel = "${ctx.getString(R.string.pdf_signoff_date)}:"

                c.drawText(checkedLabel, MARGIN + 2f, baseline, labelPaint)
                val checkedW = labelPaint.measureText(checkedLabel)
                strokePaint.color = palette.borderStrong
                strokePaint.strokeWidth = 0.8f
                val sigLineStart = MARGIN + checkedW + 10f
                val sigLineEnd = sigLineStart + 190f
                c.drawLine(sigLineStart, baseline + 2f, sigLineEnd, baseline + 2f, strokePaint)

                val dateStart = sigLineEnd + 34f
                c.drawText(dateLabel, dateStart, baseline, labelPaint)
                val dateW = labelPaint.measureText(dateLabel)
                val dateLineStart = dateStart + dateW + 10f
                c.drawLine(dateLineStart, baseline + 2f, dateLineStart + 130f, baseline + 2f, strokePaint)
            }
            cursorY += h
        }

        private fun drawFooter() {
            canvas?.let { c ->
                val ruleY = PAGE_HEIGHT - MARGIN - 13f
                strokePaint.color = palette.borderHairline
                strokePaint.strokeWidth = 0.7f
                c.drawLine(MARGIN, ruleY, MARGIN + USABLE_WIDTH, ruleY, strokePaint)

                val leftPaint = textPaint(size = 7.6f, color = palette.inkMuted, bold = false)
                val leftText = "${ctx.getString(R.string.pdf_footer_brand)}  •  $farmTitleText  •  $weekRangeText"
                c.drawText(leftText, MARGIN, ruleY + 11f, leftPaint)

                val rightPaint = textPaint(size = 7.6f, color = palette.inkMuted, bold = true, align = Paint.Align.RIGHT, tabular = true)
                val pageText = ctx.getString(R.string.pdf_footer_page, pageNumber, max(totalPages, pageNumber))
                c.drawText(pageText, MARGIN + USABLE_WIDTH, ruleY + 11f, rightPaint)
            }
        }

        // ---------------------------------------------------------------- Drawing Helpers

        private fun formatAdjustmentColumn(row: PdfWorkerRow): String {
            val parts = mutableListOf<String>()
            if (row.extrasPaise > 0L) parts += "+${RupeeFormatter.format(row.extrasPaise)}"
            if (row.cutsPaise > 0L) parts += "−${RupeeFormatter.format(row.cutsPaise)}"
            if (row.advancesPaise > 0L) parts += "−${RupeeFormatter.format(row.advancesPaise)}"
            if (row.carriedInPaise > 0L) parts += ctx.getString(R.string.pdf_carried_in_tag, RupeeFormatter.format(row.carriedInPaise))
            if (row.adjustmentPaise != 0L) {
                parts += ctx.getString(
                    R.string.pdf_adj_tag,
                    RupeeFormatter.formatSigned(row.adjustmentPaise, isCredit = row.adjustmentPaise > 0L),
                )
            }
            if (parts.isEmpty()) return "—"
            return if (parts.size <= 2) {
                parts.joinToString(" / ")
            } else {
                parts.take(2).joinToString(" / ") + "\n" + parts.drop(2).joinToString(" / ")
            }
        }

        private fun drawStatusPill(
            c: Canvas,
            status: PdfWorkerPayStatus,
            colX: Float,
            colW: Float,
            rowTop: Float,
            rowH: Float,
        ) {
            if (status == PdfWorkerPayStatus.NONE) {
                val p = textPaint(size = 8f, color = palette.inkMuted, bold = false)
                drawCellText(c, "—", colX, colW, rowTop, rowH, p, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                return
            }
            val (label, bgColor, inkColor) = when (status) {
                PdfWorkerPayStatus.PAID -> Triple(ctx.getString(R.string.pdf_status_paid), palette.presentSurface, palette.paddyGreen)
                PdfWorkerPayStatus.PENDING -> Triple(ctx.getString(R.string.pdf_status_pending), palette.advanceSurface, palette.advanceInk)
                PdfWorkerPayStatus.CONFLICT -> Triple(ctx.getString(R.string.pdf_status_conflict), palette.warningSurface, palette.warningInk)
                PdfWorkerPayStatus.NONE -> Triple("—", palette.absentSurface, palette.absentInk)
            }
            val pillW = colW - 8f
            val pillH = 14.5f
            val left = colX + 4f
            val top = rowTop + (rowH - pillH) / 2f
            val rect = RectF(left, top, left + pillW, top + pillH)
            fillPaint.color = bgColor
            c.drawRoundRect(rect, 4f, 4f, fillPaint)
            strokePaint.color = inkColor
            strokePaint.strokeWidth = 0.55f
            c.drawRoundRect(rect, 4f, 4f, strokePaint)

            val pillFontSize = if (language == AppLanguage.TAMIL) 6.4f else 7f
            val pillPaint = textPaint(size = pillFontSize, color = inkColor, bold = true)
            drawCellText(c, label, left + 2f, pillW - 4f, top, pillH, pillPaint, Layout.Alignment.ALIGN_CENTER, maxLines = 1)
        }

        private fun drawOuterSideBorders(c: Canvas, top: Float, bottom: Float) {
            strokePaint.color = palette.borderHairline
            strokePaint.strokeWidth = 0.7f
            c.drawLine(MARGIN, top, MARGIN, bottom, strokePaint)
            c.drawLine(MARGIN + USABLE_WIDTH, top, MARGIN + USABLE_WIDTH, bottom, strokePaint)
        }

        private fun drawVerticalGridGuides(c: Canvas, top: Float, bottom: Float, isHeader: Boolean) {
            drawOuterSideBorders(c, top, bottom)

            strokePaint.color = palette.borderHairline
            strokePaint.strokeWidth = if (isHeader) 0.65f else 0.45f
            c.drawLine(X_NAME, top, X_NAME, bottom, strokePaint)
            for (i in 1..6) {
                val x = X_DAYS_START + i * COL_DAY
                c.drawLine(x, top, x, bottom, strokePaint)
            }
            c.drawLine(X_TOTAL_DAYS, top, X_TOTAL_DAYS, bottom, strokePaint)
            c.drawLine(X_RATE, top, X_RATE, bottom, strokePaint)
            c.drawLine(X_WAGES, top, X_WAGES, bottom, strokePaint)
            c.drawLine(X_ADJ, top, X_ADJ, bottom, strokePaint)
            c.drawLine(X_NET, top, X_NET, bottom, strokePaint)
            c.drawLine(X_STATUS, top, X_STATUS, bottom, strokePaint)

            // Signature crimson vertical notebook margin line separating Worker Name & 7 day columns
            strokePaint.color = palette.crimsonMargin
            strokePaint.strokeWidth = 1.25f
            c.drawLine(X_DAYS_START, top, X_DAYS_START, bottom, strokePaint)
        }

        private fun textPaint(
            size: Float,
            color: Int,
            bold: Boolean,
            align: Paint.Align = Paint.Align.LEFT,
            tabular: Boolean = false,
        ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) fonts.bold else fonts.regular
            textAlign = align
            if (tabular) {
                fontFeatureSettings = "tnum"
            }
        }

        private fun staticLayout(
            text: String,
            paint: TextPaint,
            width: Float,
            maxLines: Int,
            align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        ): StaticLayout {
            val safeWidth = max(1, ceil(width.toDouble()).toInt())
            return StaticLayout.Builder
                .obtain(text, 0, text.length, paint, safeWidth)
                .setAlignment(align)
                .setIncludePad(false)
                .setLineSpacing(1.5f, 1f)
                .setMaxLines(maxLines)
                .build()
        }

        private fun drawLayout(c: Canvas, layout: StaticLayout, x: Float, y: Float) {
            c.save()
            c.translate(x, y)
            layout.draw(c)
            c.restore()
        }

        private fun drawCellText(
            c: Canvas,
            text: String,
            x: Float,
            width: Float,
            cellTop: Float,
            cellHeight: Float,
            paint: TextPaint,
            align: Layout.Alignment,
            maxLines: Int,
        ) {
            val layout = staticLayout(text, paint, width, maxLines = maxLines, align = align)
            val y = cellTop + (cellHeight - layout.height) / 2f
            drawLayout(c, layout, x, y)
        }
    }

    private data class PdfFonts(
        val regular: Typeface,
        val bold: Typeface,
    )

    private data class PdfPalette(
        val paddyGreen: Int,
        val presentSurface: Int,
        val halfInk: Int,
        val halfSurface: Int,
        val cutInk: Int,
        val advanceInk: Int,
        val advanceSurface: Int,
        val warningInk: Int,
        val warningSurface: Int,
        val paperCanvas: Int,
        val cardWhite: Int,
        val paperSubtle: Int,
        val borderHairline: Int,
        val borderStrong: Int,
        val inkPrimary: Int,
        val inkSecondary: Int,
        val inkMuted: Int,
        val absentSurface: Int,
        val absentInk: Int,
        val crimsonMargin: Int,
    ) {
        companion object {
            fun fromDesignSystem(): PdfPalette = PdfPalette(
                paddyGreen = NaaleduColors.PresentInk.toArgb(),
                presentSurface = NaaleduColors.PresentSurface.toArgb(),
                halfInk = NaaleduColors.HalfInk.toArgb(),
                halfSurface = NaaleduColors.HalfSurface.toArgb(),
                cutInk = NaaleduColors.CutInk.toArgb(),
                advanceInk = NaaleduColors.AdvanceInk.toArgb(),
                advanceSurface = NaaleduColors.AdvanceSurface.toArgb(),
                warningInk = NaaleduColors.WarningInk.toArgb(),
                warningSurface = NaaleduColors.WarningSurface.toArgb(),
                paperCanvas = NaaleduColors.PaperCanvas.toArgb(),
                cardWhite = NaaleduColors.CardSurface.toArgb(),
                paperSubtle = NaaleduColors.PaperSubtle.toArgb(),
                borderHairline = NaaleduColors.BorderHairline.toArgb(),
                borderStrong = NaaleduColors.BorderStrong.toArgb(),
                inkPrimary = NaaleduColors.InkPrimary.toArgb(),
                inkSecondary = NaaleduColors.InkSecondary.toArgb(),
                inkMuted = NaaleduColors.InkMuted.toArgb(),
                absentSurface = NaaleduColors.AbsentSurface.toArgb(),
                absentInk = NaaleduColors.AbsentInk.toArgb(),
                crimsonMargin = NaaleduColors.CutInk.copy(alpha = 0.45f).toArgb(),
            )
        }
    }

    private fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    private fun loadFonts(context: Context, language: AppLanguage): PdfFonts {
        val primaryRes = if (language == AppLanguage.TAMIL) R.font.noto_sans_tamil else R.font.plus_jakarta_sans
        val fallbackRes = if (language == AppLanguage.TAMIL) R.font.plus_jakarta_sans else R.font.noto_sans_tamil

        // API 29+ CustomFallbackBuilder merges bundled Plus Jakarta Sans + Noto Sans Tamil so
        // Tamil worker names shape cleanly even when the UI language is English (and vice versa).
        val mergedRegular = runCatching {
            val primaryFamily = FontFamily.Builder(
                Font.Builder(context.resources, primaryRes)
                    .setWeight(FontStyle.FONT_WEIGHT_NORMAL)
                    .setFontVariationSettings("'wght' 450")
                    .build(),
            ).build()
            val fallbackFamily = FontFamily.Builder(
                Font.Builder(context.resources, fallbackRes)
                    .setWeight(FontStyle.FONT_WEIGHT_NORMAL)
                    .setFontVariationSettings("'wght' 450")
                    .build(),
            ).build()
            Typeface.CustomFallbackBuilder(primaryFamily)
                .addCustomFallback(fallbackFamily)
                .setStyle(FontStyle(FontStyle.FONT_WEIGHT_NORMAL, FontStyle.FONT_SLANT_UPRIGHT))
                .build()
        }.getOrElse {
            runCatching { ResourcesCompat.getFont(context, primaryRes) }.getOrNull() ?: Typeface.DEFAULT
        }

        val mergedBold = runCatching {
            val primaryFamily = FontFamily.Builder(
                Font.Builder(context.resources, primaryRes)
                    .setWeight(FontStyle.FONT_WEIGHT_BOLD)
                    .setFontVariationSettings("'wght' 700")
                    .build(),
            ).build()
            val fallbackFamily = FontFamily.Builder(
                Font.Builder(context.resources, fallbackRes)
                    .setWeight(FontStyle.FONT_WEIGHT_BOLD)
                    .setFontVariationSettings("'wght' 700")
                    .build(),
            ).build()
            Typeface.CustomFallbackBuilder(primaryFamily)
                .addCustomFallback(fallbackFamily)
                .setStyle(FontStyle(FontStyle.FONT_WEIGHT_BOLD, FontStyle.FONT_SLANT_UPRIGHT))
                .build()
        }.getOrElse {
            Typeface.create(mergedRegular, Typeface.BOLD)
        }

        return PdfFonts(regular = mergedRegular, bold = mergedBold)
    }

    private fun renderLogoBitmap(context: Context): Bitmap? = runCatching {
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_naaledu_logo) ?: return null
        val sizePx = 192
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(c)
        bmp
    }.getOrNull()

    companion object {
        // A4 Landscape in PostScript points (72 pt/inch)
        const val PAGE_WIDTH: Int = 842
        const val PAGE_HEIGHT: Int = 595
        private const val MARGIN: Float = 28f
        private const val USABLE_WIDTH: Float = PAGE_WIDTH - MARGIN * 2f // 786f
        private const val FOOTER_RESERVE: Float = 20f
        private const val CONTENT_BOTTOM: Float = PAGE_HEIGHT - MARGIN - FOOTER_RESERVE // 547f

        // 9-column ledger widths (sum == 786f exactly)
        private const val COL_SERIAL: Float = 24f
        private const val COL_NAME: Float = 172f
        private const val COL_DAY: Float = 28f // × 7 = 196f
        private const val COL_TOTAL_DAYS: Float = 44f
        private const val COL_RATE: Float = 64f
        private const val COL_WAGES: Float = 68f
        private const val COL_ADJ: Float = 82f
        private const val COL_NET: Float = 72f
        private const val COL_STATUS: Float = 64f

        private const val X_SERIAL: Float = MARGIN
        private const val X_NAME: Float = X_SERIAL + COL_SERIAL
        private const val X_DAYS_START: Float = X_NAME + COL_NAME
        private const val X_TOTAL_DAYS: Float = X_DAYS_START + COL_DAY * 7f
        private const val X_RATE: Float = X_TOTAL_DAYS + COL_TOTAL_DAYS
        private const val X_WAGES: Float = X_RATE + COL_RATE
        private const val X_ADJ: Float = X_WAGES + COL_WAGES
        private const val X_NET: Float = X_ADJ + COL_ADJ
        private const val X_STATUS: Float = X_NET + COL_NET

        // Money log table widths (sum == 786f exactly)
        private const val MONEY_COL_DATE: Float = 78f
        private const val MONEY_COL_WORKER: Float = 172f
        private const val MONEY_COL_TYPE: Float = 86f
        private const val MONEY_COL_AMOUNT: Float = 88f
        private const val MONEY_COL_NOTE: Float = USABLE_WIDTH - MONEY_COL_DATE - MONEY_COL_WORKER - MONEY_COL_TYPE - MONEY_COL_AMOUNT // 362f

        private const val MONEY_X_DATE: Float = MARGIN
        private const val MONEY_X_WORKER: Float = MONEY_X_DATE + MONEY_COL_DATE
        private const val MONEY_X_TYPE: Float = MONEY_X_WORKER + MONEY_COL_WORKER
        private const val MONEY_X_AMOUNT: Float = MONEY_X_TYPE + MONEY_COL_TYPE
        private const val MONEY_X_NOTE: Float = MONEY_X_AMOUNT + MONEY_COL_AMOUNT
    }
}
