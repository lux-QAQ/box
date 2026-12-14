package dev.iris.box

import java.net.SocketTimeoutException
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal const val MAX_NODE_TESTS = 32
internal const val CHECKING = -1
internal const val FAILED = -2

internal fun visibleNodes(
    group: Group?,
    query: String,
    byDelay: Boolean,
    delays: Map<String, Int>,
): List<Node> {
    val term = query.trim()
    val matches = group?.nodes.orEmpty().filter { it.name.contains(term, true) }
    return if (!byDelay) matches
    else
        matches.sortedBy {
            val result = delays[it.name]
            when {
                result == null -> Int.MAX_VALUE - 2
                result == CHECKING -> Int.MAX_VALUE - 1
                result <= 0 -> Int.MAX_VALUE
                else -> result
            }
        }
}

/** Only one batch is live. A canceled worker never delivers a result into a new session. */
internal class NodeLatency(
    private val scope: CoroutineScope,
    private val measure: (Engine.Endpoint, String) -> Int,
    private val deliver: (String, Int) -> Unit,
) {
    private val slots = Semaphore(4)
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun start(target: Engine.Endpoint, names: List<String>) {
        cancel()
        job =
            scope.launch {
                for (name in names.distinct().take(MAX_NODE_TESTS)) launch {
                    slots.withPermit {
                        val result =
                            runInterruptible(Dispatchers.IO) {
                                try {
                                    measure(target, name)
                                } catch (_: SocketTimeoutException) {
                                    0
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    FAILED
                                }
                            }
                        ensureActive()
                        deliver(name, result)
                    }
                }
            }
    }
}
