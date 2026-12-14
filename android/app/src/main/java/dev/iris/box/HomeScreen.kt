package dev.iris.box

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun HomeScreen(
    s: IrisState,
    traffic: StateFlow<Traffic>,
    navigate: (Page) -> Unit,
    service: () -> Unit,
    chooseMode: (Boolean) -> Unit,
    primaryAction: () -> Unit,
) {
    val action = s.service.action
    val group = s.group
    val canSetMode = !s.external && !s.pid && !s.module.running
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            SummaryCard(
                "服务状态",
                s.status,
                if (s.external || s.pid) s.owner else if (s.integrate) "Box 模块" else "连接模块",
                R.drawable.iris_settings_ethernet,
                service,
            ) {
                Stat(R.drawable.iris_tune, if (canSetMode) "内置服务" else s.modeLabel)
                when {
                    group != null -> Stat(R.drawable.iris_hub, "${group.nodes.size} 个节点")
                    s.external || s.pid -> Stat(R.drawable.iris_dns, "端口 ${s.port}")
                    else -> Stat(R.drawable.iris_speed, if (s.fast) "R2" else "标准")
                }
            }
        }
        if (group != null)
            item {
                Surface(
                    onClick = { navigate(Page.Nodes) },
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Glyph(R.drawable.iris_public, tint = colors.primary)
                        Column(Modifier.weight(1f)) {
                            Text("当前节点", style = fonts.labelSmall, color = colors.onSurfaceVariant)
                            Text(
                                group.selected.ifBlank { "选择节点" },
                                style = fonts.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Glyph(R.drawable.iris_expand_more)
                    }
                }
            }
        if (canSetMode) item { ModeChoice(s, chooseMode) }
        item { MainAction(action.title, action.icon, action != ServiceAction.Wait, primaryAction) }
        item { TrafficPanel(traffic, s.online) }
    }
}

private fun rate(value: Long?): String =
    when {
        value == null -> "— KB/s"
        value < 1024 -> "$value B/s"
        value < 1048576 -> "%.1f KB/s".format(Locale.US, value / 1024f)
        value < 1073741824 -> "%.1f MB/s".format(Locale.US, value / 1048576f)
        else -> "%.1f GB/s".format(Locale.US, value / 1073741824f)
    }

@Composable
private fun TrafficPanel(flow: StateFlow<Traffic>, online: Boolean) {
    val data by flow.collectAsStateWithLifecycle()
    val down = if (online) data.down else emptyList()
    val up = if (online) data.up else emptyList()
    val blue = colors.tertiary
    Panel {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "实时流量",
                    Modifier.weight(1f),
                    style = fonts.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (online)
                    Text("最近 30 秒", style = fonts.labelMedium, color = colors.onSurfaceVariant)
            }
            Row {
                Metric(
                    Modifier.weight(1f),
                    "下载",
                    rate(down.lastOrNull()),
                    R.drawable.iris_file_download,
                    colors.primary,
                )
                Metric(
                    Modifier.weight(1f),
                    "上传",
                    rate(up.lastOrNull()),
                    R.drawable.iris_file_upload,
                    blue,
                )
            }
            AnimatedVisibility(online) {
                Chart(listOf(down, up), listOf(colors.primary, blue), 30, "等待流量数据")
            }
        }
    }
}

@Composable
private fun Metric(modifier: Modifier, title: String, value: String, icon: Int, tint: Color) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Glyph(icon, tint = tint, size = 18.dp)
            Text(title, style = fonts.bodySmall, color = colors.onSurfaceVariant)
        }
        // Let the unit move to a second line at large font scales instead of truncating it.
        val unit =
            SpanStyle(
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        Text(
            buildAnnotatedString {
                append(value.substringBefore(' '))
                withStyle(unit) { append(" " + value.substringAfter(' ')) }
            },
            style = fonts.titleLarge,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
