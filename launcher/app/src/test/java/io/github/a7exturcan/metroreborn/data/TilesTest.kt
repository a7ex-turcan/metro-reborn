package io.github.a7exturcan.metroreborn.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TilesTest {
    private fun small(role: Role) = TileSpec(TileKind.StdApp(role), TileSize.Small)

    @Test
    fun `default layout fills four columns with no holes above the last row`() {
        val p = pack(DefaultLayout, 4)
        // calendar and weather side by side, then the four small tiles, then music across.
        assertEquals(0 to 0, p.tiles[0].col to p.tiles[0].row)
        assertEquals(2 to 0, p.tiles[1].col to p.tiles[1].row)
        assertEquals(listOf(0, 1, 2, 3), p.tiles.subList(2, 6).map { it.col })
        assertTrue(p.tiles.subList(2, 6).all { it.row == 2 })
        assertEquals(0 to 3, p.tiles[6].col to p.tiles[6].row)
        assertTrue(p.holes.all { it.second == p.rows - 1 || it.second == p.rows - 2 })
    }

    @Test
    fun `tiles never overlap and never leave the grid`() {
        for (columns in listOf(4, 6, 8)) {
            val p = pack(DefaultLayout, columns)
            val taken = HashSet<Pair<Int, Int>>()
            for (t in p.tiles) {
                assertTrue(t.col >= 0 && t.col + t.cols <= columns)
                for (y in t.row until t.row + t.rows) for (x in t.col until t.col + t.cols) {
                    assertTrue("cell $x,$y used twice at $columns columns", taken.add(x to y))
                }
            }
            assertEquals(p.rows * columns, taken.size + p.holes.size)
        }
    }

    @Test
    fun `a later small tile moves up into a gap`() {
        // medium, wide, small: the small one fits beside the medium, above the wide.
        val tiles = listOf(TileSpec(TileKind.Calendar, TileSize.Medium), TileSpec(TileKind.Music, TileSize.Wide), small(Role.Phone))
        val p = pack(tiles, 4)
        assertEquals(0 to 2, p.tiles[1].col to p.tiles[1].row)
        assertEquals(2 to 0, p.tiles[2].col to p.tiles[2].row)
    }

    @Test
    fun `resize steps through the sizes a kind allows and wraps`() {
        assertEquals(TileSize.Wide, nextSize(TileSpec(TileKind.Photos, TileSize.Medium), live = false))
        assertEquals(TileSize.Medium, nextSize(TileSpec(TileKind.Photos, TileSize.Wide), live = false))
        // A plain app only grows when it has something to show.
        assertEquals(TileSize.Small, nextSize(small(Role.Mail), live = false))
        assertEquals(TileSize.Medium, nextSize(small(Role.Mail), live = true))
        assertEquals(listOf(TileSize.Small), allowedSizes(TileKind.Toggle(ToggleKind.Torch)))
    }

    @Test
    fun `tile kinds survive being written down and read back`() {
        for (spec in DefaultLayout + TileSpec(TileKind.Person("abc123"), TileSize.Small) + TileSpec(TileKind.App("com.example/.Main"), TileSize.Small)) {
            assertEquals(spec.kind, TileKind.parse(spec.kind.key))
        }
    }

    @Test
    fun `search folds accents and matches the start of any word`() {
        assertEquals("stiri azi", fold("Știri Azi"))
        assertTrue(matchesWords(fold("Știri Azi"), fold("st")))
        assertTrue(matchesWords(fold("Bloom and Stem"), fold("st")))
        assertTrue(matchesWords(fold("Play Store"), fold("STO")))
        assertFalse(matchesWords(fold("Photos"), fold("ot")))
        assertFalse(matchesWords(fold("Maps"), ""))
    }
}
