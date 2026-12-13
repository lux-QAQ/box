package dev.iris.box

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimeAssetsTest {
    @Test
    fun prepareOnDemandAndRepair() {
        val app = RuntimeEnvironment.getApplication()
        val home = Engine(app).home
        val core = File(home, "bin/mihomo")
        assertFalse(core.exists())
        val ctl = RuntimeAssets.prepare(app.assets, home, false)
        assertEquals(File(home, "bin/irisctl"), ctl)
        assertFalse(core.exists())
        val expected = ctl.readBytes()
        assertTrue(expected.isNotEmpty())
        assertTrue(ctl.delete())
        ctl.writeText("incomplete")
        RuntimeAssets.prepare(app.assets, home, true)
        assertArrayEquals(expected, ctl.readBytes())
        assertTrue(core.length() > 0)
        for (file in listOf(core, ctl)) {
            val mode = Files.getPosixFilePermissions(file.toPath())
            assertEquals("r-x------", PosixFilePermissions.toString(mode))
        }
        val stamp = 1700000000000L
        assertTrue(core.setLastModified(stamp))
        RuntimeAssets.prepare(app.assets, home, true)
        assertEquals(stamp, core.lastModified())
        assertEquals(setOf("irisctl", "mihomo"), core.parentFile!!.list()!!.toSet())
    }
}
