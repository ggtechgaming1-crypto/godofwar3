package com.gow3.nexus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Pure-JVM tests for the config IO — the one component that must never lose data. */
class NexusConfigTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun gameDir(): File = temp.newFolder("game")

    @Test
    fun `missing file yields defaults only`() {
        val dir = gameDir()
        val loaded = NexusConfig.loadWithDefaults(dir)

        assertEquals("720p", loaded["render_resolution"])
        assertEquals("2", loaded["frames_queued"])
        assertFalse(NexusConfig.fileFor(dir).exists())
    }

    @Test
    fun `save then load round-trips values`() {
        val dir = gameDir()
        val values = LaunchParams.resolve(mapOf("render_resolution" to "1080p", "engine_fps" to "120"))

        assertTrue(NexusConfig.save(dir, values))

        val loaded = NexusConfig.load(dir)
        assertEquals("1080p", loaded["render_resolution"])
        assertEquals("120", loaded["engine_fps"])
    }

    @Test
    fun `save preserves comments and unknown keys`() {
        val dir = gameDir()
        val file = NexusConfig.fileFor(dir)
        file.writeText(
            """
            # hand-written comment
            render_resolution=720p
            custom_key=keep_me
            """.trimIndent() + "\n",
        )

        NexusConfig.save(dir, mapOf("render_resolution" to "1440p"))

        val text = file.readText()
        assertTrue(text.contains("# hand-written comment"))
        assertTrue(text.contains("custom_key=keep_me"))
        assertTrue(text.contains("render_resolution=1440p"))
        assertFalse(text.contains("render_resolution=720p"))
    }

    @Test
    fun `save appends keys that were absent`() {
        val dir = gameDir()
        NexusConfig.fileFor(dir).writeText("render_resolution=720p\n")

        NexusConfig.save(dir, mapOf("render_resolution" to "720p", "log_level" to "debug"))

        val loaded = NexusConfig.load(dir)
        assertEquals("debug", loaded["log_level"])
        assertEquals("720p", loaded["render_resolution"])
    }

    @Test
    fun `save leaves no temp file behind`() {
        val dir = gameDir()
        NexusConfig.save(dir, mapOf("upscaler" to "fsr1"))

        val leftovers = dir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue("temp files must be cleaned up", leftovers.isEmpty())
        assertTrue(NexusConfig.fileFor(dir).isFile)
    }

    @Test
    fun `reset removes the file`() {
        val dir = gameDir()
        NexusConfig.save(dir, mapOf("upscaler" to "rcas"))
        assertTrue(NexusConfig.fileFor(dir).exists())

        assertTrue(NexusConfig.reset(dir))
        assertFalse(NexusConfig.fileFor(dir).exists())
    }

    @Test
    fun `malformed lines are ignored, not fatal`() {
        val dir = gameDir()
        NexusConfig.fileFor(dir).writeText(
            """
            novalue
            =emptykey
            good=yes
            """.trimIndent() + "\n",
        )

        val loaded = NexusConfig.load(dir)
        assertEquals("yes", loaded["good"])
        assertEquals(1, loaded.size)
    }
}
