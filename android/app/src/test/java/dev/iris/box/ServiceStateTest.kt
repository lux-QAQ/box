package dev.iris.box

import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ServiceStateTest {
    private val idle = IrisState(loading = false)
    private val running = ModuleStatus(true, 731, "mihomo")
    private val sub = Subscription("test", "测试订阅", 2, 0, false)

    @Test
    fun actionsFollowVerifiedOwnerAndAuthentication() {
        val configured = idle.copy(selectedId = sub.id, subscriptions = listOf(sub))
        assertEquals(ServiceAction.Add, idle.service.action)
        assertEquals(ServiceAction.Start, configured.service.action)
        assertEquals(ServiceAction.Stop, configured.copy(pid = true, online = true).service.action)
        assertEquals(ServiceAction.Inspect, configured.copy(pid = true).service.action)
        val module = configured.copy(external = true, module = running)
        assertEquals("运行中", module.status)
        assertEquals(ServiceAction.Inspect, module.service.action)
        assertEquals(ServiceAction.Access, module.copy(authRequired = true).service.action)
        assertEquals(ServiceAction.Inspect, module.copy(online = true).service.action)
        val group = Group("test", "A", true, listOf(Node("A", "demo")))
        val connected = module.copy(online = true, groups = listOf(group))
        assertEquals(ServiceAction.Speed, connected.service.action)
        assertEquals(
            ServiceAction.Stop,
            connected.copy(external = false, pid = true).service.action,
        )
        assertEquals(ServiceAction.Wait, module.copy(busy = true).service.action)
        assertEquals(ServiceAction.Connect, configured.copy(external = true).service.action)
        assertEquals(ServiceAction.Inspect, configured.copy(module = running).service.action)
    }

    @Test
    fun sortFastestFirstWithoutTouchingSource() {
        val group =
            Group("Demo", "A", true, listOf("A", "B", "C", "D", "E").map { Node(it, "demo") })
        val delays = mapOf("A" to 0, "B" to 245, "D" to 33, "E" to FAILED)
        assertEquals(
            listOf("D", "B", "C", "A", "E"),
            visibleNodes(group, "", true, delays).map { it.name },
        )
        assertEquals("B", visibleNodes(group, " b ", true, delays).single().name)
        assertEquals("A", group.nodes.first().name)
    }

    @Test
    fun boundedBatchDistinguishesErrorsAndKeepsEndpoint() = runBlocking {
        val results = mutableMapOf<String, Int>()
        val peak = AtomicInteger()
        val active = AtomicInteger()
        val local = Engine.Endpoint(19090, "", false)
        val runner =
            NodeLatency(
                this,
                { endpoint, name ->
                    assertSame(local, endpoint)
                    val n = active.incrementAndGet()
                    peak.updateAndGet { maxOf(it, n) }
                    try {
                        Thread.sleep(5)
                        when (name) {
                            "0" -> throw SocketTimeoutException()
                            "1" -> throw java.io.IOException()
                            else -> 18
                        }
                    } finally {
                        active.decrementAndGet()
                    }
                },
            ) { name, ms ->
                results[name] = ms
            }
        runner.start(local, (0..44).map { it.toString() })
        withTimeout(5000) { while (results.size < MAX_NODE_TESTS) delay(10) }
        assertTrue(peak.get() in 1..4)
        assertEquals(0, results["0"])
        assertEquals(FAILED, results["1"])
        assertEquals(18, results["2"])
        assertEquals(MAX_NODE_TESTS, results.size)
    }

    @Test
    fun canceledSessionCannotDeliverStaleResults() = runBlocking {
        val queue = mutableListOf<String>()
        val runner =
            NodeLatency(
                this,
                { _, _ ->
                    Thread.sleep(30)
                    90
                },
            ) { name, _ ->
                queue.add(name)
            }
        runner.start(Engine.Endpoint(9090, "", true), listOf("old"))
        yield()
        runner.start(Engine.Endpoint(19090, "", false), listOf("new"))
        withTimeout(4000) { while ("new" !in queue) delay(10) }
        assertEquals(listOf("new"), queue)
    }
}
