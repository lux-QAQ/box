package dev.iris.box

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
import androidx.compose.ui.graphics.drawscope.Stroke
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
            Panel {
                val node = s.group?.selected.orEmpty()
                val hasNodes = s.group != null
                OptionRow(
                    if (hasNodes) R.drawable.iris_public else R.drawable.iris_layers,
                    if (hasNodes) node.ifBlank { "选择节点" } else "添加订阅",
                    if (hasNodes) "${s.current?.name ?: "本机接口"}  ·  ${s.group?.nodes?.size} 个节点"
                    else "通过链接或 YAML 文件导入",
                    { navigate(if (hasNodes) Page.Nodes else Page.Feeds) },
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
    val status =
        when {
            s.busy -> "处理中"
            s.online -> "已连接"
            s.pid -> "待确认"
            else -> "未连接"
        }
    val action =
        when {
            s.external -> "管理本机接口"
            s.pid -> "轻触可停止代理"
            s.current == null -> "从添加订阅开始"
            else -> "轻触电源开始连接"
        }
    val mint = Color(0xffB2F5D8)
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xff102E2C),
                        if (s.online) Color(0xff006854) else Color(0xff155149),
                    )
                )
            )
    ) {
        Contours(Modifier.matchParentSize())
        Column(Modifier.padding(24.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(8.dp)
                        .background(if (s.online) mint else Color(0xffFFD599), CircleShape)
                )
                Text(
                    "Mihomo   ·   ${s.modeLabel}",
                    style = fonts.labelLarge,
                    color = Color(0xffE0F5EB),
                )
                if (s.activeFast && !s.external)
                    Text(
                        "R2",
                        Modifier.background(Color.White.copy(alpha = .12f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = fonts.labelSmall,
                        color = mint,
                    )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        status,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(action, style = fonts.bodyMedium, color = Color(0xffCCDED9))
                }
                Box(
                    Modifier.size(104.dp)
                        .border(1.dp, mint.copy(.24f), CircleShape)
                        .padding(8.dp)
                        .background(mint.copy(.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    FilledIconButton(
                        onClick = power,
                        enabled = !s.busy && !s.loading,
                        modifier = Modifier.size(72.dp),
                        colors =
                            IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (s.online) Color.White else mint,
                                contentColor = Color(0xff0C463B),
                                disabledContainerColor = mint.copy(.7f),
                            ),
                    ) {
                        if (s.busy)
                            CircularProgressIndicator(
                                Modifier.size(28.dp),
                                color = Color(0xff0C463B),
                            )
                        else
                            Glyph(
                                if (s.external) R.drawable.iris_settings
                                else R.drawable.iris_power_settings_new,
                                action,
                                size = 36.dp,
                            )
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

// Cache the decorative paths until the size changes. No frame callbacks while idle.
@Composable
private fun Contours(modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val lines =
                (0..19).map { i ->
                    val p = i / 19f
                    Path().apply {
                        moveTo(-8f, h * (.84f + .22f * p))
                        cubicTo(
                            w * .22f,
                            h * (.75f + .33f * p),
                            w * .42f,
                            h * (1.19f - .14f * p),
                            w * .64f,
                            h * (.92f - .08f * p),
                        )
                        cubicTo(
                            w * .84f,
                            h * (.68f + .13f * p),
                            w * .95f,
                            h * (.83f + .29f * p),
                            w * 1.12f,
                            h * (.3f + .7f * p),
                        )
                    }
                }
            onDrawBehind {
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0x263AE1AD), Color.Transparent),
                        center = Offset(.91f * w, .25f * h),
                        radius = w * .54f,
                    ),
                    radius = w * .55f,
                    center = Offset(.91f * w, .25f * h),
                )
                lines.forEachIndexed { i, path ->
                    drawPath(
                        path,
                        Color(0xff8FEAC6).copy(alpha = .32f - .012f * i),
                        style = Stroke(.75.dp.toPx()),
                    )
                }
            }
        }
    )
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
    val blue = if (colors.background.luminance() > .5f) Color(0xff436CB8) else Color(0xffA2BEFF)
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
