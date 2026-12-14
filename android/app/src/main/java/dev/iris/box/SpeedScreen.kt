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
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun SpeedScreen(s: IrisState, model: IrisViewModel, home: () -> Unit) {
    val probe by model.probe.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current
    var clear by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = pagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            SummaryCard("空载延迟", probe.median + " ms", "Cloudflare", R.drawable.iris_public) {
                Stat(R.drawable.iris_speed, "抖动  ${probe.jitter} ms")
                Stat(R.drawable.iris_dns, probe.location.ifBlank { "—" })
            }
        }
        item {
            MainAction(
                when {
                    probe.running -> "停止测试  ·  ${probe.samples.size}/20"
                    !s.online -> "前往概览"
                    probe.samples.isEmpty() -> "开始测试"
                    else -> "重新测试"
                },
                R.drawable.iris_speed,
            ) {
                when {
                    probe.running -> model.cancelProbe()
                    !s.online -> home()
                    else -> model.startProbe()
                }
            }
        }
        if (probe.running || probe.samples.isNotEmpty())
            item {
                Panel {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Chart(
                            listOf(probe.samples.map { it.toLong() }),
                            listOf(colors.primary),
                            20,
                            "正在预热连接",
                        )
                        if (probe.running)
                            LinearProgressIndicator(
                                progress = { probe.samples.size / 20f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                    }
                }
            }
        item {
            Panel {
                OptionRow(
                    R.drawable.iris_speed,
                    "下载与上传测速",
                    "机场实测 · 浏览器",
                    {
                        runCatching { links.openUri("https://jichangshice.com.cn/speedtest/") }
                            .onFailure { model.notifyUser("未找到浏览器") }
                    },
                ) {
                    Glyph(R.drawable.iris_launch, tint = colors.primary, size = 20.dp)
                }
            }
        }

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
