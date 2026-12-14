package dev.iris.box

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w412dp-h890dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IrisRenderTest {
    private fun settle() =
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)

    private fun tap(view: View, x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time + 30 * action, action, x, y, 0)
            view.dispatchTouchEvent(event)
            event.recycle()
        }
        settle()
    }

    private fun draw(view: View, name: String, width: Int = 824): Bitmap {
        settle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1780, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, 1780)
        val bitmap = Bitmap.createBitmap(width, 1780, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    @Test
    fun navigationAndTheme() {
        val controller = Robolectric.buildActivity(IrisActivity::class.java).setup()
        val root = controller.get().findViewById<View>(android.R.id.content)
        try {
            val model = ViewModelProvider(controller.get())[IrisViewModel::class.java]
            for (i in 1..80) {
                settle()
                if (!model.state.value.loading) break
                Thread.sleep(12)
            }
            assertFalse("initial discovery", model.state.value.loading)
            val home = draw(root, "home0")
            assertTrue(home.getPixel(200, 340) != home.getPixel(200, 10))
            tap(root, 660f, 62f)
            val dark = draw(root, "home1")
            tap(root, 660f, 62f)
            listOf("nodes", "subscriptions", "speed", "settings").forEachIndexed { i, label ->
                val x = (1.5f + i) * 824f / 5
                tap(root, x, 1690f)
                val page = draw(root, label)
                assertNotEquals(
                    "navigation to $label",
                    home.getPixel(x.toInt() - 45, 1672),
                    page.getPixel(x.toInt() - 45, 1672),
                )
            }
            assertNotEquals("theme", home.getPixel(120, 10), dark.getPixel(120, 10))
            connectedModuleAndNodes(controller.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun connectedModuleAndNodes(activity: IrisActivity) {
        val model = ViewModelProvider(activity)[IrisViewModel::class.java]
        val root = activity.findViewById<View>(android.R.id.content)
        val group =
            Group(
                "演示组",
                "台湾 09 · 示例",
                true,
                listOf("台湾 09 · 示例", "台湾 01", "香港 03", "日本 02", "新加坡 01", "美国 01").map {
                    Node(it, "Shadowsocks")
                },
            )
        val module =
            ModuleStatus(
                true,
                8787,
                "mihomo",
                settings =
                    mapOf(
                        ModuleOption.Boot to "true",
                        ModuleOption.Fast to "true",
                        ModuleOption.Dns to "tproxy",
                        ModuleOption.Network to "false",
                    ),
                applied = mapOf(ModuleOption.Mode to "tproxy"),
            )
        val demo =
            IrisState(
                groups = listOf(group),
                external = true,
                integrate = true,
                module = module,
                port = 9090,
                online = true,
                loading = false,
                activeFast = false,
                delays =
                    mapOf(group.selected to 96, "台湾 01" to 130, "香港 03" to FAILED, "日本 02" to 0),
            )
        // Inject a deterministic chart without touching a device, subscription or controller.
        val series =
            listOf(
                3,
                4,
                6,
                4,
                5,
                8,
                9,
                5,
                3,
                4,
                6,
                7,
                4,
                7,
                10,
                11,
                8,
                5,
                6,
                9,
                8,
                6,
                5,
                8,
                7,
                6,
                11,
                12,
                9,
                8,
            )
        val traffic =
            MutableStateFlow(
                Traffic(series.map { it * 1048576L }, series.reversed().map { it * 214016L })
            )
        activity.setContent { IrisTheme(false) { IrisApp(demo, model, false, traffic) } }
        val home = draw(root, "module-demo")
        tap(root, 247f, 1690f)
        val nodes = draw(root, "nodes-demo")
        assertNotEquals(home.getPixel(150, 240), nodes.getPixel(150, 240))
        tap(root, 740f, 1690f)
        draw(root, "settings-demo")
        activity.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.3f)) {
                IrisTheme(false) { IrisApp(demo, model, false, traffic) }
            }
        }
        val narrow = draw(root, "compact-demo", 640)
        assertNotEquals(narrow.getPixel(210, 330), narrow.getPixel(210, 10))
    }

    @Test
    fun privateStorage() {
        val engine = Engine(RuntimeEnvironment.getApplication())
        val fixture = File("../tests/fixture.yaml").readBytes()
        engine.importData("", "测试", "", fixture)
        val p = engine.profile()
        assertEquals(2, p.size)
        assertEquals(1, p.aliases)
        val group = engine.offline(p).get(Profiles.GROUP)
        assertEquals("示例 A", group.getString("now"))
        engine.prefs.edit().putString("${p.id}.node", "示例 B").commit()
        engine.importData(p.id, "更新", "", fixture)
        assertEquals("示例 B", engine.offline(engine.profile()).get(Profiles.GROUP).getString("now"))
        engine.delete(p.id)
        assertTrue(engine.ids().isEmpty())
        assertFalse(engine.subscription(p.id).exists())
    }

    @Test
    fun statistics() {
        val probe = Probe(samples = listOf(99, 121, 114, 102))
        assertEquals("108", probe.median)
        assertEquals("13.7", probe.jitter)
        var rates = Traffic()
        repeat(100) { rates = rates.sample(it.toLong(), 0) }
        assertEquals(30, rates.down.size)
        assertEquals(70L, rates.down.first())
    }
}
