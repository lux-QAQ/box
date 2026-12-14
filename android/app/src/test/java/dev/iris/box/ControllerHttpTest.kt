package dev.iris.box

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Only bind loopback on a random port. No forwarding service or external requests. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ControllerHttpTest {
    @Test
    fun remoteGroupsAndAuthenticationStateWithoutPrivatePid() {
        val engine = Engine(RuntimeEnvironment.getApplication())
        val reader = SnapshotReader(engine)
        val socket = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
        socket.use {
            socket.soTimeout = 4000
            val server = FutureTask {
                repeat(2) { index ->
                    socket.accept().use { client ->
                        client.soTimeout = 4000
                        val headers =
                            client
                                .getInputStream()
                                .bufferedReader()
                                .lineSequence()
                                .takeWhile { it.isNotEmpty() }
                                .toList()
                        assertTrue(headers.first().startsWith("GET /proxies "))
                        assertTrue(headers.any { it.equals("Authorization: Bearer fixture", true) })
                        val status = if (index == 0) "200 OK" else "401 Unauthorized"
                        val data =
                            if (index == 0)
                                """{"proxies":{"Proxy":{"type":"Selector","all":["Demo"],"now":"Demo"},"Demo":{"type":"ss"}}}"""
                            else "{}"
                        val reply =
                            "HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: ${data.length}\r\n\r\n$data"
                        client.getOutputStream().write(reply.toByteArray())
                    }
                }
            }
            thread(isDaemon = true) { server.run() }
            engine.prefs
                .edit()
                .putBoolean("explicit", true)
                .putInt("port", socket.localPort)
                .putString("secret", "fixture")
                .commit()
            val live = reader.load(IrisState()).state
            assertTrue(live.online && live.external && !live.pid)
            assertEquals("Demo", live.group?.selected)
            val denied = reader.load(live).state
            server.get()
            assertFalse(denied.online)
            assertTrue(denied.authRequired && denied.external && denied.groups.isEmpty())
        }
    }
}
