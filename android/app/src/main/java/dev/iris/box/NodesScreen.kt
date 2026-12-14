package dev.iris.box

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
internal fun NodesScreen(s: IrisState, model: IrisViewModel, go: () -> Unit) {
    val group = s.group
    var expanded by remember { mutableStateOf(false) }
    var query by rememberSaveable(s.selectedId, group?.name) { mutableStateOf("") }
    val nodes =
        remember(group, query) {
            group?.nodes.orEmpty().filter { it.name.contains(query.trim(), true) }
        }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (group == null) {
            item {
                Panel {
                    Column(
                        Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        FeatureMark(R.drawable.iris_hub)
                        Text(
                            if (s.external || s.pid) "控制接口未连接" else "选择出站节点",
                            style = fonts.headlineSmall,
                        )
                        Text(
                            if (s.external || s.pid) "请检查本机控制端口、密钥和服务状态。"
                            else "添加订阅后就能在这里搜索和切换节点。连接后可以单独测试节点延迟。",
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = if (s.external || s.pid) model::refresh else go,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        ) {
                            Text(if (s.external || s.pid) "刷新状态" else "添加订阅")
                        }
                    }
                }
            }
            return@LazyColumn
        }
        if (s.groups.size > 1)
            item {
                Box {
                    FilledTonalButton(onClick = { expanded = true }) {
                        Text(group.name, maxLines = 1)
                        Glyph(R.drawable.iris_expand_more)
                    }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        s.groups.forEach { group ->
                            DropdownMenuItem(
                                text = { Text(group.name) },
                                onClick = {
                                    model.group(group.name)
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }
        item {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("搜索节点") },
                shape = CircleShape,
                leadingIcon = { Glyph(R.drawable.iris_search) },
                trailingIcon = {
                    if (query.isNotEmpty())
                        IconButton({ query = "" }) { Glyph(R.drawable.iris_close, "清空搜索") }
                },
            )
        }
        item { Section("${if(group.selectable) "手动选择" else "自动策略"}   ·   ${nodes.size} 个节点") }
        if (nodes.isEmpty()) item { Hint("没有找到匹配的节点") }
        items(nodes, key = { it.name }) { node ->
            val selected = node.name == group.selected
            val delay = s.delays[node.name]
            Surface(
                onClick = { model.select(node) },
                enabled = group.selectable && !s.busy,
                color =
                    animateColorAsState(
                            if (selected) colors.primaryContainer
                            else colors.surfaceContainerLowest,
                            label = "choice",
                        )
                        .value,
                contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(
                        if (selected) R.drawable.iris_check_circle else R.drawable.iris_public,
                        if (selected) "已选中" else null,
                        tint = if (selected) colors.primary else colors.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            node.name,
                            style = fonts.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            node.protocol,
                            style = fonts.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (s.online)
                        TextButton(onClick = { model.delayFor(node.name) }, enabled = delay != -1) {
                            Text(
                                when (delay) {
                                    null -> "测速"
                                    -1 -> "测试中"
                                    0 -> "超时"
                                    else -> "$delay ms"
                                }
                            )
                        }
                }
            }
        }
    }
}
