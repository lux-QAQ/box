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
    var byDelay by rememberSaveable { mutableStateOf(false) }
    val checking = CHECKING in s.delays.values
    val sort = byDelay && !checking
    val nodes =
        remember(group, query, sort, if (sort) s.delays else null) {
            visibleNodes(group, query, sort, s.delays)
        }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (group == null) {
            item {
                SummaryCard(
                    "当前策略",
                    when {
                        s.authRequired -> "待授权"
                        s.online -> "无策略组"
                        s.external || s.pid -> "未连接"
                        s.current != null -> "待启动"
                        else -> "暂无节点"
                    },
                    "0 个节点",
                    R.drawable.iris_hub,
                ) {
                    Stat(R.drawable.iris_settings_ethernet, s.owner)
                }
            }
            item {
                MainAction(
                    when {
                        s.authRequired && !s.pid -> "填写密钥"
                        s.external || s.pid -> "服务详情"
                        s.current != null -> "返回概览"
                        else -> "添加订阅"
                    },
                    if (s.external || s.pid) R.drawable.iris_tune else R.drawable.iris_layers,
                ) {
                    go()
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
            TextField(
                query,
                { query = it },
                Modifier.fillMaxWidth(),
                singleLine = true,
                colors =
                    TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = colors.surfaceContainerHigh,
                        unfocusedContainerColor = colors.surfaceContainerHigh,
                    ),
                placeholder = { Text("搜索节点") },
                shape = CircleShape,
                leadingIcon = { Glyph(R.drawable.iris_search) },
                trailingIcon = {
                    if (query.isNotEmpty())
                        IconButton({ query = "" }) { Glyph(R.drawable.iris_close, "清空搜索") }
                },
            )
        }
        if (s.online)
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        ChoiceRow(listOf("默认", "延迟优先"), if (byDelay) 1 else 0, !checking) {
                            byDelay = it == 1
                        }
                    }
                    Button(
                        modifier = Modifier.heightIn(min = 52.dp),
                        onClick = {
                            if (checking) model.cancelDelays() else model.checkNodes(nodes)
                        },
                        enabled = checking || (nodes.isNotEmpty() && !s.busy && !s.loading),
                    ) {
                        Text(
                            when {
                                checking -> "取消 · 剩余 " + s.delays.values.count { it == CHECKING }
                                nodes.size > MAX_NODE_TESTS -> "测前 $MAX_NODE_TESTS 个"
                                else -> "测速 · " + nodes.size
                            }
                        )
                    }
                }
            }
        item { Section("${if(group.selectable) "手动选择" else "自动策略"}   ·   ${nodes.size} 个节点") }
        if (nodes.isEmpty()) item { Hint("没有找到匹配的节点") }
        items(nodes, key = { it.name }) { node ->
            val selected = node.name == group.selected
            val delay = s.delays[node.name]
            Surface(
                modifier = Modifier.animateItem(),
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
                        TextButton(
                            onClick = { model.checkNodes(listOf(node)) },
                            enabled = !checking && !s.busy,
                        ) {
                            Text(
                                when (delay) {
                                    null -> "测速"
                                    CHECKING -> "检测中"
                                    FAILED -> "失败"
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
