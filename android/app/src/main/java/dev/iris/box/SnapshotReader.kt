package dev.iris.box

import org.json.JSONArray

/** Maps private storage and the local control API to displayable data on the I/O dispatcher. */
internal class SnapshotReader(private val engine: Engine) {
    private val prefs
        get() = engine.prefs

    // Only snapshot data enters Compose. The JSON controller response never lives in UI state.
    private val discovery = ControllerDiscovery(engine)

    fun beforeStart() = discovery.beforeStart()

    class Snapshot(val state: IrisState, val endpoint: Engine.Endpoint)

    fun load(before: IrisState): Snapshot {
        val p = engine.profile()
        val target = discovery.resolve(p.pid)
        val external = target.endpoint.external
        var locked = target.locked
        val live =
            if (
                (p.pid || external) &&
                    !locked &&
                    !(external &&
                        target.module.running &&
                        target.module.core != "mihomo" &&
                        !prefs.getBoolean("explicit", false))
            ) {
                runCatching { engine.groups(target.endpoint) }
                    .onFailure { locked = it is java.net.ProtocolException }
                    .getOrNull()
            } else null
        val source = live ?: if (p.initialized && !p.pid && !external) engine.offline(p) else null
        val groups =
            source?.keys.orEmpty().mapNotNull { key ->
                val group = source?.get(key) ?: return@mapNotNull null
                val all = group.optJSONArray("all") ?: return@mapNotNull null
                Group(
                    key,
                    group.optString("now"),
                    group.optString("type").equals("Selector", true),
                    List(all.length()) { index ->
                        val name = all.optString(index)
                        Node(name, source.get(name)?.optString("type") ?: "代理")
                    },
                )
            }
        val subscriptions =
            engine.ids().map { id ->
                Subscription(
                    id,
                    prefs.getString("$id.name", "").orEmpty(),
                    prefs.getInt("$id.size", 0),
                    prefs.getInt("$id.aliases", 0),
                    !prefs.getString("$id.url", "").isNullOrBlank(),
                )
            }
        val history =
            runCatching { JSONArray(prefs.getString("results", "[]")) }.getOrElse { JSONArray() }
        return Snapshot(
            before.copy(
                subscriptions = subscriptions,
                selectedId = p.id,
                groups = groups,
                mode = p.mode,
                online = live != null,
                pid = p.pid && !external,
                fast = p.low,
                tcp = p.tcp,
                activeFast =
                    !external && (if (p.pid) prefs.getBoolean("applied.fast", p.low) else p.low),
                activeTcp =
                    !external && (if (p.pid) prefs.getBoolean("applied.tcp", p.tcp) else p.tcp),
                delays =
                    if (
                        before.selectedId == p.id &&
                            before.external == external &&
                            before.port == target.endpoint.port &&
                            live != null
                    )
                        before.delays
                    else emptyMap(),
                external = external,
                port = target.endpoint.port,
                authRequired = locked,
                explicit = prefs.getBoolean("explicit", false),
                module = target.module,
                overrides =
                    CoreChoice.entries.associateWith { option ->
                        prefs.getString("core." + option.key, null)?.takeIf { it in option.values }
                            ?: option.values.first()
                    },
                integrate = prefs.getBoolean("integrate", false),
                palette = prefs.getInt("palette", defaultPalette),
                dynamic = prefs.getBoolean("dynamic", false),
                history = List(history.length()) { history.optString(it) },
                loading = false,
                busy = false,
            ),
            target.endpoint,
        )
    }
}
