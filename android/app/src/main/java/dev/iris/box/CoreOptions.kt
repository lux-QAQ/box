package dev.iris.box

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal enum class CoreChoice(val key: String, val title: String, vararg val values: String) {
    Concurrent("concurrent", "TCP 并发连接", "on", "off"),
    Delay("delay", "统一延迟测试", "off", "on"),
    Log("log", "日志级别", "warning", "error", "info", "silent"),
    Stack("stack", "TUN 协议栈", "auto", "mixed", "gvisor", "system"),
    Mtu("mtu", "TUN MTU", "9000", "1500", "1400", "1280"),
}

@Composable
internal fun CoreOptions(s: IrisState, model: IrisViewModel) {
    var show by rememberSaveable { mutableStateOf(false) }
    Panel {
        OptionRow(
            R.drawable.iris_tune,
            "内核覆写",
            if (s.mode == "tun") "连接、日志、协议栈与 MTU" else "连接、延迟与日志",
            { show = !show },
        ) {
            Glyph(if (show) R.drawable.iris_close else R.drawable.iris_expand_more)
        }
        AnimatedVisibility(show) {
            Column(Modifier.padding(bottom = 12.dp)) {
                CoreChoice.entries.forEach { option ->
                    if (s.mode == "tun" || option !in listOf(CoreChoice.Stack, CoreChoice.Mtu)) {
                        val value = s.overrides[option] ?: option.values.first()
                        ListItem(
                            headlineContent = { Text(option.title) },
                            colors =
                                ListItemDefaults.colors(
                                    containerColor = colors.surfaceContainerLowest
                                ),
                            trailingContent = {
                                if ("on" in option.values)
                                    Switch(
                                        value == "on",
                                        { model.core(option, if (it) "on" else "off") },
                                        enabled = !s.busy,
                                    )
                                else {
                                    var expand by remember { mutableStateOf(false) }
                                    Box {
                                        FilledTonalButton({ expand = true }, enabled = !s.busy) {
                                            Text(if (value == "auto") "跟随 R2" else value)
                                        }
                                        DropdownMenu(expand, { expand = false }) {
                                            option.values.forEach { v ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(if (v == "auto") "跟随 R2" else v)
                                                    },
                                                    onClick = {
                                                        expand = false
                                                        model.core(option, v)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                Text(
                    "下次启动内置服务生效。指定协议栈会覆盖 R2 自动选择。",
                    Modifier.padding(horizontal = 18.dp),
                    style = fonts.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
