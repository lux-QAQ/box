package dev.iris.box

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.*
import dev.iris.box.ModuleOption.*

private class Category(val title: String, val icon: Int, vararg val options: ModuleOption)

private val categories =
    listOf(
        Category("启动与转发", R.drawable.iris_power_settings_new, Boot, Modify, Mode),
        Category("性能与协议", R.drawable.iris_speed, Fast, Mixed, Quic, IPv6, Tcp, Udp),
        Category("DNS", R.drawable.iris_dns, Dns, Forward, DnsTcp, DnsUdp),
        Category("网络切换", R.drawable.iris_settings_ethernet, Network, Wifi, Mobile),
    )

@Composable
internal fun ModuleSettings(s: IrisState, model: IrisViewModel) {
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var ask by remember { mutableStateOf(false) }
    val module = s.module
    Panel {
        OptionRow(
            R.drawable.iris_hub,
            "Box 模块联动",
            when {
                !s.integrate -> "使用 Root 识别自启服务与配置"
                module.failed -> "授权失败，请检查 Root 后刷新"
                module.running ->
                    "${module.core} · PID ${module.pid} · ${module.applied[Mode] ?: module.settings[Mode].orEmpty()}"
                module.installed -> "已安装 · 未检测到运行进程"
                else -> "未找到 /data/adb/box"
            },
        ) {
            Switch(
                s.integrate,
                { if (it) ask = true else model.integrate(false) },
                enabled = !s.busy,
            )
        }
        if (module.installed) {
            categories.forEachIndexed { i, category ->
                val entries = category.options.filter { it in module.settings }
                if (entries.isNotEmpty()) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 18.dp),
                        color = colors.surfaceContainer,
                    )
                    val expanded = open == i
                    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "fold")
                    OptionRow(
                        category.icon,
                        category.title,
                        entries.take(2).joinToString(" · ") { item ->
                            val current = module.settings.getValue(item)
                            val friendly =
                                when (current) {
                                    "true",
                                    "enable" -> "开"
                                    "false",
                                    "disable" -> "关"
                                    else -> current.uppercase()
                                }
                            item.label + " " + friendly
                        },
                        { open = if (expanded) -1 else i },
                    ) {
                        Box(Modifier.rotate(angle)) {
                            Glyph(R.drawable.iris_expand_more, tint = colors.primary)
                        }
                    }
                    AnimatedVisibility(expanded) {
                        Column(
                            Modifier.padding(start = 22.dp, end = 18.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            entries.forEach { item ->
                                val value = module.settings.getValue(item)
                                val applied = module.applied[item]
                                val enabled =
                                    !s.busy &&
                                        !s.loading &&
                                        when (item) {
                                            DnsTcp,
                                            DnsUdp -> module.settings[Dns] != "disable"
                                            Wifi,
                                            Mobile -> module.settings[Network] != "false"
                                            Mixed ->
                                                module.settings[Mode] == "tun" &&
                                                    module.settings[Fast] == "true"
                                            else -> true
                                        }
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.label, style = fonts.bodyMedium)
                                        if (applied != null && applied != value)
                                            Text(
                                                "运行中 · $applied",
                                                style = fonts.labelSmall,
                                                color = colors.primary,
                                            )
                                    }
                                    if (item.values.size == 2) {
                                        Switch(
                                            value == item.values.last(),
                                            {
                                                model.changeModule(
                                                    item,
                                                    value,
                                                    item.values[if (it) 1 else 0],
                                                )
                                            },
                                            enabled = enabled,
                                        )
                                    } else {
                                        var choosing by remember { mutableStateOf(false) }
                                        Box {
                                            FilledTonalButton(
                                                { choosing = true },
                                                enabled = enabled,
                                            ) {
                                                Text(
                                                    if (value == "disable") "关闭"
                                                    else value.uppercase()
                                                )
                                                Glyph(R.drawable.iris_expand_more, size = 18.dp)
                                            }
                                            DropdownMenu(choosing, { choosing = false }) {
                                                item.values.forEach { option ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                if (option == "disable") "关闭"
                                                                else option.uppercase()
                                                            )
                                                        },
                                                        onClick = {
                                                            choosing = false
                                                            if (value != option)
                                                                model.changeModule(
                                                                    item,
                                                                    value,
                                                                    option,
                                                                )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Hint(
                                when (i) {
                                    1 -> "混合栈仅用于符合条件的 TUN 性能模式。关闭 QUIC 会拦截 UDP 443。"
                                    2 -> "关闭 DNS 劫持后，TCP 与 UDP 劫持开关不再生效。"
                                    3 -> "后两项仅在启用网络切换控制后生效。"
                                    else -> "仅修改 Box 模块，内置服务使用独立配置。"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    if (module.installed) Hint(if (module.pending) "运行状态与已存设置不同，请在模块中重启服务。" else "转发设置在下次启动模块时生效。")
    if (ask)
        Confirm(
            "启用模块联动",
            "允许通过 Root 读取 Box 的运行进程、控制端口和下方配置项。手动修改时才写入模块设置。不会导入订阅或控制密钥。",
            "继续",
            { ask = false },
        ) {
            model.integrate(true)
        }
}

@Composable
internal fun Swatches(s: IrisState, model: IrisViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Ink.entries.forEachIndexed { index, ink ->
            val chosen = s.palette == index && !s.dynamic
            val halo by animateDpAsState(if (chosen) 3.dp else 0.dp, label = "ink")
            Column(
                Modifier.weight(1f).clickable { model.palette(index) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(46.dp)
                        .then(
                            if (chosen) Modifier.border(halo, colors.primary, CircleShape)
                            else Modifier
                        )
                        .padding(5.dp)
                        .background(ink.light.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen)
                        Glyph(
                            R.drawable.iris_check,
                            "已选中",
                            androidx.compose.ui.graphics.Color.White,
                        )
                }
                Text(
                    ink.title,
                    style = fonts.labelMedium,
                    color = if (chosen) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
    }
}
