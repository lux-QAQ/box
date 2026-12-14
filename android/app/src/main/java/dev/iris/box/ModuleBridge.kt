package dev.iris.box

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Only these literal settings can cross the app/root boundary. Never source settings.ini. */
internal enum class ModuleOption(
    val key: String,
    val label: String,
    val values: List<String> = listOf("false", "true"),
) {
    Boot("boot_auto_start", "开机自启"),
    Modify("auto_modify_config", "自动调整核心配置"),
    Mode("network_mode", "运行模式", listOf("tproxy", "tun", "redirect", "mixed", "enhance")),
    Fast("performance_mode", "性能模式"),
    Mixed("mihomo_mixed_stack", "TUN 混合栈"),
    Quic("quic", "允许 QUIC", listOf("disable", "enable")),
    Tcp("proxy_tcp", "代理 TCP"),
    Udp("proxy_udp", "代理 UDP"),
    IPv6("ipv6", "IPv6"),
    Dns("dns_hijack_mode", "DNS 劫持策略", listOf("disable", "tproxy", "redirect")),
    DnsTcp("dns_hijack_tcp", "劫持 TCP 查询"),
    DnsUdp("dns_hijack_udp", "劫持 UDP 查询"),
    Forward("mihomo_dns_forward", "DNS 转发", listOf("disable", "enable")),
    Network("enable_network_service_control", "随网络切换服务"),
    Wifi("use_module_on_wifi", "连接 Wi-Fi 时启用"),
    Mobile("use_module_on_wifi_disconnect", "断开 Wi-Fi 时启用"),
}

internal data class ModuleStatus(
    val installed: Boolean = false,
    val pid: Long = 0,
    val core: String = "",
    val port: Int = 9090,
    val settings: Map<ModuleOption, String> = emptyMap(),
    val applied: Map<ModuleOption, String> = emptyMap(),
    val failed: Boolean = false,
) {
    val running
        get() = pid > 1

    val pending
        get() =
            running && applied.any { (key, value) -> settings[key]?.let { it != value } == true }
}

internal object ModuleBridge {
    private const val root = "/data/adb/box"
    private val keys = ModuleOption.entries.joinToString("|") { it.key }
    // Check the process image, not just the existence of a PID file.
    val inspect =
        """
        cd $root 2>/dev/null || { echo absent; exit 0; }
        [ -f settings.ini ] || { echo absent; exit 0; }
        echo installed
        grep -E '^($keys)=' settings.ini
        p=$(cat run/box.pid 2>/dev/null)
        case "${'$'}p" in ''|*[!0-9]*) exit 0 ;; esac
        [ "${'$'}p" -gt 1 ] || exit 0
        exe=$(readlink /proc/"${'$'}p"/exe) || exit 0
        case "${'$'}exe" in $root/bin/mihomo|$root/bin/sing-box|$root/bin/xray|$root/bin/v2fly|$root/bin/hysteria) ;; *) exit 0 ;; esac
        echo "pid=${'$'}p"
        echo "core=${'$'}{exe##*/}"
        if [ "${'$'}exe" = "$root/bin/mihomo" ]; then
          cfg=$(tr '\000' '\n' < /proc/"${'$'}p"/cmdline | grep -A1 '^-f$' | tail -1)
          case "${'$'}cfg" in
            $root/mihomo/*.yaml|$root/mihomo/*.yml)
              grep -m1 '^external-controller:' "${'$'}cfg" | cut -d '#' -f 1 ;;
          esac
        fi
        echo applied
        grep -E '^($keys)=' run/state/runtime.iptables.env 2>/dev/null || :
    """
            .trimIndent()

    fun parse(raw: String): ModuleStatus {
        val lines = raw.lines()
        if (lines.first() != "installed") return ModuleStatus(failed = lines.first() != "absent")
        fun options(lines: List<String>) =
            ModuleOption.entries
                .mapNotNull { option ->
                    val entry = lines.singleOrNull { it.startsWith(option.key + "=") }
                    val value = entry?.substringAfter('=')?.trim()?.removeSurrounding("\"")
                    if (value != null && value in option.values) option to value else null
                }
                .toMap()
        val port =
            lines
                .firstOrNull { it.startsWith("external-controller:") }
                ?.substringAfterLast(':')
                ?.trim(' ', '"', '\'')
                ?.toIntOrNull()
        return ModuleStatus(
            true,
            lines.firstOrNull { it.startsWith("pid=") }?.drop(4)?.toLongOrNull() ?: 0,
            lines.firstOrNull { it.startsWith("core=") }?.drop(5).orEmpty(),
            port?.takeIf { it in 1..65535 } ?: 9090,
            options(lines.takeWhile { it != "applied" }),
            options(lines.dropWhile { it != "applied" }),
        )
    }

    fun read(): ModuleStatus =
        try {
            parse(shell(inspect))
        } catch (_: IOException) {
            ModuleStatus(failed = true)
        }

    fun updateScript(option: ModuleOption, old: String, value: String): String {
        require(old in option.values && value in option.values)
        val key = option.key
        return """
            set -e
            cd $root
            [ -f settings.ini ] && [ ! -L settings.ini ] || exit 1
            [ "$(grep -c '^$key=' settings.ini)" = 1 ] || exit 1
            grep -Eq '^$key=("$old"|$old)$' settings.ini || exit 1
            tmp=$(mktemp .iris.XXXXXX)
            trap 'rm -- "${'$'}tmp"' EXIT
            cp -p settings.ini "${'$'}tmp"
            sed 's/^$key=.*/$key="$value"/' settings.ini > "${'$'}tmp"
            grep -qx '$key="$value"' "${'$'}tmp"
            mv "${'$'}tmp" settings.ini
            trap - EXIT
            echo saved
        """
            .trimIndent()
    }

    fun change(option: ModuleOption, old: String, value: String): String {
        if (shell(updateScript(option, old, value)).trim() != "saved")
            throw IOException("写入失败，请刷新设置")
        return if (option == ModuleOption.Boot) "开机设置已保存" else "已保存，下次启动模块时生效"
    }

    private fun shell(script: String): String {
        val proc =
            ProcessBuilder("su", "-c", script).redirectError(java.io.File("/dev/null")).start()
        proc.outputStream.close()
        var result: String? = null
        val reader =
            thread(isDaemon = true) {
                result =
                    runCatching {
                            proc.inputStream.use { Engine.read(it, 16384).toString(Charsets.UTF_8) }
                        }
                        .getOrNull()
            }
        try {
            if (!proc.waitFor(20, TimeUnit.SECONDS) || proc.exitValue() != 0)
                throw IOException("请检查 Root 授权或刷新模块设置")
            reader.join(1000)
            return result ?: throw IOException("无法读取模块状态")
        } finally {
            if (proc.isAlive) proc.destroy()
            proc.inputStream.close()
        }
    }
}
