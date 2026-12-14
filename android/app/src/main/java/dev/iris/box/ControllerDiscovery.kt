package dev.iris.box

import java.io.IOException
import java.net.ProtocolException

/** Auto-discovery never sends credentials. Private tokens only accompany the owner's endpoint. */
internal class ControllerDiscovery(
    private val engine: Engine,
    private val readModule: () -> ModuleStatus = ModuleBridge::read,
    private val probe: (Engine.Endpoint) -> Boolean = {
        engine.json(it, "version", null).optString("version").isNotBlank()
    },
) {
    private val prefs
        get() = engine.prefs

    class Target(
        val endpoint: Engine.Endpoint,
        val module: ModuleStatus,
        val locked: Boolean = false,
    )

    fun resolve(owned: Boolean, forceRoot: Boolean = false): Target {
        val root = forceRoot || prefs.getBoolean("integrate", false)
        val module = if (root) readModule() else ModuleStatus()
        val internal = Engine.Endpoint(19090, prefs.getString("token", ""), false)
        if (owned && runCatching { probe(internal) }.getOrDefault(false))
            return Target(internal, module)
        if (!owned && !forceRoot && prefs.getBoolean("explicit", false))
            return Target(
                Engine.Endpoint(prefs.getInt("port", 9090), prefs.getString("secret", ""), true),
                module,
            )
        val port = if (module.running) module.port else 9090
        val candidate = Engine.Endpoint(port, "", true)
        if (module.running) return Target(candidate, module)
        try {
            if (probe(candidate)) return Target(candidate, module)
        } catch (_: ProtocolException) {
            return Target(candidate, module, true)
        } catch (_: Exception) {
            // No compatible controller on the default module port.
        }
        return Target(internal, module)
    }

    fun beforeStart() {
        val target = resolve(false, true)
        if (target.module.failed) throw IOException("无法核实模块状态，请检查 Root 授权")
        if (target.endpoint.external) throw IOException("已检测到运行中的服务，请先停止原代理")
    }
}
