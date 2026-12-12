package com.naaledu.app.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.naaledu.app.data.mapper.FirestoreMappers
import com.naaledu.app.domain.engine.ConflictResolver
import com.naaledu.app.domain.model.Attendance
import com.naaledu.app.domain.model.AttendanceMark
import com.naaledu.app.domain.model.AttendanceResolution
import com.naaledu.app.domain.repository.AttendanceRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Attendance repository with:
 * - Bounded rolling real-time listener (`currentWeekStart - 21 days`).
 * - Non-destructive per-member `SetOptions.merge()` writes to `marks.{myUid}` (NEVER `runTransaction()`).
 * - Conflict resolution + immutable `attendanceConflicts` audit log write.
 */
@Singleton
class AttendanceRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firestoreConfig: FirestoreConfig,
    private val demoSandbox: DemoSandbox,
) : AttendanceRepository {

    override fun observeAttendanceWindow(
        farmId: String,
        windowStart: LocalDate,
    ): Flow<List<Attendance>> = callbackFlow {
        val sourceKey = "attendance:$farmId:$windowStart"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("attendance")
            .whereGreaterThanOrEqualTo("date", windowStart.toString())
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val records = snap.documents.mapNotNull { FirestoreMappers.toAttendance(it, farmId) }
                    trySend(records)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override suspend fun fetchAttendanceRange(
        farmId: String,
        start: LocalDate,
        end: LocalDate,
    ): Result<List<Attendance>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allAttendanceFor(farmId)
                .filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
        }
        val query = firestore.collection("farms")
            .document(farmId)
            .collection("attendance")
            .whereGreaterThanOrEqualTo("date", start.toString())
            .whereLessThanOrEqualTo("date", end.toString())
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { query.get(source).awaitResult() }
            .recoverCatching { query.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toAttendance(it, farmId) }
    }

    override suspend fun fetchAllAttendance(farmId: String): Result<List<Attendance>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allAttendanceFor(farmId)
        }
        val col = firestore.collection("farms")
            .document(farmId)
            .collection("attendance")
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { col.get(source).awaitResult() }
            .recoverCatching { col.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toAttendance(it, farmId) }
    }

    override suspend fun saveDailyMarks(
        farmId: String,
        date: LocalDate,
        uid: String,
        marksByWorker: Map<String, AttendanceMark>,
        nowEpochMs: Long,
    ): Result<Unit> = runCatching {
        if (marksByWorker.isEmpty()) return@runCatching
        if (demoSandbox.isActive.value) {
            demoSandbox.applyMarks(farmId, date, uid, marksByWorker, nowEpochMs)
            return@runCatching
        }
        val attendanceCol = firestore.collection("farms")
            .document(farmId)
            .collection("attendance")

        // Chunk batches safely below Firestore's 500-op limit; never use runTransaction() so offline works.
        val entries = marksByWorker.entries.toList()
        for (chunk in entries.chunked(400)) {
            val batch = firestore.batch()
            for ((workerId, mark) in chunk) {
                val docId = Attendance.docId(date, workerId)
                val docRef = attendanceCol.document(docId)
                val payload = mapOf(
                    "farmId" to farmId,
                    "workerId" to workerId,
                    "date" to date.toString(),
                    "marks" to mapOf(
                        uid to mapOf(
                            "mark" to mark.name,
                            "atEpochMs" to nowEpochMs,
                        ),
                    ),
                )
                batch.set(docRef, payload, SetOptions.merge())
            }
            batch.commit().awaitResult()
        }
    }

    override suspend fun resolveConflict(
        farmId: String,
        attendance: Attendance,
        keepMark: AttendanceMark,
        resolverUid: String,
        otherUid: String,
        nowEpochMs: Long,
    ): Result<AttendanceResolution> = runCatching {
        if (demoSandbox.isActive.value) {
            val (resolution, _) = ConflictResolver.resolve(
                attendance = attendance,
                keepMark = keepMark,
                resolverUid = resolverUid,
                otherUid = otherUid,
                nowEpochMs = nowEpochMs,
                conflictLogId = "demo-conflict-$nowEpochMs",
            )
            demoSandbox.updateState { current ->
                current.copy(
                    attendanceWindow = current.attendanceWindow.map {
                        if (it.id == attendance.id) ConflictResolver.applyResolution(it, resolution) else it
                    },
                )
            }
            return@runCatching resolution
        }
        val farmRef = firestore.collection("farms").document(farmId)
        val conflictRef = farmRef.collection("attendanceConflicts").document()
        val (resolution, auditLog) = ConflictResolver.resolve(
            attendance = attendance,
            keepMark = keepMark,
            resolverUid = resolverUid,
            otherUid = otherUid,
            nowEpochMs = nowEpochMs,
            conflictLogId = conflictRef.id,
        )

        val attendanceRef = farmRef.collection("attendance").document(attendance.id)
        val resolutionPayload = mapOf(
            "farmId" to farmId,
            "workerId" to attendance.workerId,
            "date" to attendance.date.toString(),
            "resolution" to mapOf(
                "mark" to resolution.mark.name,
                "resolvedByUid" to resolution.resolvedByUid,
                "resolvedAtEpochMs" to resolution.resolvedAtEpochMs,
            ),
        )

        val batch = firestore.batch()
        batch.set(attendanceRef, resolutionPayload, SetOptions.merge())
        batch.set(conflictRef, FirestoreMappers.attendanceConflictToMap(auditLog))
        batch.commit().awaitResult()
        resolution
    }
}
