package io.github.seijikohara.femto.data.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.Log
import io.github.seijikohara.femto.data.common.HttpClients
import io.github.seijikohara.femto.data.common.ProcessSingleton
import io.github.seijikohara.femto.data.common.femtoUserAgent
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "OfflineTileCache"
private const val CACHE_DIR_NAME = "offline_raster_tiles"
private const val MAX_CACHE_BYTES = 250L * 1024L * 1024L
private const val TARGET_CACHE_BYTES = 200L * 1024L * 1024L
private const val PRUNE_EVERY_WRITES = 64
private const val TILE_PIXEL_SIZE = 256
private const val MAX_ANCESTOR_LEVELS = 4
private const val MIN_PREFETCH_ZOOM = 11
private const val CONNECT_TIMEOUT_SECONDS = 5L
private const val READ_TIMEOUT_SECONDS = 6L
private const val TILE_ORIGIN = "https://tile.openstreetmap.org"

/**
 * Persistent on-disk OSM raster tile store backing the legacy WebView map.
 *
 * Tiles are stored under `filesDir/offline_raster_tiles/{z}/{x}/{y}.png` so
 * they survive reboots and WebView HTTP cache eviction. Every tile viewed while
 * online becomes permanently available offline, along with its parent overview
 * tiles. When offline and a requested zoom tile is missing, the closest cached
 * ancestor tile is cropped and scaled to 256×256 PNG so the map never blanks.
 */
internal class OfflineTileCache internal constructor(
    private val rootDir: File,
    private val fetcher: (z: Int, x: Int, y: Int) -> ByteArray?,
    private val scheduleBackground: (Runnable) -> Unit = DefaultBackgroundExecutor::execute,
) {
    private val writesSincePrune = AtomicInteger(0)
    private val tempFileCounter = AtomicInteger(0)

    /**
     * Return PNG bytes for tile ([z], [x], [y]): local disk cache first, then
     * network fetch (cached to disk), then cropped ancestor tile fallback when
     * offline. Returns null only if neither network nor any cached ancestor has
     * coverage for this area.
     */
    fun openTile(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        if (z !in 0..19) return null
        val n = 1 shl z
        if (y !in 0 until n) return null
        val wx = ((x % n) + n) % n
        val file = tileFile(z, wx, y)
        readIfValid(file)?.let { return it }

        val fetched = runCatching { fetcher(z, wx, y) }.getOrNull()
        if (fetched != null && isPng(fetched)) {
            writeAtomic(file, fetched)
            maybeSchedulePrune()
            if (z > MIN_PREFETCH_ZOOM) {
                scheduleParentPrefetch(z - 1, wx shr 1, y shr 1)
            }
            return fetched
        }

        return renderAncestorFallback(z, wx, y)
    }

    internal fun tileFile(
        z: Int,
        x: Int,
        y: Int,
    ): File = File(File(File(rootDir, "$z"), "$x"), "$y.png")

    private fun readIfValid(file: File): ByteArray? =
        runCatching {
            if (!file.isFile || file.length() < 8L) return@runCatching null
            file.readBytes().takeIf(::isPng)?.also {
                val now = System.currentTimeMillis()
                if (now - file.lastModified() > 60_000L) file.setLastModified(now)
            }
        }.getOrNull()

    private fun writeAtomic(
        target: File,
        bytes: ByteArray,
    ) {
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.${tempFileCounter.incrementAndGet()}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }.onFailure { Log.w(TAG, "caching tile failed: ${it.javaClass.simpleName}") }
    }

    private fun scheduleParentPrefetch(
        z: Int,
        x: Int,
        y: Int,
    ) {
        if (tileFile(z, x, y).isFile) return
        scheduleBackground {
            val file = tileFile(z, x, y)
            if (!file.isFile) {
                val bytes = runCatching { fetcher(z, x, y) }.getOrNull()
                if (bytes != null && isPng(bytes)) {
                    writeAtomic(file, bytes)
                }
            }
        }
    }

    private fun maybeSchedulePrune() {
        if (writesSincePrune.incrementAndGet() % PRUNE_EVERY_WRITES == 0) {
            scheduleBackground { pruneIfOversized() }
        }
    }

    internal fun pruneIfOversized() {
        runCatching {
            val files =
                rootDir
                    .walkTopDown()
                    .filter { it.isFile && it.name.endsWith(".png") }
                    .toList()
            var total = files.sumOf(File::length)
            if (total <= MAX_CACHE_BYTES) return
            files.sortedBy(File::lastModified).forEach { file ->
                if (total <= TARGET_CACHE_BYTES) return@runCatching
                val len = file.length()
                if (file.delete()) total -= len
            }
        }.onFailure { Log.w(TAG, "pruning tile cache failed: ${it.javaClass.simpleName}") }
    }

    // Crop the sub-quadrant of the nearest cached ancestor tile and scale it to
    // 256×256 PNG so offline zooming never produces blank squares.
    private fun renderAncestorFallback(
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        for (shift in 1..MAX_ANCESTOR_LEVELS) {
            val az = z - shift
            if (az < 1) break
            val ax = x shr shift
            val ay = y shr shift
            val ancestor = tileFile(az, ax, ay)
            if (!ancestor.isFile) continue
            val decoded = runCatching { BitmapFactory.decodeFile(ancestor.absolutePath) }.getOrNull() ?: continue
            val encoded =
                runCatching {
                    val divisor = 1 shl shift
                    val subW = decoded.width / divisor
                    val subH = decoded.height / divisor
                    val srcLeft = (x and (divisor - 1)) * subW
                    val srcTop = (y and (divisor - 1)) * subH
                    val out = Bitmap.createBitmap(TILE_PIXEL_SIZE, TILE_PIXEL_SIZE, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(out)
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(
                        decoded,
                        Rect(srcLeft, srcTop, srcLeft + subW, srcTop + subH),
                        Rect(0, 0, TILE_PIXEL_SIZE, TILE_PIXEL_SIZE),
                        paint,
                    )
                    val stream = ByteArrayOutputStream()
                    out.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    out.recycle()
                    stream.toByteArray()
                }.getOrNull()
            decoded.recycle()
            if (encoded != null && encoded.isNotEmpty()) return encoded
        }
        return null
    }

    companion object {
        private val DefaultBackgroundExecutor =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "femto-tile-cache").apply {
                    isDaemon = true
                    priority = Thread.MIN_PRIORITY
                }
            }

        private val tileHttpClient: OkHttpClient by lazy {
            HttpClients.plain
                .newBuilder()
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        }

        private val singleton =
            ProcessSingleton { app ->
                OfflineTileCache(
                    rootDir = File(app.filesDir, CACHE_DIR_NAME),
                    fetcher = ::downloadOsmTile,
                )
            }

        fun get(context: Context): OfflineTileCache = singleton.get(context)

        private fun downloadOsmTile(
            z: Int,
            x: Int,
            y: Int,
        ): ByteArray? {
            val request =
                Request
                    .Builder()
                    .url("$TILE_ORIGIN/$z/$x/$y.png")
                    .header("User-Agent", femtoUserAgent)
                    .build()
            return tileHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body.bytes()
            }
        }
    }
}

private fun isPng(bytes: ByteArray): Boolean =
    bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
