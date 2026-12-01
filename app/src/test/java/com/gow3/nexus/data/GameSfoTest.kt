package com.gow3.nexus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Verifies the param.sfo reader against a synthetic, spec-shaped file. */
class GameSfoTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `reads title and title id`() {
        val dir = temp.newFolder("dump")
        val sfo = File(dir, "PARAM.SFO")
        sfo.writeBytes(
            GameSfo.buildForTest(
                "TITLE" to "God of War III",
                "TITLE_ID" to "BCUS98111",
            ),
        )

        val parsed = GameSfo.read(sfo)
        assertEquals("God of War III", parsed?.title)
        assertEquals("BCUS98111", parsed?.titleId)
        assertEquals("BCUS98111", parsed?.saveDirectoryName)
    }

    @Test
    fun `index entries are 16 bytes so offsets stay aligned`() {
        // Three entries: a reader that assumed 12-byte entries would read the
        // wrong key table and fail to find TITLE.
        val dir = temp.newFolder("aligned")
        val sfo = File(dir, "PARAM.SFO")
        sfo.writeBytes(
            GameSfo.buildForTest(
                "APP_VER" to "01.00",
                "TITLE" to "Aligned Read",
                "TITLE_ID" to "BCES00510",
            ),
        )

        val parsed = GameSfo.read(sfo)
        assertEquals("Aligned Read", parsed?.title)
        assertEquals("BCES00510", parsed?.titleId)
        assertEquals(3, parsed?.entries?.size)
    }

    @Test
    fun `finds param sfo inside PS3_GAME`() {
        val dir = temp.newFolder("disc")
        val ps3Game = File(dir, "PS3_GAME").apply { mkdirs() }
        File(ps3Game, "PARAM.SFO").writeBytes(GameSfo.buildForTest("TITLE" to "Found"))

        assertEquals("Found", GameSfo.readFrom(dir)?.title)
    }

    @Test
    fun `prefers PS3_GAME over the disc root`() {
        val dir = temp.newFolder("both")
        val ps3Game = File(dir, "PS3_GAME").apply { mkdirs() }
        File(dir, "PARAM.SFO").writeBytes(GameSfo.buildForTest("TITLE" to "Root"))
        File(ps3Game, "PARAM.SFO").writeBytes(GameSfo.buildForTest("TITLE" to "Nested"))

        val found = GameSfo.findIn(dir)
        assertEquals(File(ps3Game, "PARAM.SFO"), found)
        assertEquals("Nested", GameSfo.readFrom(dir)?.title)
    }

    @Test
    fun `rejects a file with a wrong magic`() {
        val dir = temp.newFolder("bad")
        val sfo = File(dir, "PARAM.SFO")
        sfo.writeBytes(ByteArray(64) { 0x11 })

        assertNull(GameSfo.read(sfo))
    }

    @Test
    fun `rejects a truncated index without throwing`() {
        val dir = temp.newFolder("truncated")
        val sfo = File(dir, "PARAM.SFO")
        val good = GameSfo.buildForTest("TITLE" to "Cut short", "TITLE_ID" to "BCUS00000")
        sfo.writeBytes(good.copyOf(good.size / 2))

        assertNull(GameSfo.read(sfo))
    }

    @Test
    fun `missing file returns null instead of throwing`() {
        val dir = temp.newFolder("empty")
        assertNull(GameSfo.read(File(dir, "PARAM.SFO")))
        assertNull(GameSfo.readFrom(dir))
    }

    @Test
    fun `blank title id yields no save directory name`() {
        val dir = temp.newFolder("blank")
        val sfo = File(dir, "PARAM.SFO")
        sfo.writeBytes(GameSfo.buildForTest("TITLE" to "T", "TITLE_ID" to ""))

        val parsed = GameSfo.read(sfo)
        assertEquals("T", parsed?.title)
        assertNull(parsed?.saveDirectoryName)
    }

    @Test
    fun `title present without title id still parses`() {
        val dir = temp.newFolder("partial")
        val sfo = File(dir, "PARAM.SFO")
        sfo.writeBytes(GameSfo.buildForTest("TITLE" to "Only title"))

        val parsed = GameSfo.read(sfo)
        assertEquals("Only title", parsed?.title)
        assertNull(parsed?.saveDirectoryName)
        assertTrue(parsed!!.entries.any { it.key == "TITLE" })
    }
}
