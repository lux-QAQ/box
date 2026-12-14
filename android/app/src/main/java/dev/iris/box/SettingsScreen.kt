package dev.iris.box

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*

private enum class Prompt {
    TCP,
    Controller,
    About,
}

@Composable
internal fun SettingsScreen(s: IrisState, model: IrisViewModel, command: (String) -> Unit) {
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Section("服务与控制") }
        item {
            Panel {
                OptionRow(
                    R.drawable.iris_dns,
                    if (s.explicit) "手动控制接口" else "自动发现",
                    when {
                        s.authRequired -> "端口 ${s.port} 需要密钥 · 点按配置"
                        s.external -> "${s.owner}  ·  127.0.0.1:${s.port}"
                        else -> "本机 9090   ·   内置 19090"
                    },
                    {
                        if (!s.locked) prompt = Prompt.Controller
                        else model.notifyUser("请先停止内置代理并等待操作完成")
                    },
                )
            }
        }
        item { ModuleSettings(s, model) }
        if (s.external) {
            item { Hint("此处管理外部节点和流量。启停请使用原模块，避免中断其他代理进程。") }
        } else {
            item { Section("内置服务") }
            item {
                Panel {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChoiceRow(
                            listOf("TProxy", "TUN"),
                            if (s.mode == "tun") 1 else 0,
                            !s.locked && !s.external,
                        ) {
                            model.mode(it == 1)
                        }
                        Text(
                            if (s.pid) "切换模式前请先停止代理"
                            else if (s.external) "当前连接外部控制接口"
                            else if (s.mode == "tproxy") "透明代理 · 不使用 TUN 协议栈"
                            else "虚拟网卡 · 可在下方选择协议栈与 MTU",
                            style = fonts.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Section("性能") }
            item {
                Panel {
                    OptionRow(R.drawable.iris_speed, "R2 性能模式", "连接标记复用与 TUN 混合栈") {
                        Switch(
                            s.fast,
                            { model.performance(false, it) },
                            enabled = !s.busy && !s.external,
                        )
                    }
                    OptionRow(R.drawable.iris_settings_ethernet, "TCP 对照", "拒绝代理范围的 UDP 443") {
                        Switch(
                            s.tcp,
                            { if (it) prompt = Prompt.TCP else model.performance(true, false) },
                            enabled = !s.busy && !s.external,
                        )
                    }
                }
            }
            item {
                val pending = s.pid && (s.activeFast != s.fast || s.activeTcp != s.tcp)
                Hint(if (pending) "更改尚未应用，请重启服务后再测速。" else "配置在下次启动时生效。TProxy 的连接标记优化取决于系统内核支持。")
            }
            item { CoreOptions(s, model) }
            if (s.pid)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button({ command("restart") }, Modifier.weight(1f), enabled = !s.busy) {
                            Text("重启服务")
                        }
                        OutlinedButton(
                            { command("stop") },
                            Modifier.weight(1f),
                            enabled = !s.busy,
                        ) {
                            Text("停止服务")
                        }
                    }
                }
        }
        item { Section("外观") }
        item {
            Panel {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    ChoiceRow(listOf("跟随系统", "浅色", "深色"), s.theme, true) {
                        model.theme(it, s.dynamic)
                    }
                }
                Swatches(s, model)
                if (Build.VERSION.SDK_INT >= 31)
                    OptionRow(R.drawable.iris_auto_awesome, "动态配色", "使用系统壁纸颜色") {
                        Switch(s.dynamic, { model.theme(s.theme, it) })
                    }
            }
        }
        item { Section("应用") }
        item {
            Panel {
                OptionRow(
                    R.drawable.iris_info,
                    "关于 Box Iris",
                    "${BuildConfig.VERSION_NAME}  ·  ARM64",
                    { prompt = Prompt.About },
                )
            }
        }
    }
    val close = { prompt = null }
    when (prompt) {
        Prompt.TCP ->
            Confirm("启用 TCP 对照", "浏览器可能回落至 TCP，其他使用 UDP 443 的应用也会受影响。", "启用", close) {
                model.performance(true, true)
            }
        Prompt.Controller -> ControllerDialog(if (s.external) s.port else 9090, model, close)
        Prompt.About ->
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Box Iris") },
                text = {
                    Text(
                        "${BuildConfig.VERSION_NAME}  ·  ARM64  ·  GPL-3.0\n\nJetpack Compose · Material 3\nMihomo ${BuildConfig.MIHOMO}\n路由组件基于 boxproxy/boxproxy 开源代码。\n\n升级或卸载前，请先停止代理。"
                    )
                },
                confirmButton = { TextButton(close) { Text("关闭") } },
            )
        null -> Unit
    }
}

@Composable
private fun ChoiceRow(
    options: List<String>,
    selected: Int,
    enabled: Boolean,
    change: (Int) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainer).padding(4.dp)
    ) {
        val width = maxWidth / options.size
        val left by
            animateDpAsState(
                width * selected,
                spring(dampingRatio = .85f, stiffness = 460f),
                label = "selection",
            )
        Box(
            Modifier.offset(x = left)
                .width(width)
                .height(44.dp)
                .background(colors.surfaceContainerLowest, CircleShape)
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier.weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = index == selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { change(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (index == selected) colors.primary else colors.onSurfaceVariant,
                        style = fonts.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ControllerDialog(initial: Int, model: IrisViewModel, close: () -> Unit) {
    var port by remember { mutableStateOf(initial.toString()) }
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        properties = privateDialog,
        title = { Text("本机控制接口") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("仅连接 127.0.0.1。指定端口和密钥后将使用该接口。选择自动发现会清除手动密钥。", style = fonts.bodyMedium)
                OutlinedTextField(
                    port,
                    { port = it },
                    label = { Text("外部端口") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    key,
                    { key = it },
                    label = { Text("密钥，留空表示无密钥") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                TextButton({
                    model.controller(null, "")
                    close()
                }) {
                    Text("自动发现")
                }
            }
        },
        dismissButton = { TextButton(close) { Text("取消") } },
        confirmButton = {
            Button(
                {
                    model.controller(port.toInt(), key)
                    close()
                },
                enabled = (port.toIntOrNull() ?: 0) in 1..65535,
            ) {
                Text("保存")
            }
        },
    )
}
