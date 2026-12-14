package dev.iris.box

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServiceSheet(
    s: IrisState,
    model: IrisViewModel,
    close: () -> Unit,
    configure: () -> Unit,
    command: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "服务详情",
                    style = fonts.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(model::refresh, enabled = !s.busy && !s.loading) {
                    Glyph(R.drawable.iris_refresh, "重新检测")
                }
            }
            Panel {
                OptionRow(
                    R.drawable.iris_hub,
                    s.owner,
                    when {
                        s.managedModule -> "${s.module.core} · PID ${s.module.pid} · ${s.modeLabel}"
                        s.pid -> "内置 Mihomo · ${s.modeLabel}"
                        s.external -> if (s.explicit) "手动指定控制接口" else "通过本机端口发现"
                        else -> "内置服务未启动"
                    },
                ) {
                    Text(s.status, color = colors.primary, style = fonts.labelLarge)
                }
                HorizontalDivider(Modifier.padding(start = 70.dp), color = colors.surfaceContainer)
                OptionRow(
                    R.drawable.iris_dns,
                    "控制接口",
                    s.controllerHint,
                    if (s.locked) null else configure,
                )
            }
            if (s.pid) {
                if (!s.online) Hint("检测到内置运行记录。可先重新检测，如果服务已退出，请停止并清理内置规则。")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton({ command("stop") }, Modifier.weight(1f), enabled = !s.busy) {
                        Text("停止服务")
                    }
                    Button({ command("restart") }, Modifier.weight(1f), enabled = !s.busy) {
                        Text("重启服务")
                    }
                }
            }
            ModuleSettings(s, model)
            if (s.external) Hint("节点和流量由本机控制接口提供。外部服务的启动、停止和重启请在原模块中操作。")
            if (s.module.running && s.explicit && !s.managedModule)
                Hint("模块在端口 ${s.module.port} 运行。点控制接口并选择自动发现，可切回模块。")
            if (s.module.failed) Hint("未能确认模块状态。请检查 Root 授权，然后点右上角重新检测。")
        }
    }
}
