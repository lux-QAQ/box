package dev.iris.box

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

internal val privateDialog = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)

@Composable
internal fun SubscriptionsScreen(s: IrisState, model: IrisViewModel, nodes: () -> Unit) {
    var add by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf<Subscription?>(null) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(model::importFile)
        }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (s.external) item { Hint("正在管理外部服务。这里的订阅仅供 Box Iris 内置服务使用，不会改写模块的节点。") }
        item {
            Panel {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    FeatureMark(R.drawable.iris_layers)
                    Text("导入订阅", style = fonts.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "支持含 proxies 节点列表的 Clash Meta YAML，最大 8 MB。",
                        style = fonts.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { add = true },
                            Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = !s.locked,
                        ) {
                            Glyph(R.drawable.iris_language, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("添加链接")
                        }
                        FilledTonalButton(
                            onClick = {
                                runCatching { picker.launch(arrayOf("*/*")) }
                                    .onFailure { model.notifyUser("未找到文件选择器") }
                            },
                            Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = !s.locked,
                        ) {
                            Glyph(R.drawable.iris_folder, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("本地文件")
                        }
                    }
                }
            }
        }
        if (s.pid) item { Hint("修改订阅前请先停止代理。") }
        item { Section("我的订阅   ·   ${s.subscriptions.size}") }
        if (s.subscriptions.isEmpty()) item { Hint("导入后即可前往节点页选择出站节点。") }
        items(s.subscriptions, key = { it.id }) { sub ->
            val active = sub.id == s.selectedId
            Panel {
                OptionRow(
                    if (active) R.drawable.iris_check_circle else R.drawable.iris_folder,
                    sub.name,
                    (if (active) "当前   ·   " else "") +
                        "${sub.size} 个节点" +
                        if (sub.aliases > 0) "   ·   ${sub.aliases} 条专用 DNS 别名" else "",
                    { if (s.locked) model.notifyUser("请先停止代理并等待操作完成") else manage = sub },
                ) {
                    Glyph(R.drawable.iris_more_vert, "管理订阅")
                }
            }
        }
        if (s.current != null && !s.external)
            item { OutlinedButton(nodes, Modifier.fillMaxWidth()) { Text("查看节点") } }
        item { Hint("仅保留节点和相关 DNS 别名。局域网直连，其余流量经所选节点转发。原订阅及链接保存在应用私有目录。") }
    }
    if (add) AddDialog(model) { add = false }
    manage?.let { ManageDialog(it, model) { manage = null } }
}

@Composable
private fun AddDialog(model: IrisViewModel, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        properties = privateDialog,
        title = { Text("添加订阅") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("名称（可选）") },
                    singleLine = true,
                )
                OutlinedTextField(
                    url,
                    { url = it },
                    label = { Text("HTTPS 链接") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = { Text("链接保存在本机，用于手动更新") },
                )
            }
        },
        dismissButton = { TextButton(close) { Text("取消") } },
        confirmButton = {
            Button(
                {
                    model.add(url, name)
                    close()
                },
                enabled = url.trim().startsWith("https://"),
            ) {
                Text("导入")
            }
        },
    )
}

@Composable
private fun ManageDialog(sub: Subscription, model: IrisViewModel, close: () -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(sub.name) }
    if (deleting) {
        Confirm("删除订阅", "将删除本地节点、订阅链接和生成的配置文件。", "删除", close) { model.delete(sub) }
        return
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("管理订阅") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("订阅名称") }, singleLine = true)
                if (name.trim() != sub.name)
                    TextButton(
                        {
                            model.rename(sub, name)
                            close()
                        },
                        enabled = name.isNotBlank(),
                    ) {
                        Text("保存名称")
                    }
                if (sub.remote)
                    TextButton({
                        model.update(sub)
                        close()
                    }) {
                        Text("更新并切换")
                    }
                TextButton({ deleting = true }) { Text("删除订阅", color = colors.error) }
            }
        },
        dismissButton = { TextButton(close) { Text("关闭") } },
        confirmButton = {
            Button({
                model.activate(sub)
                close()
            }) {
                Text("使用此订阅")
            }
        },
    )
}
