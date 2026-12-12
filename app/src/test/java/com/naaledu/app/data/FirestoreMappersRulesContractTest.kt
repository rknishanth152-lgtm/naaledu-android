package com.naaledu.app.data

import com.naaledu.app.data.mapper.FirestoreMappers
import com.naaledu.app.domain.model.Gender
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.model.WorkerGroupHistory
import com.naaledu.app.domain.model.WorkerStatus
import com.naaledu.app.domain.model.WorkerWageHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Verifies the exact Kotlin maps produced by [FirestoreMappers] match the required/allowed keys,
 * value types, and regex/range invariants enforced by `firebase/firestore.rules`.
 */
class FirestoreMappersRulesContractTest {

    private val farmId = "farmA"
    private val workerId = "AbCdEfGhIjKlMnOpQrSt"
    private val validFrom = LocalDate.of(2026, 12, 6)
    private val nowMs = 1_765_527_309_000L // 13-digit epoch ms

    private val allowedWorkerKeys = setOf(
        "id", "farmId", "name", "gender", "groupId", "dailyWagePaise", "status", "photoVersion",
        "deleted", "deletedAtEpochMs",
    )
    private val legacyWorkerKeys = setOf(
        "id", "farmId", "name", "gender", "groupId", "dailyWagePaise", "status", "photoVersion",
    )
    private val requiredWorkerKeys = legacyWorkerKeys - "groupId"

    private val allowedWageHistoryKeys = setOf("id", "farmId", "workerId", "dailyWagePaise", "validFrom")
    private val allowedGroupHistoryKeys = setOf("farmId", "workerId", "groupId", "gender", "validFrom")

    @Test
    fun `workerToMap with groupId null (No group) and ₹400 wage satisfies firestore rules contract`() {
        val worker = Worker(
            id = workerId,
            farmId = farmId,
            name = "Muthu",
            gender = Gender.MAN,
            groupId = null,
            dailyWagePaise = 40_000L, // ₹400
            status = WorkerStatus.ACTIVE,
            photoVersion = 0,
        )
        val map = FirestoreMappers.workerToMap(worker)

        assertTrue("Contains only allowed keys", allowedWorkerKeys.containsAll(map.keys))
        assertTrue("Contains all required keys", map.keys.containsAll(requiredWorkerKeys))
        assertEquals(workerId, map["id"])
        assertEquals(farmId, map["farmId"])
        assertEquals("Muthu", map["name"])
        assertEquals("MAN", map["gender"])
        assertNull(map["groupId"])
        assertEquals(40_000L, map["dailyWagePaise"])
        assertTrue((map["dailyWagePaise"] as Long) in 1L..10_000_000L)
        assertEquals("ACTIVE", map["status"])
        assertEquals(0, map["photoVersion"])
    }

    @Test
    fun `workerToMap with assigned groupId and workerGroupHistory satisfy firestore rules contract`() {
        val worker = Worker(
            id = workerId,
            farmId = farmId,
            name = "Selvi",
            gender = Gender.WOMAN,
            groupId = "g1",
            dailyWagePaise = 40_000L,
            status = WorkerStatus.ACTIVE,
            photoVersion = 0,
        )
        val map = FirestoreMappers.workerToMap(worker)

        assertEquals(legacyWorkerKeys, map.keys)
        assertEquals("g1", map["groupId"])
        assertEquals("WOMAN", map["gender"])
        assertEquals(40_000L, map["dailyWagePaise"])

        val groupHist = FirestoreMappers.workerGroupHistoryToMap(
            farmId = farmId,
            history = WorkerGroupHistory(workerId, "g1", Gender.WOMAN, validFrom),
        )
        assertEquals(allowedGroupHistoryKeys, groupHist.keys)
        assertEquals("2026-12-06", groupHist["validFrom"])
        assertEquals("g1", groupHist["groupId"])
    }

    @Test
    fun `workerWageHistoryToMap id and fields match firestore rules regex and bounds`() {
        val historyId = WorkerWageHistory.newId(workerId, validFrom, nowMs)
        val wage = WorkerWageHistory(
            id = historyId,
            farmId = farmId,
            workerId = workerId,
            dailyWagePaise = 40_000L,
            validFrom = validFrom,
        )
        val map = FirestoreMappers.workerWageHistoryToMap(wage)

        assertEquals(allowedWageHistoryKeys, map.keys)
        assertEquals(historyId, map["id"])
        assertEquals(farmId, map["farmId"])
        assertEquals(workerId, map["workerId"])
        assertEquals(40_000L, map["dailyWagePaise"])
        assertEquals("2026-12-06", map["validFrom"])

        val rulesIdRegex = Regex("^${workerId}_2026-12-06_[0-9]{13}$")
        assertTrue("historyId '$historyId' must match rules regex", rulesIdRegex.matches(historyId))
    }

    @Test
    fun `soft-deleted workerToMap includes deleted metadata and stays within firestore rules contract`() {
        val softDeleted = Worker(
            id = workerId,
            farmId = farmId,
            name = "Veteran",
            gender = Gender.WOMAN,
            groupId = null,
            dailyWagePaise = 45_000L,
            status = WorkerStatus.NOT_COMING,
            photoVersion = 1,
            deleted = true,
            deletedAtEpochMs = nowMs,
        )
        val map = FirestoreMappers.workerToMap(softDeleted)
        assertTrue("Contains only allowed keys", allowedWorkerKeys.containsAll(map.keys))
        assertTrue("Contains all required keys", map.keys.containsAll(requiredWorkerKeys))
        assertEquals(true, map["deleted"])
        assertEquals(nowMs, map["deletedAtEpochMs"])
        assertNull(map["groupId"])
        assertEquals("NOT_COMING", map["status"])
    }

    @Test
    fun `existing live Worker without deleted fields defaults cleanly to deleted false`() {
        val legacyWorker = Worker(
            id = workerId,
            farmId = farmId,
            name = "Legacy Worker",
            gender = Gender.MAN,
            groupId = "g1",
            dailyWagePaise = 50_000L,
        )
        assertEquals(false, legacyWorker.deleted)
        assertNull(legacyWorker.deletedAtEpochMs)
        val map = FirestoreMappers.workerToMap(legacyWorker)
        assertEquals("Active worker keeps legacy 8-key payload", legacyWorkerKeys, map.keys)
    }
}
