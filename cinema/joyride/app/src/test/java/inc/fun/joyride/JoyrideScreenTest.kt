package inc.`fun`.joyride

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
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

    @Test fun privateLandingShowsConsentAndBrowserButtonWithoutInlineCredentials() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("joyride_setup", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
        Robolectric.buildActivity(MainActivity::class.java).setup().use { host ->
            val screen = host.get()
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
}
