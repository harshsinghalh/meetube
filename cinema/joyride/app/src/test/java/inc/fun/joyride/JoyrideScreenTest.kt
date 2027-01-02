package inc.`fun`.joyride

import android.app.Application
import android.content.Context
import android.os.Looper
import com.newtube.mobile.ui.hable.JoyrideProfileGate
import org.robolectric.Shadows.shadowOf
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import inc.`fun`.joyride.art.SessionDetails
import inc.`fun`.joyride.art.HomeView
import inc.`fun`.joyride.skydive.Failure
import inc.`fun`.joyride.skydive.SessionAttempts
import inc.`fun`.joyride.skydive.Stage
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

/** Only advance past the unwrapping animation. Login and permissions stay off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h780dp-port-mdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JoyrideScreenTest {
    private fun collect(view: View, list: MutableList<View>) {
        if (view.visibility != View.VISIBLE) return
        list += view
        if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i), list)
    }

    @Test fun localAndTextActionsAreIndependentAndNeverStartVoice() {
        val app = RuntimeEnvironment.getApplication()
        var voice = 0
        var text = 0
        var local = 0
        val home = HomeView(app, { voice++ }, {}, {})
        home.alternatives({ text++ }, { local++ })
        home.show(false, false, "")
        for ((width, height) in listOf(320 to 600, 720 to 360)) {
            home.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            home.layout(0, 0, width, home.measuredHeight)
            val labels = mutableListOf<View>().apply { collect(home, this) }.filterIsInstance<TextView>()
            for (title in listOf("Local Habble", "Start with text")) {
                val button = labels.single { it.text == title }
                assertTrue(button.height >= 48)
                assertTrue(button.filterTouchesWhenObscured)
                button.performClick()
            }
        }
        assertEquals(2, local)
        assertEquals(2, text)
        assertEquals(0, voice)
    }

    @Test fun typedTaskDoesNotPersistOrStartWithoutExplicitReview() {
        Robolectric.buildActivity(android.app.Activity::class.java).setup().use { host ->
            val sent = mutableListOf<String>()
            val dialog = SessionDetails.compose(host.get(), { sent.add(it) }, {})
            val views = mutableListOf<View>().apply { collect(dialog.window!!.decorView, this) }
            val input = views.filterIsInstance<EditText>().single()
            val review = views.filterIsInstance<TextView>().single { it.text == "Review screen sharing" }
            assertFalse(input.isSaveEnabled)
            assertFalse(review.isEnabled)
            input.setText("    ")
            assertFalse(review.isEnabled)
            input.setText("  one task  ")
            assertTrue(sent.isEmpty())
            assertTrue(review.isEnabled)
            review.performClick()
            assertEquals(listOf("one task"), sent)
            assertFalse(dialog.isShowing)
        }
    }

    @Test fun blockedHostProfileCannotOpenSetupOrRequestCapture() {
        JoyrideProfileGate.approved = false
        Robolectric.buildActivity(MainActivity::class.java).setup().use { host ->
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(host.get().isFinishing)
            assertFalse(MainActivity.inFront)
            assertNull(shadowOf(host.get()).nextStartedActivityForResult)
        }
    }

    @Test fun privateLandingShowsConsentAndBrowserButtonWithoutInlineCredentials() {
        JoyrideProfileGate.approved = true
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("joyride_setup", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
        Robolectric.buildActivity(MainActivity::class.java).setup().use { host ->
            shadowOf(Looper.getMainLooper()).idle()
            val screen = host.get()
            assertFalse(screen.isFinishing)
            assertTrue(MainActivity.inFront)
            assertFalse(ChatLogin(screen).signedIn)
            val content = screen.findViewById<ViewGroup>(android.R.id.content)
            for ((w,h) in listOf(360 to 780, 320 to 600, 720 to 360)) {
                content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                content.layout(0, 0, w, h)
                val views = mutableListOf<View>()
                collect(content, views)
                assertFalse(views.any { it is EditText })
                val labels = views.filterIsInstance<TextView>()
                val button = labels.single { it.text.toString() == "Sign in with ChatGPT" }
                assertTrue(button.isEnabled && button.isClickable && button.height >= 48)
                val actionBounds = android.graphics.Rect()
                button.getDrawingRect(actionBounds)
                content.offsetDescendantRectToMyCoords(button,actionBounds)
                assertTrue("Sign in clipped at ${w}x$h: $actionBounds",
                    actionBounds.top >= 0 && actionBounds.bottom <= h && actionBounds.left >= 0 && actionBounds.right <= w)
                assertTrue(labels.any { it.text.contains("microphone") && it.text.contains("screen") })
                System.getenv("JOI_CAPTURES")?.let { dir ->
                    val image = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    image.eraseColor(android.graphics.Color.BLACK)
                    content.draw(Canvas(image))
                    File(dir,"joyride-signin-$w.png").outputStream().use {
                        image.compress(Bitmap.CompressFormat.PNG,100,it)
                    }
                    image.recycle()
                }
            }
        }
    }

    @Test fun sessionDetailsRequireExplicitCopyAndRemainReachableInNarrowOrRotatedLayouts() {
        val context = RuntimeEnvironment.getApplication()
        val attempt = SessionAttempts { 101L }.begin(99)!!
        attempt.mark(Stage.SIGNALING)
        attempt.http(400)
        attempt.finish(Failure.TRANSPORT)
        attempt.released()
        val preview = "build=10021 api=34 abi=arm64-v8a\n" + attempt.snapshot()
        for ((w, h) in listOf(280 to 520, 360 to 780, 640 to 300)) {
            var copies = 0
            var exits = 0
            val sheet = SessionDetails.sheet(context, Failure.TRANSPORT.message, preview, { copies++ }, { exits++ }, {})
            sheet.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST))
            sheet.layout(0, 0, w, sheet.measuredHeight)
            val nodes = mutableListOf<View>()
            collect(sheet, nodes)
            val labels = nodes.filterIsInstance<TextView>()
            assertTrue(labels.any { it.text.toString() == preview })
            val copy = labels.single { it.text.toString() == "Copy diagnostics" }
            val local = labels.single { it.text.toString() == "Return to local Habble" }
            for (view in listOf(copy, local)) {
                assertTrue(view.isClickable && view.height >= 48 && view.width <= w)
                assertTrue(view.bottom <= sheet.getChildAt(0).height)
                assertTrue(view.filterTouchesWhenObscured)
            }
            assertEquals(0, copies)
            local.performClick()
            assertEquals(1, exits)
            assertEquals(0, copies)
            copy.performClick()
            assertEquals(1, copies)
            System.getenv("JOI_CAPTURES")?.let { dir ->
                val image = Bitmap.createBitmap(w, sheet.height, Bitmap.Config.ARGB_8888)
                image.eraseColor(android.graphics.Color.BLACK)
                sheet.draw(Canvas(image))
                File(dir,"joyride-details-$w.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG,100,it)
                }
                image.recycle()
            }
        }
    }

    @Test fun dismissingTheReminderNeverStartsOrRemembersScreenCapture() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("joyride_setup", Context.MODE_PRIVATE)
        prefs.edit().remove(HomeView.HIDE_SHARE_TIP).commit()
        var starts = 0
        fun home() = HomeView(app, { starts++ }, {}, {}).apply {
            alternatives({}, {})
            show(false,false,"")
        }
        fun labels(view: View) = mutableListOf<View>().apply { collect(view,this) }.filterIsInstance<TextView>()
        for (w in listOf(280, 360, 411)) {
            val root = home()
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(760, View.MeasureSpec.EXACTLY))
            root.layout(0,0,w,root.measuredHeight)
            val btn = labels(root).single { it.text.contains("Don’t show this tip") }
            assertTrue(btn.filterTouchesWhenObscured && btn.height>=48 && btn.width<=w)
            System.getenv("JOI_CAPTURES")?.let { dir ->
                val image=Bitmap.createBitmap(w,root.height,Bitmap.Config.ARGB_8888)
                image.eraseColor(android.graphics.Color.BLACK)
                root.draw(Canvas(image))
                File(dir,"joyride-sharing-$w.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG,100,it)
                }
                image.recycle()
            }
            root.show(false,true,"")
            assertFalse(labels(root).any { it.text.contains("Don’t show this tip") })
        }
        val root=home()
        labels(root).single { it.text.contains("Don’t show this tip") }.performClick()
        assertEquals(0, starts)
        assertTrue(prefs.getBoolean(HomeView.HIDE_SHARE_TIP,false))
        assertFalse(labels(home()).any { it.text.contains("Don’t show this tip") })
        labels(home()).single { it.text=="Start" }.performClick()
        assertEquals(1, starts)
        prefs.edit().remove(HomeView.HIDE_SHARE_TIP).commit()
    }
}
