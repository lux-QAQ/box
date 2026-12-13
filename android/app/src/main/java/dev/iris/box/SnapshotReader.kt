package dev.iris.box

import org.json.JSONArray

/** Maps private storage and the local control API to displayable data on the I/O dispatcher. */
internal class SnapshotReader(private val engine: Engine) {
    private val prefs
        get() = engine.prefs

    // Only snapshot data enters Compose. The JSON controller response never lives in UI state.
    fun load(before: IrisState): IrisState {
        val p = engine.profile()
        val external = prefs.getBoolean("explicit", false)
        val live = if (p.pid || external) runCatching { engine.groups() }.getOrNull() else null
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
        return before.copy(
            subscriptions = subscriptions,
            selectedId = p.id,
            groups = groups,
            mode = p.mode,
            online = live != null,
            pid = p.pid,
            fast = p.low,
            tcp = p.tcp,
            activeFast =
                !external && (if (p.pid) prefs.getBoolean("applied.fast", p.low) else p.low),
            activeTcp = !external && (if (p.pid) prefs.getBoolean("applied.tcp", p.tcp) else p.tcp),
            delays = if (before.selectedId == p.id && live != null) before.delays else emptyMap(),
            external = external,
            port = prefs.getInt("port", 19090),
            dynamic = prefs.getBoolean("dynamic", false),
            history = List(history.length()) { history.optString(it) },
            loading = false,
            busy = false,
        )
    }
}
