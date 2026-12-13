package com.naaledu.app.core.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.naaledu.app.core.i18n.AppLanguage
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates weekly ledger PDF export: fetches older week records when needed,
 * cleans up stale cached PDFs (>24h), generates the notebook PDF on [Dispatchers.IO],
 * and produces a secure [FileProvider] share chooser [Intent].
 */
@Singleton
class WeeklyLedgerPdfExporter @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val sessionSource: FarmSessionSource,
    private val attendanceRepository: AttendanceRepository,
    private val moneyRepository: MoneyAndSettlementRepository,
    private val generator: WeeklyLedgerPdfGenerator,
) {

    suspend fun exportWeek(
        week: WeekPeriod,
        language: AppLanguage,
    ): Result<WeeklyLedgerPdfGenerator.GeneratedPdfInfo> = runCatching {
        val session = sessionSource.state.value
        val farmId = session.activeFarmId ?: error("No active farm")

        val windowStart = session.currentWeek.start.minusDays(21)
        val fetchStart = week.start.minusDays(7) // include prior week for carriedInPaise

        var extraAtt: List<Attendance> = emptyList()
        var extraMoney: List<MoneyEntry> = emptyList()
        var extraSettlements: List<Settlement> = emptyList()

        if (fetchStart.isBefore(windowStart)) {
            coroutineScope {
                val attDef = async {
                    attendanceRepository.fetchAttendanceRange(farmId, week.start, week.end).getOrDefault(emptyList())
                }
                val moneyDef = async {
                    moneyRepository.fetchMoneyRange(farmId, week.start, week.end).getOrDefault(emptyList())
                }
                val setDef = async {
                    moneyRepository.fetchSettlementsRange(farmId, fetchStart, week.end).getOrDefault(emptyList())
                }
                extraAtt = attDef.await()
                extraMoney = moneyDef.await()
                extraSettlements = setDef.await()
            }
        }

        val allAttendance = mergeById(extraAtt, session.attendanceWindow) { it.id }
        val allMoney = mergeById(extraMoney, session.moneyWindow) { it.id }
        val allSettlements = mergeById(extraSettlements, session.settlementsWindow) { it.id }

        val farmName = session.farm?.name
            ?: session.memberships.firstOrNull { it.farmId == farmId }?.farmName
            ?: ""

        val data = WeeklyLedgerPdfDataBuilder.build(
            farmName = farmName,
            week = week,
            settleDay = session.settleDay,
            today = session.today,
            workers = session.workers,
            groups = session.groups,
            attendance = allAttendance,
            moneyEntries = allMoney,
            settlements = allSettlements,
            wageHistory = session.workerWageHistory,
            memberNameOf = { uid -> session.memberName(uid) },
        )

        withContext(Dispatchers.IO) {
            val exportDir = File(appContext.cacheDir, EXPORTS_DIR).apply { mkdirs() }
            cleanupStaleExports(exportDir)
            val fileName = buildExportFileName(farmName, week)
            val outputFile = File(exportDir, fileName)
            generator.generate(data = data, language = language, outputFile = outputFile)
        }
    }

    fun createShareChooserIntent(
        context: Context,
        pdfFile: File,
        shareTitle: String,
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = PDF_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, shareTitle)
            clipData = ClipData.newRawUri(shareTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, shareTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun cleanupStaleExports(exportDir: File) {
        val cutoff = System.currentTimeMillis() - STALE_EXPORT_MAX_AGE_MS
        exportDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".pdf", ignoreCase = true) && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    private fun <T> mergeById(older: List<T>, live: List<T>, idOf: (T) -> String): List<T> {
        if (older.isEmpty()) return live
        val map = LinkedHashMap<String, T>(older.size + live.size)
        older.forEach { map[idOf(it)] = it }
        live.forEach { map[idOf(it)] = it }
        return map.values.toList()
    }

    companion object {
        const val EXPORTS_DIR: String = "exports"
        const val PDF_MIME_TYPE: String = "application/pdf"
        private const val STALE_EXPORT_MAX_AGE_MS: Long = 24L * 60L * 60L * 1000L
        private val FILE_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("ddMMM", Locale.ENGLISH)

        fun buildExportFileName(farmName: String, week: WeekPeriod): String {
            val safeFarm = farmName
                .trim()
                .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "Farm" }
            val startStr = week.start.format(FILE_DATE_FMT)
            val endStr = week.end.format(FILE_DATE_FMT)
            return "Naaledu_${safeFarm}_${startStr}-${endStr}_${week.end.year}.pdf"
        }
    }
}
