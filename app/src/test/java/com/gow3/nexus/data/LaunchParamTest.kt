package com.gow3.nexus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Reducer for [LaunchParam]: the only place a stored string becomes a valid value. */
class LaunchParamTest {

    private val param = LaunchParam(
        key = "upscaler",
        labelRes = 0,
        group = ParamGroup.Video,
        descriptionRes = 0,
        options = listOf("off", "fsr1"),
        defaultValue = "off",
    )

    @Test
    fun `known option is kept`() {
        assertEquals("fsr1", param.sanitize("fsr1"))
    }

    @Test
    fun `unknown option falls back to the default`() {
        assertEquals("off", param.sanitize("nonsense"))
    }

    @Test
    fun `null and blank fall back to the default`() {
        assertEquals("off", param.sanitize(null))
        assertEquals("off", param.sanitize(""))
        assertEquals("off", param.sanitize("   "))
    }

    @Test
    fun `surrounding whitespace is trimmed`() {
        assertEquals("fsr1", param.sanitize("  fsr1  "))
    }

    @Test
    fun `free-form params accept any non-blank value`() {
        val freeForm = param.copy(options = emptyList(), defaultValue = "60")

        assertTrue(freeForm.isFreeForm)
        assertEquals("144", freeForm.sanitize("144"))
        assertEquals("60", freeForm.sanitize(""))
    }
}

/** Guards the catalogue invariants the UI relies on. */
class LaunchParamsTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `every key is unique`() {
        val keys = LaunchParams.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `every default is a member of its own option list`() {
        LaunchParams.all
            .filterNot { it.isFreeForm }
            .forEach { param ->
                assertTrue(
                    "${param.key}: default '${param.defaultValue}' not in ${param.options}",
                    param.options.contains(param.defaultValue),
                )
            }
    }

    @Test
    fun `resolve fills every key even from an empty map`() {
        val resolved = LaunchParams.resolve(emptyMap())

        assertEquals(LaunchParams.all.size, resolved.size)
        LaunchParams.all.forEach { param ->
            assertEquals(param.defaultValue, resolved[param.key])
        }
    }

    @Test
    fun `resolve repairs out-of-range stored values`() {
        val resolved = LaunchParams.resolve(
            mapOf("upscaler" to "broken", "engine_fps" to "9999"),
        )

        assertEquals("off", resolved["upscaler"])
        assertEquals("60", resolved["engine_fps"])
    }

    @Test
    fun `grouped output contains every parameter exactly once`() {
        val grouped = LaunchParams.grouped().values.flatten()

        assertEquals(LaunchParams.all.size, grouped.size)
        assertEquals(LaunchParams.all.toSet(), grouped.toSet())
    }

    @Test
    fun `resolved keys round-trip through the config file`() {
        val dir = temp.newFolder("game")
        val resolved = LaunchParams.resolve(mapOf("render_resolution" to "1080p"))

        assertTrue(NexusConfig.save(dir, resolved))

        val reloaded = LaunchParams.resolve(NexusConfig.load(dir))
        assertEquals(resolved, reloaded)
    }

    @Test
    fun `file written once stays stable on rewrite`() {
        val dir = temp.newFolder("stable")
        val resolved = LaunchParams.resolve(emptyMap())

        NexusConfig.save(dir, resolved)
        val first = NexusConfig.fileFor(dir).readText()

        NexusConfig.save(dir, resolved)
        val second = NexusConfig.fileFor(dir).readText()

        assertEquals(first, second)
        assertFalse(first.contains(".tmp"))
    }
}
