package dev.iris.box

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class Subscription(
    val id: String,
    val name: String,
    val size: Int,
    val aliases: Int,
    val remote: Boolean,
)

internal data class Node(val name: String, val protocol: String)

internal data class Group(
    val name: String,
    val selected: String,
    val selectable: Boolean,
    val nodes: List<Node>,
)

internal data class Traffic(val down: List<Long> = emptyList(), val up: List<Long> = emptyList()) {
    fun sample(d: Long, u: Long) = Traffic(down.takeLast(29) + d, up.takeLast(29) + u)
}

internal data class Probe(
    val running: Boolean = false,
    val samples: List<Int> = emptyList(),
    val location: String = "",
) {
    val median: String
        get() {
            if (samples.isEmpty()) return "—"
            val sorted = samples.sorted()
            return ((sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2.0)
                .roundToInt()
                .toString()
        }

    val jitter: String
        get() =
            if (samples.size < 2) "—"
            else "%.1f".format(Locale.US, samples.zipWithNext { a, b -> abs(a - b) }.average())
}

internal data class IrisState(
    val subscriptions: List<Subscription> = emptyList(),
    val selectedId: String = "",
    val groups: List<Group> = emptyList(),
    val groupName: String = "",
    val mode: String = "tproxy",
    val fast: Boolean = true,
    val tcp: Boolean = false,
    val activeFast: Boolean = true,
    val activeTcp: Boolean = false,
    val theme: Int = 0,
    val dynamic: Boolean = false,
    val online: Boolean = false,
    val pid: Boolean = false,
    val busy: Boolean = false,
    val loading: Boolean = true,
    val overrides: Map<CoreChoice, String> = emptyMap(),
    val module: ModuleStatus = ModuleStatus(),
    val integrate: Boolean = false,
    val explicit: Boolean = false,
    val authRequired: Boolean = false,
    val palette: Int = 0,
    val external: Boolean = false,
    val port: Int = 19090,
    val delays: Map<String, Int> = emptyMap(),
    val history: List<String> = emptyList(),
) {
    val current
        get() = subscriptions.find { it.id == selectedId }

    val group
        get() = groups.find { it.name == groupName } ?: groups.firstOrNull()

    val managedModule
        get() = external && module.running && (!explicit || port == module.port)

    val modeLabel
        get() =
            when {
                managedModule ->
                    (module.applied[ModuleOption.Mode]
                            ?: module.settings[ModuleOption.Mode]
                            ?: "模块")
                        .uppercase()
                external -> "本机接口"
                mode == "tun" -> "TUN"
                else -> "TProxy"
            }

    val owner
        get() =
            when {
                managedModule -> "Box 模块"
                external -> if (explicit) "外部接口" else "本机 Mihomo"
                else -> "Box Iris"
            }

    val running
        get() = online || managedModule || authRequired

    val status
        get() =
            when {
                busy -> "处理中"
                loading -> "检测中"
                online -> "已连接"
                managedModule -> "运行中"
                authRequired -> "待授权"
                pid -> "待确认"
                else -> "未连接"
            }

    val locked
        get() = busy || pid || loading
}
