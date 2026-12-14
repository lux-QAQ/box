package dev.iris.box

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SpeedScreen(s: IrisState, model: IrisViewModel, home: () -> Unit) {
    val probe by model.probe.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current
    var clear by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Panel {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("空载延迟", Modifier.weight(1f), style = fonts.titleMedium)
                        Text("Cloudflare", color = colors.primary, style = fonts.labelLarge)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnimatedContent(probe.median, label = "median") { value ->
                            Text(
                                value,
                                style = fonts.displayMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                        }
                        Text("  ms", style = fonts.titleMedium, color = colors.onSurfaceVariant)
                    }
                    Text(
                        "抖动  ${probe.jitter} ms     ·     机房  ${probe.location.ifBlank { "—" }}",
                        color = colors.onSurfaceVariant,
                        style = fonts.bodyMedium,
                    )
                    Chart(
                        listOf(probe.samples.map { it.toLong() }),
                        listOf(colors.primary),
                        20,
                        if (probe.running) "正在预热连接" else "等待采样 · 20 次",
                    )
                    if (probe.running)
                        LinearProgressIndicator(
                            progress = { probe.samples.size / 20f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    Button(
                        onClick = {
                            when {
                                probe.running -> model.cancelProbe()
                                !s.online -> home()
                                else -> model.startProbe()
                            }
                        },
                        Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(
                            when {
                                probe.running -> "停止测试  ·  ${probe.samples.size}/20"
                                !s.online -> "前往概览连接代理"
                                probe.samples.isEmpty() -> "开始测试"
                                else -> "重新测试"
                            }
                        )
                    }
                }
            }
        }
        item {
            Panel {
                OptionRow(
                    R.drawable.iris_speed,
                    "下载与上传测速",
                    "在浏览器中打开机场实测",
                    {
                        runCatching { links.openUri("https://jichangshice.com.cn/speedtest/") }
                            .onFailure { model.notifyUser("未找到浏览器") }
                    },
                ) {
                    Glyph(R.drawable.iris_launch, tint = colors.primary, size = 20.dp)
                }
            }
        }
        item { Hint("通过本机 HTTP 或混合端口请求 21 次，排除首次预热后取中位数。浏览器测速使用系统当前的网络路径。") }
        if (s.history.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Section("最近测试")
                    TextButton({ clear = true }) { Text("清空") }
                }
            }
            items(s.history) { text ->
                Panel {
                    Text(
                        text,
                        Modifier.padding(18.dp),
                        style = fonts.bodyMedium,
                        lineHeight = 24.sp,
                    )
                }
            }
        }
    }
    if (clear)
        Confirm("清空记录", "将删除本机保存的测速结果。", "清空", { clear = false }) { model.history(emptyList()) }
}
