package com.naaledu.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SnapshotMetadata
import com.naaledu.app.domain.model.Member
import com.naaledu.app.domain.repository.SyncStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Configures Cloud Firestore offline persistence (100 MB PersistentCacheSettings),
 * Firebase App Check (Play Integrity in release, Debug provider in debug),
 * and tracks live snapshot metadata to expose SyncStatus ("Synced with Amma, Appa"
 * vs orange "Not synced yet" whenever any listener has pending local writes).
 */
@Singleton
class FirestoreConfig @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val pendingBySource = ConcurrentHashMap<String, Boolean>()
    @Volatile
    private var otherMemberNames: List<String> = emptyList()
    @Volatile
    private var lastSyncedAtEpochMs: Long? = null

    private val _syncStatus = MutableStateFlow<SyncStatus>(
        SyncStatus.Synced(otherMemberNames = emptyList(), lastSyncedAtEpochMs = null),
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    @Volatile
    private var initialized = false

    fun initializeFirebase(): FirebaseFirestore {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    if (FirebaseApp.getApps(context).isEmpty()) {
                        FirebaseApp.initializeApp(context)
                    }
                    runCatching {
                        FirebaseAppCheck.getInstance()
                            .installAppCheckProviderFactory(AppCheckProviderFactoryHolder.providerFactory())
                    }
                    val db = FirebaseFirestore.getInstance()
                    runCatching {
                        val cacheSettings = PersistentCacheSettings.newBuilder()
                            .setSizeBytes(PERSISTENT_CACHE_SIZE_BYTES)
                            .build()
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(cacheSettings)
                            .build()
                        db.firestoreSettings = settings
                    }
                    initialized = true
                }
            }
        }
        return FirebaseFirestore.getInstance()
    }

    fun reportSnapshotMetadata(sourceKey: String, metadata: SnapshotMetadata) {
        val pending = metadata.hasPendingWrites()
        pendingBySource[sourceKey] = pending
        if (!pending && !metadata.isFromCache) {
            lastSyncedAtEpochMs = System.currentTimeMillis()
        }
        recomputeSyncStatus()
    }

    fun clearSource(sourceKey: String) {
        pendingBySource.remove(sourceKey)
        recomputeSyncStatus()
    }

    fun clearAllSources() {
        pendingBySource.clear()
        otherMemberNames = emptyList()
        recomputeSyncStatus()
    }

    /** Clears active-farm snapshot metadata & member names while keeping user-level membership state. */
    fun clearFarmSources() {
        pendingBySource.keys.removeAll { !it.startsWith("memberships:") }
        otherMemberNames = emptyList()
        recomputeSyncStatus()
    }

    fun updateFarmMembers(members: List<Member>, currentUid: String?) {
        otherMemberNames = members
            .filter { it.uid != currentUid }
            .map { it.displayName.trim() }
            .filter { it.isNotEmpty() }
            .sorted()
        recomputeSyncStatus()
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun recomputeSyncStatus() {
        val hasPending = pendingBySource.values.any { it }
        _syncStatus.value = if (hasPending) {
            SyncStatus.Pending
        } else {
            SyncStatus.Synced(
                otherMemberNames = otherMemberNames,
                lastSyncedAtEpochMs = lastSyncedAtEpochMs,
            )
        }
    }

    companion object {
        const val PERSISTENT_CACHE_SIZE_BYTES: Long = 100L * 1024L * 1024L
        const val ROLLING_WINDOW_DAYS: Long = 21L
    }
}
