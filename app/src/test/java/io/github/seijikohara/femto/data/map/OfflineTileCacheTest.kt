package io.github.seijikohara.femto.data.map

import io.github.seijikohara.femto.ui.home.components.parseOfflineTilePath
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineTileCacheTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `downloads once and serves subsequent reads from disk offline`() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        var downloads = 0
        var online = true
        val cache =
            OfflineTileCache(
                rootDir = tempFolder.newFolder("tiles"),
                fetcher = { _, _, _ ->
                    if (!online) return@OfflineTileCache null
                    downloads++
                    png
                },
                scheduleBackground = {},
            )

        assertContentEquals(png, cache.openTile(14, 5012, 7254))
        assertEquals(1, downloads)

        online = false
        assertContentEquals(png, cache.openTile(14, 5012, 7254))
        assertEquals(1, downloads)
        assertTrue(cache.tileFile(14, 5012, 7254).isFile)
    }

    @Test
    fun `rejects non-png payloads and invalid coordinates`() {
        val cache =
            OfflineTileCache(
                rootDir = tempFolder.newFolder("tiles-invalid"),
                fetcher = { _, _, _ -> "not-a-png".encodeToByteArray() },
                scheduleBackground = {},
            )

        assertNull(cache.openTile(14, 100, 100))
        assertNull(cache.openTile(-1, 0, 0))
        assertNull(cache.openTile(20, 0, 0))
        assertNull(cache.openTile(2, 0, 4))
    }

    @Test
    fun `parseOfflineTilePath matches z x y png paths only`() {
        assertEquals(Triple(16, 20048, 29016), parseOfflineTilePath("/offline-tiles/16/20048/29016.png"))
        assertNull(parseOfflineTilePath("/assets/map/legacy.html"))
        assertNull(parseOfflineTilePath("/offline-tiles/16/abc/29016.png"))
    }
}
