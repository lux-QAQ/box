package dev.iris.box

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import org.json.JSONArray

internal class IrisViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = Engine(app)
    private val prefs = engine.prefs
    private val mutable =
        MutableStateFlow(
            IrisState(
                theme = prefs.getInt("theme", 0),
                palette = prefs.getInt("palette", defaultPalette),
                dynamic = prefs.getBoolean("dynamic", false),
            )
        )
    val state = mutable.asStateFlow()
    private val data = MutableStateFlow(Traffic())
    val traffic = data.asStateFlow()
    private val test = MutableStateFlow(Probe())
    val probe = test.asStateFlow()
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    private val moduleDetections = Channel<Unit>(Channel.CONFLATED)
    val foundModule = moduleDetections.receiveAsFlow()
    private var testJob: Job? = null
    private var refreshJob: Job? = null
    private val latency =
        NodeLatency(viewModelScope, engine::delay) { name, result ->
            mutable.update { it.copy(delays = it.delays + (name to result)) }
        }

    fun notifyUser(message: String) {
        notices.trySend(message)
    }

    private val snapshots = SnapshotReader(engine)

    // Check liveness off the main thread. Do not parse large subscriptions on every tick.
    private var lastRootCheck = 0L

    suspend fun recheck(streaming: Boolean) {
        val s = state.value
        if (s.loading || s.busy || refreshJob?.isActive == true) return
        val now = android.os.SystemClock.elapsedRealtime()
        val rootDue = s.integrate && !s.module.failed && now - lastRootCheck >= 45000
        if (rootDue) lastRootCheck = now
        val changed =
            withContext(Dispatchers.IO) {
                val target = engine.active ?: return@withContext true
                if (rootDue && ModuleBridge.read() != s.module) return@withContext true
                if (streaming && s.online && !rootDue && data.value.down.isNotEmpty())
                    return@withContext false
                val probe = if (!s.pid && !s.external) Engine.Endpoint(9090, "", true) else target
                try {
                    val available =
                        engine.json(probe, "version", null).optString("version").isNotBlank()
                    available != s.online || s.authRequired
                } catch (_: java.net.ProtocolException) {
                    !s.authRequired
                } catch (_: Exception) {
                    s.online || s.authRequired || (s.external && !s.explicit && !s.managedModule)
                }
            }
        if (
            changed &&
                !state.value.busy &&
                state.value.port == s.port &&
                refreshJob?.isActive != true
        )
            refresh()
    }

    fun refresh() {
        if (state.value.busy) return
        refreshJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                try {
                    val snapshot = withContext(Dispatchers.IO) { snapshots.load(state.value) }
                    val next = snapshot.state
                    if (next.integrate) lastRootCheck = android.os.SystemClock.elapsedRealtime()
                    val swapped =
                        !Engine.sameEndpoint(engine.active, snapshot.endpoint) ||
                            next.selectedId != state.value.selectedId ||
                            next.online != state.value.online ||
                            next.module.pid != state.value.module.pid
                    engine.active = snapshot.endpoint
                    if (swapped) {
                        latency.cancel()
                        cancelProbe()
                        test.value = Probe()
                        data.value = Traffic()
                    }
                    mutable.value =
                        next.copy(
                            theme = state.value.theme,
                            palette = prefs.getInt("palette", defaultPalette),
                            groupName = if (swapped) "" else state.value.groupName,
                            delays = if (swapped) emptyMap() else state.value.delays,
                            dynamic = prefs.getBoolean("dynamic", false),
                        )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    latency.cancel()
                    engine.active = null
                    mutable.update {
                        it.copy(
                            loading = false,
                            online = false,
                            groups = emptyList(),
                            delays = emptyMap(),
                        )
                    }
                    notifyUser("配置读取失败，请检查订阅")
                }
            }
    }

    // Serialize changes, including across configuration changes. No secrets in error messages.
    private fun edit(operation: () -> String) {
        if (state.value.busy) return
        cancelProbe()
        cancelDelays()
        refreshJob?.cancel()
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                notifyUser(withContext(Dispatchers.IO) { operation() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: ModuleAlreadyRunning) {
                if (!state.value.integrate) moduleDetections.trySend(Unit)
                else notifyUser(e.message.orEmpty())
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                notifyUser(
                    if (e is IOException && msg.length in 1..65 && '/' !in msg && ':' !in msg) msg
                    else "操作未完成，请检查订阅格式或 Root 权限"
                )
            } finally {
                mutable.update { it.copy(busy = false, loading = true) }
                refresh()
            }
        }
    }

    fun command(action: String) = edit {
        if (state.value.external) throw IOException("外部服务请在所属模块中操作")
        if (action == "start" && engine.profile().pid) throw IOException("存在内置运行记录，请先确认服务状态")
        if (action != "stop") snapshots.beforeStart()
        engine.command(action)
    }

    fun core(option: CoreChoice, value: String) = edit {
        require(value in option.values)
        prefs.edit().putString("core." + option.key, value).commit()
        if (state.value.pid) "已保存，重启内置服务后生效" else "已保存"
    }

    fun integrate(enable: Boolean) = edit {
        prefs.edit().putBoolean("integrate", enable).commit()
        if (enable) "已开启模块识别" else "已关闭 Root 读取"
    }

    fun changeModule(option: ModuleOption, old: String, value: String) = edit {
        check(state.value.integrate && state.value.module.installed)
        ModuleBridge.change(option, old, value)
    }

    fun palette(index: Int) {
        prefs.edit().putInt("palette", index).putBoolean("dynamic", false).apply()
        mutable.update { it.copy(palette = index, dynamic = false) }
    }

    fun add(url: String, name: String) = edit {
        engine.download("", name.trim().ifEmpty { "网络订阅" }, url.trim())
    }

    fun importFile(uri: Uri) = edit {
        require(uri.scheme == "content")
        val bytes =
            engine.app.contentResolver.openInputStream(uri)?.use { Engine.read(it, Profiles.LIMIT) }
                ?: throw IOException("文件不可读")
        engine.importData("", "本地订阅 ${engine.ids().size + 1}", "", bytes)
    }

    fun activate(s: Subscription) = edit {
        prefs.edit().putString("active", s.id).commit()
        "已切换订阅"
    }

    fun rename(s: Subscription, name: String) = edit {
        prefs.edit().putString("${s.id}.name", name.trim()).commit()
        "已重命名"
    }

    fun update(s: Subscription) = edit {
        engine.download(s.id, s.name, prefs.getString("${s.id}.url", ""))
    }

    fun delete(s: Subscription) = edit {
        engine.delete(s.id)
        "已删除订阅"
    }

    fun mode(tun: Boolean) = edit {
        prefs.edit().putString("mode", if (tun) "tun" else "tproxy").commit()
        "转发模式已更新"
    }

    fun performance(tcp: Boolean, enabled: Boolean) = edit {
        prefs.edit().putBoolean(if (tcp) Engine.TCP else Engine.LOW, enabled).commit()
        if (state.value.pid) "已保存，重启服务后生效" else "已保存"
    }

    fun theme(index: Int, dynamic: Boolean) {
        prefs.edit().putInt("theme", index).putBoolean("dynamic", dynamic).apply()
        mutable.update { it.copy(theme = index, dynamic = dynamic) }
    }

    fun controller(port: Int?, secret: String) = edit {
        if (port == null) prefs.edit().remove("explicit").remove("port").remove("secret").commit()
        else {
            require(port in 1..65535 && secret.none { it.isISOControl() })
            prefs
                .edit()
                .putBoolean("explicit", true)
                .putInt("port", port)
                .putString("secret", secret)
                .commit()
        }
        "控制接口已更新"
    }

    fun group(name: String) {
        cancelDelays()
        cancelProbe()
        test.value = Probe()
        mutable.update { it.copy(groupName = name) }
    }

    fun select(node: Node) {
        val s = state.value
        val g = s.group ?: return
        if (!g.selectable || s.busy || node.name == g.selected) return
        test.value = Probe()
        data.value = Traffic()
        if (s.online)
            edit {
                engine.select(g.name, node.name)
                "已切换节点"
            }
        else {
            prefs.edit().putString("${s.selectedId}.node", node.name).apply()
            mutable.update {
                it.copy(
                    groups =
                        it.groups.map { v ->
                            if (v.name == g.name) v.copy(selected = node.name) else v
                        }
                )
            }
        }
    }

    fun cancelDelays() {
        latency.cancel()
        mutable.update {
            if (CHECKING in it.delays.values)
                it.copy(delays = it.delays.filterValues { value -> value != CHECKING })
            else it
        }
    }

    fun checkNodes(nodes: List<Node>) {
        val s = state.value
        val target = engine.active ?: return
        if (!s.online || s.loading || s.busy || CHECKING in s.delays.values) return
        val names = nodes.take(MAX_NODE_TESTS).map { it.name }.distinct()
        if (names.isEmpty()) return
        mutable.update { it.copy(delays = it.delays + names.associateWith { CHECKING }) }
        latency.start(target, names)
    }

    suspend fun monitor() =
        withContext(Dispatchers.IO) {
            data.value = Traffic()
            try {
                runInterruptible { engine.monitor { d, u -> data.update { it.sample(d, u) } } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                /* controller can go away during stop */
            }
        }

    fun cancelProbe() {
        testJob?.cancel()
        if (test.value.running) test.value = Probe()
    }

    fun startProbe() {
        val s = state.value
        if (!s.online) {
            notifyUser("请先连接代理")
            return
        }
        if (test.value.running) return
        test.value = Probe(running = true)
        testJob =
            viewModelScope.launch {
                try {
                    runInterruptible(Dispatchers.IO) {
                        engine.probe { i, ms, location ->
                            if (i > 0 && isActive)
                                test.update {
                                    val colo =
                                        when {
                                            location.isBlank() -> it.location
                                            it.location.isBlank() || it.location == location ->
                                                location
                                            else -> "多机房"
                                        }
                                    it.copy(samples = it.samples + ms, location = colo)
                                }
                        }
                    }
                    val result = test.value.copy(running = false)
                    test.value = result
                    if (result.samples.size != 20) return@launch
                    val time = SimpleDateFormat("MM/dd HH:mm", Locale.CHINA).format(Date())
                    val tag =
                        listOfNotNull(
                                s.modeLabel,
                                "R2".takeIf { s.activeFast },
                                "TCP".takeIf { s.activeTcp },
                            )
                            .joinToString(" ")
                    val record =
                        "${s.group?.selected.orEmpty()} · $tag\n$time   ${result.location}   ${result.median} ms · 抖动 ${result.jitter} ms"
                    history(listOf(record) + state.value.history.take(11))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    test.value = Probe()
                    notifyUser("采样失败，请检查节点或本机混合端口")
                }
            }
    }

    fun history(entries: List<String>) {
        prefs.edit().putString("results", JSONArray(entries).toString()).apply()
        mutable.update { it.copy(history = entries) }
    }
}
