package com.gow3.nexus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pure-JVM tests for [GameFolderManager.validate] — the gatekeeper that decides
 * whether a folder is a usable God of War III dump. A regression here either
 * bricks a good dump (false negative) or lets the native core loose on garbage
 * (false positive), so every branch is pinned.
 *
 * Only the `File`-based surface is exercised; the `Context`/SAF paths are kept
 * out of unit scope on purpose.
 *
 * NOTE: JVM method names forbid the '.' character, so backticked test names must
 * spell markers without dots (e.g. "EBOOT BIN", not "EBOOT.BIN").
 */
class GameFolderManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun dump(name: String = "dump"): File = temp.newFolder(name)

    private fun File.marker(vararg path: String): File {
        val f = path.fold(this) { acc, p -> File(acc, p) }
        f.parentFile?.mkdirs()
        f.createNewFile()
        return f
    }

    // ------------------------------------------------------------- invalid

    @Test
    fun `missing path is invalid`() {
        val ghost = File(temp.root, "does-not-exist")

        val result = GameFolderManager.validate(ghost)

        assertTrue(result is GameFolderManager.Validation.Invalid)
        assertEquals("Path does not exist", (result as GameFolderManager.Validation.Invalid).reason)
    }

    @Test
    fun `a file is not a folder`() {
        val file = temp.newFile("EBOOT.BIN")

        val result = GameFolderManager.validate(file)

        assertTrue(result is GameFolderManager.Validation.Invalid)
        assertEquals("Path is not a folder", (result as GameFolderManager.Validation.Invalid).reason)
    }

    // ---------------------------------------------------------- incomplete

    @Test
    fun `empty folder is incomplete with nothing found`() {
        val result = GameFolderManager.validate(dump())

        assertTrue(result is GameFolderManager.Validation.Incomplete)
        val incomplete = result as GameFolderManager.Validation.Incomplete
        assertTrue(incomplete.found.isEmpty())
        assertEquals(listOf("PS3_GAME", "PS3_DISC.SFB", "EBOOT.BIN", "USRDIR"), incomplete.missing)
    }

    @Test
    fun `only unrelated files reports all markers missing`() {
        val dir = dump()
        dir.marker("README.txt")
        dir.marker("saves", "slot1.dat")

        val result = GameFolderManager.validate(dir)

        assertTrue(result is GameFolderManager.Validation.Incomplete)
        val incomplete = result as GameFolderManager.Validation.Incomplete
        assertTrue(incomplete.found.isEmpty())
        assertEquals(4, incomplete.missing.size)
    }

    // -------------------------------------------------------------- valid

    @Test
    fun `PS3_GAME alone is a plausible dump`() {
        val dir = dump()
        dir.marker("PS3_GAME")

        val result = GameFolderManager.validate(dir)

        assertTrue(result is GameFolderManager.Validation.Valid)
        val valid = result as GameFolderManager.Validation.Valid
        assertEquals(dir, valid.path)
        assertNull(valid.title)
        assertNull(valid.titleId)
    }

    @Test
    fun `EBOOT BIN alone is a plausible dump`() {
        val dir = dump()
        dir.marker("EBOOT.BIN")

        assertTrue(GameFolderManager.validate(dir) is GameFolderManager.Validation.Valid)
    }

    @Test
    fun `PS3 DISC SFB alone is a plausible dump`() {
        val dir = dump()
        dir.marker("PS3_DISC.SFB")

        assertTrue(GameFolderManager.validate(dir) is GameFolderManager.Validation.Valid)
    }

    @Test
    fun `full dump is valid and surfaces the sfo title`() {
        val dir = dump()
        dir.marker("PS3_GAME", "USRDIR", "EBOOT.BIN")
        dir.marker("PS3_DISC.SFB")
        File(dir, "PARAM.SFO").writeBytes(
            GameSfo.buildForTest(
                "TITLE" to "God of War III",
                "TITLE_ID" to "BCUS98111",
            ),
        )

        val result = GameFolderManager.validate(dir)

        assertTrue(result is GameFolderManager.Validation.Valid)
        val valid = result as GameFolderManager.Validation.Valid
        assertEquals("God of War III", valid.title)
        assertEquals("BCUS98111", valid.titleId)
    }

    // ---------------------------------------------------------- case-folding

    @Test
    fun `marker lookup is case-insensitive`() {
        val dir = dump()
        dir.marker("ps3_game")

        val result = GameFolderManager.validate(dir)

        assertTrue(result is GameFolderManager.Validation.Valid)
    }

    // ------------------------------------------------------------- describe

    @Test
    fun `describe renders the title for a valid dump`() {
        val dir = dump()
        dir.marker("PS3_GAME")
        File(dir, "PARAM.SFO").writeBytes(
            GameSfo.buildForTest("TITLE" to "God of War III"),
        )

        val described = GameFolderManager.describe(GameFolderManager.validate(dir))

        assertEquals("God of War III", described)
    }

    @Test
    fun `describe falls back to folder name when the sfo has no title`() {
        val dir = dump("MyDump")
        dir.marker("PS3_GAME")

        val described = GameFolderManager.describe(GameFolderManager.validate(dir))

        assertEquals("MyDump", described)
    }

    @Test
    fun `describe lists found markers for an incomplete dump`() {
        // USRDIR is a required marker but NOT one that makes a dump plausible
        // (see validate()), so the folder stays Incomplete and describe() lists
        // what it found. Using EBOOT.BIN here would flip validate() to Valid and
        // describe() would return the folder name instead.
        val dir = dump()
        dir.marker("USRDIR")

        val described = GameFolderManager.describe(GameFolderManager.validate(dir))

        assertEquals("Found: USRDIR", described)
    }

    @Test
    fun `describe reports nothing found for an empty folder`() {
        val described = GameFolderManager.describe(GameFolderManager.validate(dump()))

        assertEquals("Found: nothing", described)
    }

    @Test
    fun `describe passes an invalid reason straight through`() {
        val described = GameFolderManager.describe(
            GameFolderManager.Validation.Invalid("Path does not exist"),
        )

        assertEquals("Path does not exist", described)
    }
}
