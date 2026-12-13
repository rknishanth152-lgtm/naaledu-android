package com.naaledu.app.core.pdf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.engine.PayCalculator
import com.naaledu.app.domain.engine.PayInput
import com.naaledu.app.domain.engine.WageResolver
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Group
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MemberMark
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.MoneyReason
import com.naaledu.app.domain.model.MoneyType
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WeeklyLedgerPdfGeneratorTest {

    private val farmId = "farm-pdf-1"
    private val sun = LocalDate.of(2026, 12, 13)
    private val sat = LocalDate.of(2026, 12, 19)
    private val week = WeekPeriod(sun, sat)
    private val ammaUid = "uid-amma"
    private val appaUid = "uid-appa"

    private fun buildHeavySampleDataset(): SampleDataset {
        val groups = listOf(
            Group("g-east", farmId, "கிழக்கு தோட்டம்", GroupColor.VIOLET, active = true),
            Group("g-west", farmId, "மேற்கு வயல்", GroupColor.TEAL, active = true),
            Group("g-orchard", farmId, "தென்னந்தோப்பு", GroupColor.BRONZE, active = true),
        )

        val tamilNames = listOf(
            "அழகர்சாமி",
            "செல்லக்கண்ணு",
            "செல்லம்மாள்",
            "ஆண்டிச்சாமி",
            "முத்துலட்சுமி",
            "சுப்பிரமணியன்",
            "கருப்பசாமி",
            "பழனியம்மாள்",
            "வேலுச்சாமி",
            "மீனாட்சி சுந்தரம்",
            "கண்ணமணி",
            "தங்கராஜ்",
            "மாரியம்மாள்",
            "ராமசாமி",
            "லட்சுமி நாராயணன்",
            "சின்னத்துரை",
            "பூங்கொடி",
            "மணிகண்டன்",
            "செல்வராணி",
            "கணேசன்",
            "பாண்டியம்மாள்",
            "முருகேசன்",
            "வள்ளியம்மாள்",
            "நடராஜன்",
            "கலைச்செல்வி",
            "சரவணன்",
        )

        val workers = mutableListOf<Worker>()
        tamilNames.forEachIndexed { idx, name ->
            val groupId = when {
                idx < 8 -> "g-east"
                idx < 16 -> "g-west"
                idx < 22 -> "g-orchard"
                else -> null // ungrouped
            }
            val wage = when {
                idx == 0 -> 50_000L // mid-week change: ₹400 -> ₹500
                idx == 1 -> 45_100L // odd rupee half-day test: ₹451 / 2 = ₹225.50
                idx % 2 == 0 -> 45_000L
                else -> 40_000L
            }
            workers += Worker(
                id = "w$idx",
                farmId = farmId,
                name = name,
                gender = if (idx % 2 == 0) Gender.MAN else Gender.WOMAN,
                groupId = groupId,
                dailyWagePaise = wage,
                status = WorkerStatus.ACTIVE,
            )
        }
        // Inactive worker WITH attendance in this week (must appear in PDF)
        workers += Worker(
            id = "w-inactive-worked",
            farmId = farmId,
            name = "பழைய பணியாளர்",
            gender = Gender.MAN,
            groupId = "g-east",
            dailyWagePaise = 40_000L,
            status = WorkerStatus.NOT_COMING,
        )
        // Inactive worker WITHOUT any activity in this week (must NOT appear in PDF)
        workers += Worker(
            id = "w-inactive-idle",
            farmId = farmId,
            name = "வராத பழைய ஆள்",
            gender = Gender.MAN,
            groupId = "g-east",
            dailyWagePaise = 40_000L,
            status = WorkerStatus.NOT_COMING,
        )

        // Mid-week wage change for w0: ₹400 from Sun..Tue, ₹500 from Wed..Sat
        val wageHistory = listOf(
            WorkerWageHistory("w0_2026-12-01_1000", farmId, "w0", 40_000L, LocalDate.of(2026, 12, 1)),
            WorkerWageHistory("w0_2026-12-16_2000", farmId, "w0", 50_000L, sun.plusDays(3)),
        )

        val attendance = mutableListOf<Attendance>()
        // Active workers 0..24 have attendance; worker 25 is active with 0 days (still included as muster roll)
        for (idx in 0..24) {
            val wid = "w$idx"
            for (d in 0L..5L) {
                val date = sun.plusDays(d)
                val marks = when {
                    idx == 2 && d == 2L -> mapOf(
                        ammaUid to MemberMark(AttendanceMark.PRESENT, 1_000L),
                        appaUid to MemberMark(AttendanceMark.HALF, 2_000L),
                    ) // Unresolved conflict!
                    idx == 1 && d == 1L -> mapOf(ammaUid to MemberMark(AttendanceMark.HALF, 1_000L)) // Odd-rupee half day!
                    d == 5L && idx % 3 == 0 -> mapOf(ammaUid to MemberMark(AttendanceMark.HALF, 1_000L))
                    d == 0L && idx % 4 == 0 -> continue // Absent Sunday
                    else -> mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, 1_000L))
                }
                attendance += Attendance(farmId = farmId, workerId = wid, date = date, marks = marks)
            }
        }
        // Inactive worker worked 2 days
        attendance += Attendance(farmId, "w-inactive-worked", sun.plusDays(1), mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, 1_000L)))
        attendance += Attendance(farmId, "w-inactive-worked", sun.plusDays(2), mapOf(ammaUid to MemberMark(AttendanceMark.PRESENT, 1_000L)))

        val moneyEntries = listOf(
            MoneyEntry("m1", farmId, "w0", sun.plusDays(1), MoneyType.EXTRA, 10_000L, MoneyReason.OVERTIME, "பம்ப் வேலை", ammaUid, 1_000L),
            MoneyEntry("m2", farmId, "w0", sun.plusDays(3), MoneyType.ADVANCE, 50_000L, MoneyReason.FAMILY_NEED, "வீட்டு செலவு", ammaUid, 2_000L),
            MoneyEntry("m3", farmId, "w1", sun.plusDays(2), MoneyType.CUT, 5_000L, MoneyReason.CAME_LATE, "தாமதம்", appaUid, 3_000L),
            MoneyEntry("m4", farmId, "w3", sun.plusDays(4), MoneyType.EXTRA, 15_000L, MoneyReason.BONUS, "நல்ல வேலை", ammaUid, 4_000L),
        )

        // Compute exact paid settlement for w0 and w1 via PayCalculator so test mirrors production
        val calc = PayCalculator(WageResolver(wageHistory))
        fun makePaidSettlement(worker: Worker, paidByUid: String): Settlement {
            val marks = attendance.filter { it.workerId == worker.id && it.date in week }
                .associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
            val bd = calc.calculate(PayInput(worker, week, marks, moneyEntries.filter { it.workerId == worker.id }))
            return PayCalculator.toSettlement(bd, farmId, paidByUid, 10_000L)
        }

        val settlements = listOf(
            makePaidSettlement(workers[0], ammaUid),
            makePaidSettlement(workers[1], appaUid),
        )

        return SampleDataset(
            workers = workers,
            groups = groups,
            attendance = attendance,
            moneyEntries = moneyEntries,
            settlements = settlements,
            wageHistory = wageHistory,
        )
    }

    private data class SampleDataset(
        val workers: List<Worker>,
        val groups: List<Group>,
        val attendance: List<Attendance>,
        val moneyEntries: List<MoneyEntry>,
        val settlements: List<Settlement>,
        val wageHistory: List<WorkerWageHistory>,
    )

    @Test
    fun weeklyLedgerPdfData_matchesPayCalculatorTotalsExactly_andRespectsRosterRules() {
        val ds = buildHeavySampleDataset()
        val data = WeeklyLedgerPdfDataBuilder.build(
            farmName = "தெற்கு தோட்டம்",
            week = week,
            settleDay = DayOfWeek.SATURDAY,
            today = sat,
            workers = ds.workers,
            groups = ds.groups,
            attendance = ds.attendance,
            moneyEntries = ds.moneyEntries,
            settlements = ds.settlements,
            wageHistory = ds.wageHistory,
            memberNameOf = { if (it == ammaUid) "R Kavitha" else "Appa" },
            generatedAtEpochMs = 1_765_900_000_000L,
        )

        // 26 active + 1 inactive with activity = 27 workers (idle inactive excluded)
        assertEquals(27, data.totalWorkers)
        val allRows = data.sections.flatMap { it.rows }
        assertTrue(allRows.any { it.workerId == "w25" && it.halfDayUnits == 0 && it.status == PdfWorkerPayStatus.NONE })
        assertTrue(allRows.any { it.workerId == "w-inactive-worked" })
        assertFalse(allRows.any { it.workerId == "w-inactive-idle" })

        // Mid-week wage change formatted clearly & flagged
        val w0Row = allRows.first { it.workerId == "w0" }
        assertTrue(w0Row.hasMidWeekWageChange)
        assertEquals("₹400→500*", w0Row.dailyRateDisplay)
        assertTrue(data.hasAnyMidWeekWageChange)
        assertEquals(PdfWorkerPayStatus.PAID, w0Row.status)

        // Conflict detected on w2
        val w2Row = allRows.first { it.workerId == "w2" }
        assertEquals(PdfWorkerPayStatus.CONFLICT, w2Row.status)
        assertEquals(1, data.conflicts.size)
        assertEquals("செல்லம்மாள்", data.conflicts.first().workerName)

        // Exact PayCalculator parity across every single worker
        val calc = PayCalculator(WageResolver(ds.wageHistory))
        var expectedWages = 0L
        var expectedExtras = 0L
        var expectedCuts = 0L
        var expectedAdv = 0L
        var expectedNet = 0L

        for (row in allRows) {
            val worker = ds.workers.first { it.id == row.workerId }
            val marks = ds.attendance.filter { it.workerId == worker.id && it.date in week }
                .associate { it.date to ConflictResolver.evaluate(it).effectiveMark }
            val bd = calc.calculate(PayInput(worker, week, marks, ds.moneyEntries.filter { it.workerId == worker.id }))
            assertEquals("Wages mismatch for ${worker.name}", bd.wagesPaise, row.wagesPaise)
            assertEquals("Net pay mismatch for ${worker.name}", bd.toPayPaise, row.netPayPaise)
            expectedWages += bd.wagesPaise
            expectedExtras += bd.extrasPaise
            expectedCuts += bd.cutsPaise
            expectedAdv += bd.advancesPaise
            expectedNet += bd.toPayPaise
        }

        assertEquals(expectedWages, data.totalWagesPaise)
        assertEquals(expectedExtras, data.totalExtrasPaise)
        assertEquals(expectedCuts, data.totalCutsPaise)
        assertEquals(expectedAdv, data.totalAdvancesPaise)
        assertEquals(expectedNet, data.totalNetPayPaise)
        assertEquals(data.totalNetPayPaise, data.totalPaidPaise + data.totalPendingPaise)
        assertEquals(2, data.paidWorkerCount)
        assertEquals(4, data.moneyLog.size)
    }

    @Test
    fun generate_multiGroup27Workers_producesValidMultiPagePdfInEnglishAndTamil() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val generator = WeeklyLedgerPdfGenerator(app)
        val ds = buildHeavySampleDataset()
        val data = WeeklyLedgerPdfDataBuilder.build(
            farmName = "தெற்கு தோட்டம் / South Farm",
            week = week,
            settleDay = DayOfWeek.SATURDAY,
            today = sat,
            workers = ds.workers,
            groups = ds.groups,
            attendance = ds.attendance,
            moneyEntries = ds.moneyEntries,
            settlements = ds.settlements,
            wageHistory = ds.wageHistory,
            memberNameOf = { if (it == ammaUid) "R Kavitha" else "Appa" },
            generatedAtEpochMs = 1_765_900_000_000L,
        )

        val outDir = File(app.cacheDir, "pdf_test_out").apply { mkdirs() }
        val enFile = File(outDir, "weekly_en.pdf")
        val taFile = File(outDir, "weekly_ta.pdf")

        // Render via real Skia + HarfBuzz Canvas + valid PDF-1.4 serializer (Robolectric's
        // native PdfDocument JNI binding is unimplemented on JVM; real Android devices use
        // AndroidPdfDocumentSink directly via WeeklyLedgerPdfGenerator.generate).
        val enSink = SkiaPdfTestSink(scale = 2f)
        val taSink = SkiaPdfTestSink(scale = 2f)

        val enInfo = generator.generateWithSink(data, AppLanguage.ENGLISH, enFile) { enSink }
        val taInfo = generator.generateWithSink(data, AppLanguage.TAMIL, taFile) { taSink }

        assertTrue("English PDF must span multiple pages for 27 workers (got ${enInfo.pageCount})", enInfo.pageCount >= 2)
        assertTrue("Tamil PDF must span multiple pages for 27 workers (got ${taInfo.pageCount})", taInfo.pageCount >= 2)
        assertEquals(enInfo.pageCount, enSink.renderedPages.size)
        assertEquals(taInfo.pageCount, taSink.renderedPages.size)
        assertValidPdfBytes(enFile)
        assertValidPdfBytes(taFile)

        // Verify masthead Paddy Green banner rendered cleanly on Page 1 of both English and Tamil PDFs
        val expectedGreen = NaaleduColors.PresentInk.toArgb()
        val enPage1 = enSink.renderedPages.first()
        val taPage1 = taSink.renderedPages.first()
        assertEquals("English page 1 masthead must be Paddy Green", expectedGreen, enPage1.getPixel(300, 90))
        assertEquals("Tamil page 1 masthead must be Paddy Green", expectedGreen, taPage1.getPixel(300, 90))

        // Optional visual-inspection PNG export when preview env/property is provided (never inside repo).
        val previewDirPath = System.getProperty("naaledu.pdf.preview.dir")
            ?: System.getenv("NAALEDU_PDF_PREVIEW_DIR")
        if (!previewDirPath.isNullOrBlank()) {
            val previewDir = File(previewDirPath).apply { mkdirs() }
            enSink.renderedPages.forEachIndexed { idx, bmp ->
                saveBitmap(bmp, File(previewDir, "sample_weekly_en_p${idx + 1}.png"))
            }
            taSink.renderedPages.forEachIndexed { idx, bmp ->
                saveBitmap(bmp, File(previewDir, "sample_weekly_ta_p${idx + 1}.png"))
            }
        }

        enSink.recycleAll()
        taSink.recycleAll()
    }

    @Test
    fun generate_emptyFarm_producesValidSinglePagePdfWithoutCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val generator = WeeklyLedgerPdfGenerator(app)
        val data = WeeklyLedgerPdfDataBuilder.build(
            farmName = "Empty Farm",
            week = week,
            settleDay = DayOfWeek.SATURDAY,
            today = sat,
            workers = emptyList(),
            groups = emptyList(),
            attendance = emptyList(),
            moneyEntries = emptyList(),
            settlements = emptyList(),
            wageHistory = emptyList(),
            memberNameOf = { it },
        )

        val outFile = File(app.cacheDir, "pdf_test_out/empty.pdf")
        val sink = SkiaPdfTestSink(scale = 1f)
        val info = generator.generateWithSink(data, AppLanguage.ENGLISH, outFile) { sink }
        assertEquals(1, info.pageCount)
        assertValidPdfBytes(outFile)
        sink.recycleAll()
    }

    @Test
    fun generateWithSink_enforcesExactPageLifecycleAndClosesOnWriteError() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val generator = WeeklyLedgerPdfGenerator(app)
        val ds = buildHeavySampleDataset()
        val data = WeeklyLedgerPdfDataBuilder.build(
            farmName = "Our Farm",
            week = week,
            settleDay = DayOfWeek.SATURDAY,
            today = sat,
            workers = ds.workers,
            groups = ds.groups,
            attendance = ds.attendance,
            moneyEntries = ds.moneyEntries,
            settlements = ds.settlements,
            wageHistory = ds.wageHistory,
            memberNameOf = { it },
        )

        val startedPages = mutableListOf<Triple<Int, Int, Int>>()
        var finishedCount = 0
        var writeCount = 0
        var closeCount = 0
        val recordingSink = object : WeeklyLedgerPdfGenerator.PdfPageSink {
            override fun startPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
                startedPages += Triple(widthPt, heightPt, pageNumber)
                return Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
            }

            override fun finishPage() {
                finishedCount++
            }

            override fun writeTo(outputFile: File) {
                writeCount++
                throw IllegalStateException("Simulated disk full")
            }

            override fun close() {
                closeCount++
            }
        }

        val outFile = File(app.cacheDir, "pdf_test_out/fail_test.pdf")
        var caught = false
        try {
            generator.generateWithSink(data, AppLanguage.ENGLISH, outFile) { recordingSink }
        } catch (_: IllegalStateException) {
            caught = true
        }
        assertTrue("Expected write failure to propagate", caught)
        assertTrue("Multi-page doc must start >= 2 pages", startedPages.size >= 2)
        startedPages.forEachIndexed { idx, (w, h, num) ->
            assertEquals(WeeklyLedgerPdfGenerator.PAGE_WIDTH, w)
            assertEquals(WeeklyLedgerPdfGenerator.PAGE_HEIGHT, h)
            assertEquals(idx + 1, num)
        }
        assertEquals("Every started page must be finished", startedPages.size, finishedCount)
        assertEquals("writeTo must be invoked exactly once", 1, writeCount)
        assertEquals("close() must always be called even on failure", 1, closeCount)
    }

    @Test
    fun buildExportFileName_sanitizesUnsafeCharactersCleanly() {
        val name = WeeklyLedgerPdfExporter.buildExportFileName("Our Farm / தெற்கு:2026!", week)
        assertTrue(name.startsWith("Naaledu_"))
        assertTrue(name.endsWith("_13Dec-19Dec_2026.pdf"))
        assertFalse(name.contains('/'))
        assertFalse(name.contains(':'))
        assertFalse(name.contains('!'))
    }

    private fun saveBitmap(bitmap: Bitmap, dest: File) {
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun assertValidPdfBytes(file: File) {
        assertTrue("PDF file must exist: ${file.path}", file.exists())
        val bytes = file.readBytes()
        assertTrue("PDF must be non-trivial (> 2 KB), got ${bytes.size}", bytes.size > 2_048)
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        assertEquals("PDF must begin with %PDF-", "%PDF-", header)
        val tail = String(bytes.copyOfRange((bytes.size - 64).coerceAtLeast(0), bytes.size), Charsets.US_ASCII)
        assertTrue("PDF must end with %%EOF trailer", tail.contains("%%EOF"))
    }

    /**
     * Test sink running the full real Android Skia/HarfBuzz Canvas pipeline and packaging
     * rendered pages into a spec-compliant `%PDF-1.4` file so tests verify real rendering + PDF structure.
     */
    private class SkiaPdfTestSink(private val scale: Float) : WeeklyLedgerPdfGenerator.PdfPageSink {
        val renderedPages = mutableListOf<Bitmap>()
        private val pageDims = mutableListOf<Pair<Int, Int>>()

        override fun startPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
            val bmp = Bitmap.createBitmap(
                (widthPt * scale).toInt(),
                (heightPt * scale).toInt(),
                Bitmap.Config.ARGB_8888,
            )
            renderedPages += bmp
            pageDims += widthPt to heightPt
            return Canvas(bmp).apply { scale(scale, scale) }
        }

        override fun finishPage() = Unit

        override fun writeTo(outputFile: File) {
            outputFile.parentFile?.mkdirs()
            val out = ByteArrayOutputStream()
            val offsets = mutableListOf<Int>()
            fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))

            writeAscii("%PDF-1.4\n")
            val pageCount = renderedPages.size
            // Object 1: Catalog, Object 2: Pages, then 3 objects per page (Page, Image XObject, Content stream)
            offsets += out.size()
            writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

            val kids = (0 until pageCount).joinToString(" ") { "${3 + it * 3} 0 R" }
            offsets += out.size()
            writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kids] /Count $pageCount >>\nendobj\n")

            for (i in 0 until pageCount) {
                val bmp = renderedPages[i]
                val (wPt, hPt) = pageDims[i]
                val pageObj = 3 + i * 3
                val imgObj = pageObj + 1
                val contentObj = pageObj + 2

                val jpgBytes = ByteArrayOutputStream().also {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, it)
                }.toByteArray()

                offsets += out.size()
                writeAscii(
                    "$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $wPt $hPt] " +
                        "/Resources << /XObject << /Im0 $imgObj 0 R >> >> /Contents $contentObj 0 R >>\nendobj\n",
                )

                offsets += out.size()
                writeAscii(
                    "$imgObj 0 obj\n<< /Type /XObject /Subtype /Image /Width ${bmp.width} /Height ${bmp.height} " +
                        "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpgBytes.size} >>\nstream\n",
                )
                out.write(jpgBytes)
                writeAscii("\nendstream\nendobj\n")

                val content = "q $wPt 0 0 $hPt 0 0 cm /Im0 Do Q\n"
                offsets += out.size()
                writeAscii("$contentObj 0 obj\n<< /Length ${content.length} >>\nstream\n${content}endstream\nendobj\n")
            }

            val xrefPos = out.size()
            writeAscii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
            offsets.forEach { off ->
                writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", off))
            }
            writeAscii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
            outputFile.writeBytes(out.toByteArray())
        }

        override fun close() = Unit

        fun recycleAll() {
            renderedPages.forEach { if (!it.isRecycled) it.recycle() }
        }
    }
}
