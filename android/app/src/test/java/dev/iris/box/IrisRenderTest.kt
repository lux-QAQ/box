package dev.iris.box

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.io.File
import java.util.concurrent.TimeUnit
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

    private fun draw(view: View, name: String): Bitmap {
        settle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(824, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1780, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 824, 1780)
        val bitmap = Bitmap.createBitmap(824, 1780, Bitmap.Config.ARGB_8888)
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
        } finally {
            controller.pause().stop().destroy()
        }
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
