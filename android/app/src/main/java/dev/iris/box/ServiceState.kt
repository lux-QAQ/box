package dev.iris.box

/** A controller can be locked or unreachable while the verified process is healthy. */
internal enum class ServiceAction(val title: String, val icon: Int) {
    Add("添加订阅", R.drawable.iris_layers),
    Start("启动代理", R.drawable.iris_power_settings_new),
    Stop("停止代理", R.drawable.iris_power_settings_new),
    Access("填写密钥", R.drawable.iris_dns),
    Speed("测试延迟", R.drawable.iris_speed),
    Inspect("服务详情", R.drawable.iris_tune),
    Connect("检查连接", R.drawable.iris_settings_ethernet),
    Wait("请稍候", R.drawable.iris_refresh),
}

internal data class ServiceState(val title: String, val action: ServiceAction)

internal val IrisState.service: ServiceState
    get() =
        when {
            busy -> ServiceState("处理中", ServiceAction.Wait)
            loading -> ServiceState("检测中", ServiceAction.Wait)
            pid && online -> ServiceState("已连接", ServiceAction.Stop)
            pid -> ServiceState("待确认", ServiceAction.Inspect)
            authRequired -> ServiceState(if (managedModule) "运行中" else "待授权", ServiceAction.Access)
            online && group != null -> ServiceState("已连接", ServiceAction.Speed)
            online -> ServiceState("已连接", ServiceAction.Inspect)
            module.running -> ServiceState("运行中", ServiceAction.Inspect)
            external -> ServiceState("未连接", ServiceAction.Connect)
            current != null -> ServiceState("已就绪", ServiceAction.Start)
            else -> ServiceState("未连接", ServiceAction.Add)
        }

internal val IrisState.controllerHint: String
    get() =
        when {
            authRequired -> "需要密钥 · 127.0.0.1:$port"
            online -> "已连接 · 127.0.0.1:$port"
            managedModule && module.core != "mihomo" -> "未使用 Mihomo 控制接口"
            external || pid -> "未响应 · 127.0.0.1:$port"
            else -> "模块 9090  ·  内置 19090"
        }
