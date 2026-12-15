package com.naaledu.app.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.naaledu.app.data.mapper.FirestoreMappers
import com.naaledu.app.domain.engine.DuplicateMoneyDetector
import com.naaledu.app.domain.engine.MoneyEntryDraft
import com.naaledu.app.domain.engine.SettlementStateMachine
import com.naaledu.app.domain.model.MemberRole
import com.naaledu.app.domain.model.MoneyEntry
import com.naaledu.app.domain.model.Settlement
import com.naaledu.app.domain.model.WeekPeriod
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Money entries (append-only, soft-delete `deleted = true`, 1h duplicate guard, NEVER `runTransaction()`)
 * and Settlements (deterministic ID `{weekStart}_{weekEnd}_{workerId}`, online `runTransaction` +
 * offline `WriteBatch` fallback + atomic `workerLocks/{workerId}`, Un-mark Paid voiding for farm members).
 */
@Singleton
class MoneyAndSettlementRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firestoreConfig: FirestoreConfig,
    private val demoSandbox: DemoSandbox,
) : MoneyAndSettlementRepository {

    override fun observeMoneyWindow(
        farmId: String,
        windowStart: LocalDate,
    ): Flow<List<MoneyEntry>> = callbackFlow {
        val sourceKey = "money:$farmId:$windowStart"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("moneyEntries")
            .whereGreaterThanOrEqualTo("date", windowStart.toString())
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val entries = snap.documents
                        .mapNotNull { FirestoreMappers.toMoneyEntry(it, farmId) }
                        .sortedByDescending { it.addedAtEpochMs }
                    trySend(entries)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override fun observeSettlementsWindow(
        farmId: String,
        windowStart: LocalDate,
    ): Flow<List<Settlement>> = callbackFlow {
        val sourceKey = "settlements:$farmId:$windowStart"
        val registration = firestore.collection("farms")
            .document(farmId)
            .collection("settlements")
            .whereGreaterThanOrEqualTo("weekEnd", windowStart.toString())
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null) {
                    firestoreConfig.reportSnapshotMetadata(sourceKey, snap.metadata)
                    val settlements = snap.documents.mapNotNull { FirestoreMappers.toSettlement(it, farmId) }
                    trySend(settlements)
                }
            }
        awaitClose {
            registration.remove()
            firestoreConfig.clearSource(sourceKey)
        }
    }

    override suspend fun fetchMoneyRange(
        farmId: String,
        start: LocalDate,
        end: LocalDate,
    ): Result<List<MoneyEntry>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allMoneyFor(farmId)
                .filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
        }
        val query = firestore.collection("farms")
            .document(farmId)
            .collection("moneyEntries")
            .whereGreaterThanOrEqualTo("date", start.toString())
            .whereLessThanOrEqualTo("date", end.toString())
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { query.get(source).awaitResult() }
            .recoverCatching { query.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toMoneyEntry(it, farmId) }
    }

    override suspend fun fetchSettlementsRange(
        farmId: String,
        start: LocalDate,
        end: LocalDate,
    ): Result<List<Settlement>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allSettlementsFor(farmId)
                .filter { !it.weekEnd.isBefore(start) && !it.weekEnd.isAfter(end) }
        }
        val query = firestore.collection("farms")
            .document(farmId)
            .collection("settlements")
            .whereGreaterThanOrEqualTo("weekEnd", start.toString())
            .whereLessThanOrEqualTo("weekEnd", end.toString())
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { query.get(source).awaitResult() }
            .recoverCatching { query.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toSettlement(it, farmId) }
    }

    override suspend fun fetchAllMoneyEntries(farmId: String): Result<List<MoneyEntry>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allMoneyFor(farmId)
        }
        val col = firestore.collection("farms")
            .document(farmId)
            .collection("moneyEntries")
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { col.get(source).awaitResult() }
            .recoverCatching { col.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toMoneyEntry(it, farmId) }
    }

    override suspend fun fetchAllSettlements(farmId: String): Result<List<Settlement>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.allSettlementsFor(farmId)
        }
        val col = firestore.collection("farms")
            .document(farmId)
            .collection("settlements")
        val source = if (firestoreConfig.isOnline()) Source.DEFAULT else Source.CACHE
        val snap = runCatching { col.get(source).awaitResult() }
            .recoverCatching { col.get(Source.CACHE).awaitResult() }
            .getOrThrow()
        snap.documents.mapNotNull { FirestoreMappers.toSettlement(it, farmId) }
    }

    override suspend fun fetchWorkerMoneyHistory(
        farmId: String,
        workerId: String,
        limit: Long,
    ): Result<List<MoneyEntry>> = runCatching {
        if (demoSandbox.isActive.value) {
            return@runCatching demoSandbox.demoState.value?.moneyWindow
                ?.filter { it.workerId == workerId }
                ?.sortedByDescending { it.addedAtEpochMs }
                .orEmpty()
        }
        val snap = firestore.collection("farms")
            .document(farmId)
            .collection("moneyEntries")
            .whereEqualTo("workerId", workerId)
            .orderBy("addedAtEpochMs", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .awaitResult()
        snap.documents.mapNotNull { FirestoreMappers.toMoneyEntry(it, farmId) }
    }

    override suspend fun addMoneyEntry(entry: MoneyEntry): Result<MoneyEntry> = runCatching {
        require(entry.amountPaise in 1L..MAX_MONEY_PAISE) { "Amount out of bounds" }
        if (demoSandbox.isActive.value) {
            val saved = entry.copy(
                id = entry.id.ifBlank { "demo-m-${System.nanoTime()}" },
                deleted = false,
            )
            demoSandbox.updateState { current ->
                current.copy(moneyWindow = listOf(saved) + current.moneyWindow)
            }
            return@runCatching saved
        }
        val col = firestore.collection("farms")
            .document(entry.farmId)
            .collection("moneyEntries")
        val docRef = if (entry.id.isBlank()) col.document() else col.document(entry.id)
        val withId = entry.copy(id = docRef.id, deleted = false)
        // Never use runTransaction() for money entries so offline writes queue seamlessly.
        docRef.set(FirestoreMappers.moneyEntryToMap(withId)).awaitIfOnline(firestoreConfig.isOnline())
        withId
    }

    override suspend fun softDeleteMoneyEntry(farmId: String, entryId: String): Result<Unit> =
        runCatching {
            if (demoSandbox.isActive.value) {
                demoSandbox.updateState { current ->
                    current.copy(
                        moneyWindow = current.moneyWindow.map {
                            if (it.id == entryId) it.copy(deleted = true) else it
                        },
                    )
                }
                return@runCatching
            }
            firestore.collection("farms")
                .document(farmId)
                .collection("moneyEntries")
                .document(entryId)
                .update("deleted", true)
                .awaitIfOnline(firestoreConfig.isOnline())
        }

    override fun findPossibleDuplicate(
        draft: MoneyEntryDraft,
        cached: List<MoneyEntry>,
    ): MoneyEntry? = DuplicateMoneyDetector.findPossibleDuplicate(draft, cached)

    override suspend fun markAsPaid(
        farmId: String,
        settlement: Settlement,
        hasOpenConflict: Boolean,
        existingCached: Settlement?,
    ): Result<Settlement> = runCatching {
        // Quick guard before hitting Firestore
        val validatedDemo = SettlementStateMachine.markPaid(existingCached, settlement, hasOpenConflict)
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { current ->
                val remaining = current.settlementsWindow.filterNot { it.id == validatedDemo.id }
                current.copy(settlementsWindow = remaining + validatedDemo)
            }
            return@runCatching validatedDemo
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val settlementRef = farmRef.collection("settlements").document(settlement.id)
        val lockRef = farmRef.collection("workerLocks").document(settlement.workerId)
        val periodDays = WeekPeriod(settlement.weekStart, settlement.weekEnd).days
        val now = System.currentTimeMillis()

        if (firestoreConfig.isOnline()) {
            try {
                return@runCatching firestore.runTransaction { tx ->
                    val existingSnap = tx.get(settlementRef)
                    val existing = FirestoreMappers.toSettlement(existingSnap, farmId)
                    val validated = SettlementStateMachine.markPaid(existing, settlement, hasOpenConflict)

                    val lockSnap = tx.get(lockRef)
                    val currentLocked = extractLockedDates(lockSnap.get("lockedDates")).toMutableMap()
                    for (day in periodDays) {
                        currentLocked[day.toString()] = validated.id
                    }

                    tx.set(settlementRef, FirestoreMappers.settlementToMap(validated))
                    tx.set(
                        lockRef,
                        mapOf(
                            "farmId" to farmId,
                            "workerId" to validated.workerId,
                            "lockedDates" to currentLocked,
                            "updatedAtEpochMs" to now,
                        ),
                    )
                    validated
                }.awaitResult()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                    e.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    throw e
                }
                // Fall through to offline WriteBatch fallback on transient network loss
            }
        }

        // Offline WriteBatch fallback (do not block on server ack while unreachable/offline;
        // Cloud Firestore persistence writes immediately to local cache and syncs on reconnect).
        val validated = SettlementStateMachine.markPaid(existingCached, settlement, hasOpenConflict)
        val newLockEntries = periodDays.associate { it.toString() to validated.id }
        val batch = firestore.batch()
        batch.set(settlementRef, FirestoreMappers.settlementToMap(validated))
        batch.set(
            lockRef,
            mapOf(
                "farmId" to farmId,
                "workerId" to validated.workerId,
                "lockedDates" to newLockEntries,
                "updatedAtEpochMs" to now,
            ),
            SetOptions.merge(),
        )
        batch.commit()
        validated
    }

    override suspend fun unmarkPaid(
        farmId: String,
        settlement: Settlement,
        actorRole: MemberRole,
    ): Result<Settlement> = runCatching {
        val voided = SettlementStateMachine.unmarkPaid(settlement, actorRole)
        if (demoSandbox.isActive.value) {
            demoSandbox.updateState { current ->
                current.copy(
                    settlementsWindow = current.settlementsWindow.map {
                        if (it.id == voided.id) voided else it
                    },
                )
            }
            return@runCatching voided
        }

        val farmRef = firestore.collection("farms").document(farmId)
        val settlementRef = farmRef.collection("settlements").document(settlement.id)
        val lockRef = farmRef.collection("workerLocks").document(settlement.workerId)
        val periodDays = WeekPeriod(settlement.weekStart, settlement.weekEnd).days
        val now = System.currentTimeMillis()

        if (firestoreConfig.isOnline()) {
            try {
                return@runCatching firestore.runTransaction { tx ->
                    val existingSnap = tx.get(settlementRef)
                    val existing = FirestoreMappers.toSettlement(existingSnap, farmId) ?: settlement
                    val validatedVoided = SettlementStateMachine.unmarkPaid(existing, actorRole)

                    val lockSnap = tx.get(lockRef)
                    val currentLocked = extractLockedDates(lockSnap.get("lockedDates")).toMutableMap()
                    for (day in periodDays) {
                        currentLocked.remove(day.toString())
                    }

                    tx.update(settlementRef, "status", validatedVoided.status.name)
                    tx.set(
                        lockRef,
                        mapOf(
                            "farmId" to farmId,
                            "workerId" to settlement.workerId,
                            "lockedDates" to currentLocked,
                            "updatedAtEpochMs" to now,
                        ),
                    )
                    validatedVoided
                }.awaitResult()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                    e.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    throw e
                }
            }
        }

        // Offline WriteBatch fallback (queued immediately in persistent cache without hanging)
        val deletes = periodDays.associate { it.toString() to FieldValue.delete() }
        val batch = firestore.batch()
        batch.update(settlementRef, "status", voided.status.name)
        batch.set(
            lockRef,
            mapOf(
                "farmId" to farmId,
                "workerId" to settlement.workerId,
                "lockedDates" to deletes,
                "updatedAtEpochMs" to now,
            ),
            SetOptions.merge(),
        )
        batch.commit()
        voided
    }

    @Suppress("UNCHECKED_CAST")
    private fun extractLockedDates(raw: Any?): Map<String, String> {
        val map = raw as? Map<String, Any?> ?: return emptyMap()
        return buildMap {
            for ((k, v) in map) {
                if (v is String) put(k, v)
            }
        }
    }

    companion object {
        const val MAX_MONEY_PAISE: Long = 9_999_900L // ₹99,999
    }
}
