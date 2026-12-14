package dev.iris.box

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun HomeScreen(
    s: IrisState,
    traffic: StateFlow<Traffic>,
    navigate: (Page) -> Unit,
    power: () -> Unit,
) {
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ConnectionPanel(s, power) }
        item {
            val node = s.group?.selected
            val hasNodes = s.group != null
            val setup = s.external || s.pid
            Panel {
                OptionRow(
                    if (hasNodes) R.drawable.iris_public else R.drawable.iris_layers,
                    node?.ifBlank { "选择节点" } ?: if (setup) "检查控制接口" else "添加订阅",
                    when {
                        hasNodes ->
                            (if (s.external) s.group?.name else s.current?.name).orEmpty() +
                                "  ·  ${s.group?.nodes?.size} 个节点"
                        setup -> if (s.authRequired) "需要输入控制密钥" else "127.0.0.1:${s.port}"
                        else -> "通过链接或 YAML 文件导入"
                    },
                    {
                        navigate(
                            if (hasNodes) Page.Nodes else if (setup) Page.Settings else Page.Feeds
                        )
                    },
                )
                HorizontalDivider(
                    Modifier.padding(start = 68.dp, end = 18.dp),
                    color = colors.surfaceContainerHigh,
                )
                OptionRow(
                    R.drawable.iris_settings_ethernet,
                    if (s.external) s.owner else "Box 模块",
                    when {
                        s.managedModule -> "${s.module.core}   ·   PID ${s.module.pid}"
                        s.external -> "127.0.0.1:${s.port}   ·   外部管理"
                        s.module.running -> "另一个内核正在运行"
                        s.module.installed -> "未运行   ·   查看模块配置"
                        s.integrate -> if (s.module.failed) "请检查 Root 授权" else "未检测到模块"
                        else -> "自动发现 · 配置模块联动"
                    },
                    { navigate(Page.Settings) },
                )
            }
        }
        item { TrafficPanel(traffic, s.online) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Shortcut(Modifier.weight(1f), R.drawable.iris_speed, "延迟测试") {
                    navigate(Page.Speed)
                }
                Shortcut(Modifier.weight(1f), R.drawable.iris_tune, "转发设置") {
                    navigate(Page.Settings)
                }
            }
        }
        if (s.pid && !s.online) item { Hint("未连接到本机控制接口。若服务已退出，请点电源清理规则后再连接。") }
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: Int, label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick,
        modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(20.dp),
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.surfaceContainerLowest,
                contentColor = colors.onSurface,
            ),
        contentPadding = PaddingValues(10.dp),
    ) {
        Glyph(icon, tint = colors.primary, size = 21.dp)
        Spacer(Modifier.width(9.dp))
        Text(label, style = fonts.titleSmall)
    }
}

@Composable
private fun ConnectionPanel(s: IrisState, power: () -> Unit) {
    val primary = colors.primary
    val ink = colors.onPrimaryContainer
    val active by animateFloatAsState(if (s.running) 1f else 0f, tween(460), label = "online")
    val action =
        when {
            s.loading -> "正在同步服务状态"
            s.authRequired -> "点按配置控制密钥"
            s.managedModule && !s.online -> "进程正常 · 接口离线"
            s.external -> "由外部服务管理"
            s.pid -> if (s.online) "点按电源停止服务" else "控制接口未响应"
            s.current == null -> "添加订阅开始使用"
            else -> "点按电源启动代理"
        }
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(36.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.primaryContainer,
                        lerp(
                            colors.surfaceContainerLow,
                            colors.tertiaryContainer,
                            .55f + active * .45f,
                        ),
                    )
                )
            )
    ) {
        RouteArt(Modifier.matchParentSize(), active)
        Column(
            Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    Modifier.size(9.dp)
                        .background(
                            if (s.running) colors.tertiary else primary.copy(.55f),
                            CircleShape,
                        )
                )
                Text("${s.owner}   ·   ${s.modeLabel}", color = ink, style = fonts.labelLarge)
                if (s.activeFast && !s.external)
                    Text(
                        "R2",
                        Modifier.background(colors.surface.copy(.72f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        color = primary,
                        style = fonts.labelMedium,
                    )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimatedContent(s.status, label = "status") { status ->
                        Text(
                            status,
                            fontSize = 35.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                        )
                    }
                    Text(action, style = fonts.bodyMedium, color = ink)
                }
                Box(
                    Modifier.size(92.dp).background(colors.surface.copy(.60f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    FilledIconButton(power, Modifier.size(72.dp), enabled = !s.busy && !s.loading) {
                        if (s.busy || s.loading)
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        else
                            Crossfade(s.external, label = "control") { external ->
                                Glyph(
                                    if (external) R.drawable.iris_tune
                                    else R.drawable.iris_power_settings_new,
                                    action,
                                    size = 34.dp,
                                )
                            }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RouteArt(modifier: Modifier, active: Float) {
    val main = colors.primary
    val accent = colors.tertiary
    val dot = colors.surface
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun pt(x: Float, y: Float) = Offset(x * w, y * h)
        fun route(tint: Color, path: List<Offset>) {
            drawPoints(
                path,
                PointMode.Polygon,
                tint.copy(.20f + .18f * active),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            path.drop(1).dropLast(1).forEachIndexed { i, p ->
                val r = if (i % 3 == 0) 4.dp.toPx() else 2.6.dp.toPx()
                drawCircle(tint.copy(.42f + .2f * active), r + 1.5.dp.toPx(), p)
                drawCircle(dot, r, p)
            }
        }
        route(
            main,
            listOf(
                pt(.43f, -.1f),
                pt(.53f, .1f),
                pt(.66f, .1f),
                pt(.715f, .21f),
                pt(.715f, .46f),
                pt(.82f, .67f),
                pt(.96f, .67f),
                pt(1.1f, .94f),
            ),
        )
        route(
            accent,
            listOf(
                pt(.51f, 1.1f),
                pt(.61f, .9f),
                pt(.61f, .68f),
                pt(.78f, .34f),
                pt(.88f, .34f),
                pt(1.1f, -.1f),
            ),
        )
        route(accent, listOf(pt(.85f, -.1f), pt(.85f, .1f), pt(.95f, .30f), pt(1.1f, .30f)))
        route(main, listOf(pt(.7f, 1.1f), pt(.77f, .96f), pt(.88f, .96f), pt(1.1f, .52f)))
    }
}

private fun rate(value: Long?): String =
    when {
        value == null -> "—"
        value < 1024 -> "$value B/s"
        value < 1048576 -> "%.1f KB/s".format(Locale.US, value / 1024f)
        else -> "%.1f MB/s".format(Locale.US, value / 1048576f)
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
            Chart(listOf(down, up), listOf(colors.primary, blue), 30, "连接后显示流量趋势")
        }
    }
}

@Composable
internal fun Metric(modifier: Modifier, title: String, value: String, icon: Int, tint: Color) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Glyph(icon, tint = tint, size = 18.dp)
            Text(title, style = fonts.bodySmall, color = colors.onSurfaceVariant)
        }
        Text(
            value,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
