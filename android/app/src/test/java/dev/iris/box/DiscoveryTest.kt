package dev.iris.box

import java.io.File
import java.io.IOException
import java.net.ProtocolException
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiscoveryTest {
    private val engine
        get() = Engine(RuntimeEnvironment.getApplication())

    @Test
    fun automaticNeverLeaksPrivateCredentials() {
        val e = engine
        var detected = false
        val finder =
            ControllerDiscovery(e, { error("no root during default discovery") }) {
                if (!it.external) return@ControllerDiscovery true
                assertEquals("", it.key)
                assertEquals(9090, it.port)
                detected
            }
        assertFalse(finder.resolve(false).endpoint.external)
        detected = true
        assertTrue(finder.resolve(false).endpoint.external)
        assertEquals(19090, finder.resolve(true).endpoint.port)
        assertTrue(ControllerDiscovery(e) { throw ProtocolException() }.resolve(false).locked)
        e.prefs
            .edit()
            .putBoolean("explicit", true)
            .putInt("port", 19870)
            .putString("secret", "demo")
            .commit()
        assertEquals("demo", finder.resolve(false).endpoint.key)
        assertNotEquals("demo", finder.resolve(true).endpoint.key)
    }

    @Test
    fun moduleWithoutApiStillBlocksDuplicateStart() {
        val e = engine
        e.prefs.edit().putBoolean("integrate", true).commit()
        val m =
            ModuleBridge.parse(
                "installed\nnetwork_mode=\"tun\"\npid=321\ncore=mihomo\nexternal-controller: '0.0.0.0:9790'\napplied\nnetwork_mode=\"tproxy\""
            )
        assertTrue(m.pending)
        val finder = ControllerDiscovery(e, { m }) { false }
        assertEquals(9790, finder.resolve(false).endpoint.port)
        assertEquals(9790, finder.resolve(true).endpoint.port)
        assertThrows(ModuleAlreadyRunning::class.java) { finder.beforeStart() }
        val s = IrisState(loading = false, external = true, module = m)
        assertEquals("运行中", s.status)
        assertEquals("tproxy", m.applied[ModuleOption.Mode])
        assertEquals("TProxy", s.modeLabel)
        assertFalse(s.online)
        assertThrows(IOException::class.java) {
            ControllerDiscovery(e, { ModuleStatus(failed = true) }) { false }.beforeStart()
        }
    }

    @Test
    fun preflightRemembersOnlyTheVerifiedMihomoPort() {
        var reads = 0
        var listening = true
        val finder =
            ControllerDiscovery(
                engine,
                {
                    reads++
                    ModuleStatus(true, 123, "mihomo", 17993)
                },
            ) {
                assertTrue(it.key.isBlank())
                listening && it.port == 17993
            }
        assertThrows(ModuleAlreadyRunning::class.java) { finder.beforeStart() }
        val detected = finder.resolve(false)
        assertEquals(17993, detected.endpoint.port)
        assertTrue(detected.endpoint.external)
        assertFalse(detected.module.installed)
        listening = false
        assertFalse(finder.resolve(false).endpoint.external)
        assertEquals(1, reads)
    }

    @Test
    fun manualKeyWorksWithStalePrivatePidAndVerifiedModule() {
        val e = engine
        e.prefs
            .edit()
            .putBoolean("integrate", true)
            .putBoolean("explicit", true)
            .putString("secret", "custom-token")
            .putInt("port", 9098)
            .commit()
        val finder = ControllerDiscovery(e, { ModuleStatus(true, 123, "mihomo", 9098) }) { false }
        val target = finder.resolve(true)
        assertTrue(target.endpoint.external)
        assertEquals("custom-token", target.endpoint.key)
        assertEquals(9098, target.endpoint.port)
    }

    @Test
    fun moduleCommandsOnlyTouchOneLiteralAndValidatePid() {
        val temp = Files.createTempDirectory("module-test").toFile()
        try {
            val settings = File(temp, "settings.ini")
            val fixture = File("../../box/settings.ini").readText()
            settings.writeText(fixture)
            fun run(script: String, ok: Boolean = true): String {
                val isolated =
                    script.replace("/data/adb/box", temp.path).replace("/proc/", "$temp/proc/")
                val p = ProcessBuilder("sh", "-c", isolated).start()
                val output = p.inputStream.bufferedReader().readText()
                assertEquals(ok, p.waitFor() == 0)
                return output
            }
            assertEquals(
                ModuleOption.entries.size,
                ModuleBridge.parse(run(ModuleBridge.inspect)).settings.size,
            )
            val script = ModuleBridge.updateScript(ModuleOption.Fast, "false", "true")
            assertEquals("saved", run(script).trim())
            assertEquals(
                fixture.replace("performance_mode=\"false\"", "performance_mode=\"true\""),
                settings.readText(),
            )
            run(script, false)
            assertThrows(IllegalArgumentException::class.java) {
                ModuleBridge.updateScript(ModuleOption.Mode, "tun", "bad; echo x")
            }
            File(temp, "run").mkdir()
            File(temp, "run/box.pid").writeText("178")
            assertFalse(ModuleBridge.parse(run(ModuleBridge.inspect)).running)
            val proc = File(temp, "proc/178").apply { mkdirs() }
            Files.createSymbolicLink(File(proc, "exe").toPath(), File(temp, "bin/mihomo").toPath())
            val yaml = File(temp, "mihomo/.box-dns.yaml")
            yaml.parentFile!!.mkdirs()
            yaml.writeText("external-controller: 127.0.0.1:18090\nsecret: DO_NOT_RETURN\n")
            File(proc, "cmdline").writeText("mihomo\u0000-f\u0000$yaml\u0000")
            val raw = run(ModuleBridge.inspect)
            assertFalse(raw.contains("DO_NOT_RETURN"))
            val m = ModuleBridge.parse(raw)
            assertEquals(18090, m.port)
            assertEquals(178L, m.pid)
        } finally {
            temp.deleteRecursively()
        }
    }
}
