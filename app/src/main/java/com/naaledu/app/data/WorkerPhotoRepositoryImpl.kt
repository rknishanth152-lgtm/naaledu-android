package com.naaledu.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.naaledu.app.domain.model.Worker
import com.naaledu.app.domain.repository.PhotoTooLargeException
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Spark-only worker photos (ZERO Firebase Storage):
 * - Compresses Photo Picker / Camera images on-device to 256x256 WEBP_LOSSY targeting <= 40 KB (hard cap 64 KB).
 * - Stores as Firestore Blob in `farms/{farmId}/workerPhotos/{workerId}` with `photoVersion` on `workers/{workerId}`.
 * - Mirrors bytes locally at `context.filesDir/worker_photos/{workerId}_v{version}.webp` for instant Coil 3 AsyncImage rendering.
 */
@Singleton
class WorkerPhotoRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val firestore: FirebaseFirestore,
    private val demoSandbox: DemoSandbox,
) : WorkerPhotoRepository {

    private val photoDir: File
        get() = File(appContext.filesDir, PHOTO_DIR_NAME).apply { mkdirs() }

    private val cameraDir: File
        get() = File(appContext.cacheDir, CAMERA_DIR_NAME).apply { mkdirs() }

    private val _cachedPhotos = MutableStateFlow<Map<String, File>>(emptyMap())
    override val cachedPhotos: StateFlow<Map<String, File>> = _cachedPhotos.asStateFlow()

    override fun getLocalPhotoFile(workerId: String, photoVersion: Int): File? {
        if (photoVersion <= 0) return null
        val file = photoFileFor(workerId, photoVersion)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    override suspend fun compressPhoto(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                // Downsample high-res camera shots (e.g. 50MP) before software allocation.
                val minSide = min(info.size.width, info.size.height)
                val sample = (minSide / (TARGET_DIM_PX * 2)).coerceAtLeast(1)
                if (sample > 1) decoder.setTargetSampleSize(sample)
            }
            try {
                compressBitmapToWebp(decoded)
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        }
    }

    override suspend fun uploadWorkerPhoto(
        farmId: String,
        workerId: String,
        currentPhotoVersion: Int,
        webpBytes: ByteArray,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (webpBytes.isEmpty() || webpBytes.size > HARD_CAP_BYTES) {
                throw PhotoTooLargeException()
            }
            val newVersion = currentPhotoVersion + 1
            if (demoSandbox.isActive.value) {
                val cachedFile = writeLocalCache(workerId, newVersion, webpBytes)
                _cachedPhotos.update { it + (workerId to cachedFile) }
                demoSandbox.updatePhotoFile(workerId, cachedFile)
                demoSandbox.updateState { c ->
                    c.copy(workers = c.workers.map { if (it.id == workerId) it.copy(photoVersion = newVersion) else it })
                }
                return@runCatching newVersion
            }
            val now = System.currentTimeMillis()
            val farmRef = firestore.collection("farms").document(farmId)
            val photoRef = farmRef.collection("workerPhotos").document(workerId)
            val workerRef = farmRef.collection("workers").document(workerId)

            val batch = firestore.batch()
            batch.set(
                photoRef,
                mapOf(
                    "farmId" to farmId,
                    "workerId" to workerId,
                    "version" to newVersion,
                    "photoBytes" to Blob.fromBytes(webpBytes),
                    "updatedAtEpochMs" to now,
                ),
            )
            batch.update(workerRef, "photoVersion", newVersion)
            batch.commit().awaitResult()

            val cachedFile = writeLocalCache(workerId, newVersion, webpBytes)
            _cachedPhotos.update { it + (workerId to cachedFile) }
            newVersion
        }
    }

    override suspend fun syncWorkerPhotos(farmId: String, workers: List<Worker>) = withContext(Dispatchers.IO) {
        val currentMap = mutableMapOf<String, File>()
        val missing = mutableListOf<Worker>()

        for (worker in workers) {
            if (worker.deleted || worker.photoVersion <= 0) continue
            val local = getLocalPhotoFile(worker.id, worker.photoVersion)
            if (local != null) {
                currentMap[worker.id] = local
            } else {
                missing += worker
            }
        }
        _cachedPhotos.update { existing ->
            val filtered = existing.filterKeys { id -> workers.any { it.id == id && !it.deleted && it.photoVersion > 0 } }
            filtered + currentMap
        }

        for (worker in missing) {
            runCatching {
                val doc = firestore.collection("farms")
                    .document(farmId)
                    .collection("workerPhotos")
                    .document(worker.id)
                    .get()
                    .awaitResult()
                val blob = doc.getBlob("photoBytes") ?: return@runCatching
                val bytes = blob.toBytes()
                if (bytes.isNotEmpty() && bytes.size <= HARD_CAP_BYTES) {
                    val version = (doc.getLong("version") ?: worker.photoVersion.toLong()).toInt()
                    val file = writeLocalCache(worker.id, version, bytes)
                    _cachedPhotos.update { it + (worker.id to file) }
                }
            }
        }
    }

    override fun createTempCameraUri(): Uri {
        val tempFile = File.createTempFile("worker_", ".jpg", cameraDir)
        return FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            tempFile,
        )
    }

    private fun photoFileFor(workerId: String, version: Int): File =
        File(photoDir, "${workerId}_v${version}.webp")

    private fun writeLocalCache(workerId: String, version: Int, bytes: ByteArray): File {
        val dir = photoDir
        // Delete stale versions for this worker so disk stays clean
        dir.listFiles { _, name ->
            name.startsWith("${workerId}_v") && name.endsWith(".webp") && name != "${workerId}_v${version}.webp"
        }?.forEach { runCatching { it.delete() } }

        val target = photoFileFor(workerId, version)
        val tmp = File(dir, "${workerId}_v${version}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
        return target
    }

    internal fun compressBitmapToWebp(source: Bitmap): ByteArray =
        compressBitmapToWebpUnderCap(source)

    companion object {
        const val PHOTO_DIR_NAME = "worker_photos"
        const val CAMERA_DIR_NAME = "camera_photos"
        const val TARGET_DIM_PX = 256
        const val TARGET_MAX_BYTES = 40 * 1024 // 40 KB target
        const val HARD_CAP_BYTES = 65_536      // 64 KB hard cap

        /**
         * Center-crops, scales to 256x256, and compresses as WEBP_LOSSY targeting <= 40 KB
         * with guaranteed <= 65,536 byte hard cap (stepping down to 192/128/96px on extreme noise).
         */
        internal fun compressBitmapToWebpUnderCap(source: Bitmap): ByteArray {
            val side = min(source.width, source.height)
            val x = (source.width - side) / 2
            val y = (source.height - side) / 2
            val cropped = Bitmap.createBitmap(source, x, y, side, side)
            val scaled = if (cropped.width == TARGET_DIM_PX && cropped.height == TARGET_DIM_PX) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, TARGET_DIM_PX, TARGET_DIM_PX, true)
            }
            try {
                val qualities = intArrayOf(82, 72, 60, 48, 36, 25, 15, 8)
                var lastBytes = ByteArray(0)
                for (q in qualities) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, q, out)
                    lastBytes = out.toByteArray()
                    if (lastBytes.size <= TARGET_MAX_BYTES) return lastBytes
                }
                if (lastBytes.size <= HARD_CAP_BYTES) return lastBytes

                // Guarantee <= 65,536 bytes even on high-frequency noisy shots by stepping down dimensions.
                for (dim in intArrayOf(192, 128, 96)) {
                    val smaller = Bitmap.createScaledBitmap(scaled, dim, dim, true)
                    try {
                        for (q in intArrayOf(60, 35, 15, 5)) {
                            val out = ByteArrayOutputStream()
                            smaller.compress(Bitmap.CompressFormat.WEBP_LOSSY, q, out)
                            val bytes = out.toByteArray()
                            if (bytes.size <= HARD_CAP_BYTES) return bytes
                        }
                    } finally {
                        if (smaller !== scaled && !smaller.isRecycled) smaller.recycle()
                    }
                }
                throw PhotoTooLargeException()
            } finally {
                if (scaled !== cropped && !scaled.isRecycled) scaled.recycle()
                if (cropped !== source && !cropped.isRecycled) cropped.recycle()
            }
        }
    }
}
