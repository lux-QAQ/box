package dev.iris.box

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

class IrisActivity : ComponentActivity() {
    private val model by viewModels<IrisViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val dark =
                when (state.theme) {
                    1 -> false
                    2 -> true
                    else -> isSystemInDarkTheme()
                }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(style, style)
            }
            IrisTheme(dark, state.dynamic, state.palette) { IrisApp(state, model, dark) }
        }
    }
}

internal enum class Page(val title: String, val icon: Int) {
    Home("概览", R.drawable.iris_home),
    Nodes("节点", R.drawable.iris_hub),
    Feeds("订阅", R.drawable.iris_layers),
    Speed("测速", R.drawable.iris_speed),
    Settings("设置", R.drawable.iris_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IrisApp(
    state: IrisState,
    model: IrisViewModel,
    dark: Boolean,
    traffic: StateFlow<Traffic> = model.traffic,
) {
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Page.Home) }
    var command by remember { mutableStateOf("") }
    var showService by remember { mutableStateOf(false) }
    var showController by remember { mutableStateOf(false) }
    var moduleFound by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestPage = rememberUpdatedState(page)
    LaunchedEffect(model) { model.messages.collect { snack.showSnackbar(it) } }
    LaunchedEffect(model) { model.foundModule.collect { moduleFound = true } }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.refresh()
            try {
                while (true) {
                    delay(8000)
                    model.recheck(latestPage.value == Page.Home)
                }
            } finally {
                model.cancelProbe()
                model.cancelDelays()
            }
        }
    }
    LaunchedEffect(lifecycle, page, state.online, state.pid, state.external, state.port) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (page == Page.Home && state.online) {
                while (true) {
                    model.monitor()
                    delay(3000)
                    model.refresh()
                }
            }
        }
    }
    fun navigate(target: Page) {
        if (page == Page.Speed && target != page) model.cancelProbe()
        if (page == Page.Nodes && target != page) model.cancelDelays()
        page = target
    }
    BackHandler(page != Page.Home) { navigate(Page.Home) }
    val pages = rememberSaveableStateHolder()
    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Text(
                            if (page == Page.Home) "Box Iris" else page.title,
                            color = colors.onPrimaryContainer,
                            fontSize = 25.sp,
                            letterSpacing = (-0.8).sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                actions = {
                    if (page == Page.Home || page == Page.Nodes || page == Page.Settings) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainerLowest,
                            shadowElevation = 1.dp,
                            contentColor = colors.onSurface,
                        ) {
                            Row {
                                if (page == Page.Home)
                                    IconButton(
                                        onClick = { model.theme(if (dark) 1 else 2, state.dynamic) }
                                    ) {
                                        Glyph(
                                            if (dark) R.drawable.iris_light_mode
                                            else R.drawable.iris_dark_mode,
                                            "切换主题",
                                        )
                                    }
                                IconButton(
                                    onClick = model::refresh,
                                    enabled = !state.loading && !state.busy,
                                ) {
                                    Glyph(R.drawable.iris_refresh, "刷新")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = colors.surfaceContainerLowest, tonalElevation = 0.dp) {
                Page.entries.forEach { target ->
                    NavigationBarItem(
                        selected = page == target,
                        onClick = { navigate(target) },
                        icon = {
                            val size by
                                animateDpAsState(
                                    if (page == target) 25.dp else 22.dp,
                                    spring(dampingRatio = .64f),
                                    label = "nav",
                                )
                            Glyph(target.icon, size = size)
                        },
                        label = { Text(target.title, fontSize = 12.sp) },
                        colors =
                            NavigationBarItemDefaults.colors(
                                indicatorColor = colors.primaryContainer,
                                selectedIconColor = colors.onPrimaryContainer,
                                selectedTextColor = colors.primary,
                            ),
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                AnimatedContent(
                    page,
                    transitionSpec = {
                        val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(tween(210, 55)) +
                                slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) {
                                    direction * it / 10
                                })
                            .togetherWith(
                                fadeOut(tween(105)) +
                                    slideOutHorizontally(tween(170)) { -direction * it / 15 }
                            )
                    },
                    label = "page",
                ) { screen ->
                    pages.SaveableStateProvider(screen.name) {
                        when (screen) {
                            Page.Home ->
                                HomeScreen(
                                    state,
                                    traffic,
                                    ::navigate,
                                    { showService = true },
                                    model::mode,
                                ) {
                                    when (state.service.action) {
                                        ServiceAction.Add -> navigate(Page.Feeds)
                                        ServiceAction.Speed -> navigate(Page.Speed)
                                        ServiceAction.Start -> command = "start"
                                        ServiceAction.Stop -> command = "stop"
                                        ServiceAction.Access,
                                        ServiceAction.Connect -> showController = true
                                        ServiceAction.Inspect -> showService = true
                                        ServiceAction.Wait -> Unit
                                    }
                                }
                            Page.Nodes ->
                                NodesScreen(state, model) {
                                    when {
                                        state.authRequired && !state.pid -> showController = true
                                        state.external || state.pid -> showService = true
                                        state.current == null -> navigate(Page.Feeds)
                                        else -> navigate(Page.Home)
                                    }
                                }
                            Page.Feeds -> SubscriptionsScreen(state, model) { navigate(Page.Nodes) }
                            Page.Speed -> SpeedScreen(state, model) { navigate(Page.Home) }
                            Page.Settings -> SettingsScreen(state, model) { command = it }
                        }
                    }
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    if (moduleFound)
        Confirm(
            "Box 模块已在运行",
            "已取消启动内置服务。开启模块联动后，应用会通过 Root 读取模块进程、端口和设置，并在前台核对状态。不会自动修改配置。",
            "开启联动",
            { moduleFound = false },
        ) {
            model.integrate(true)
        }
    if (showService)
        ServiceSheet(
            state,
            model,
            { showService = false },
            {
                showService = false
                showController = true
            },
        ) {
            showService = false
            command = it
        }
    if (showController)
        ControllerDialog(if (state.external) state.port else 9090, model) { showController = false }
    if (command.isNotEmpty()) {
        val label =
            when (command) {
                "stop" -> "停止"
                "restart" -> "重启"
                else -> "启动"
            }
        val action = command
        Confirm(
            "${label}代理",
            if (action == "stop") "停止本应用的内核并移除转发规则。"
            else "需要 Root 授权，启动前会检查 Box 模块是否已运行。除局域网外的流量将经所选节点转发。升级或卸载前请先停止服务。",
            label,
            { command = "" },
        ) {
            model.command(action)
        }
    }
}
