package inc.`fun`.joyride.art

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A quiet solid pane on Joyride's black setup surface. No backdrop capture,
 * telemetry, selectable credentials or automatic clipboard writes. */
internal object SessionDetails {
    private fun Context.rim(fill: Int, radius: Int): LayerDrawable {
        fun round() = dp(radius).toFloat()
        val edge = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xff434347.toInt(), 0xff1c1c1f.toInt())).apply { cornerRadius = round() }
        val inside = GradientDrawable().apply { setColor(fill); cornerRadius = round() - dp(1) }
        val hairline = dp(1).coerceAtLeast(1)
        return LayerDrawable(arrayOf(edge, inside)).apply {
            setLayerInset(1, hairline, hairline, hairline, hairline)
        }
    }

    fun action(context: Context, title: String, primary: Boolean, click: () -> Unit) = TextView(context).apply {
        text = title
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        gravity = Gravity.CENTER
        isFocusable = true
        filterTouchesWhenObscured = true
        minimumHeight = context.dp(50)
        setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        setTextColor(if (primary) Color.BLACK else Color.WHITE)
        background = RippleDrawable(ColorStateList.valueOf(0x55888888),
            context.rim(if (primary) Color.WHITE else 0xff161616.toInt(), 25), null)
        setOnClickListener { click() }
    }

    fun sheet(context: Context, message: String, preview: String,
        copy: () -> Unit, local: () -> Unit, close: () -> Unit): ScrollView {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(20), context.dp(20), context.dp(16))
            background = context.rim(0xff0a0a0a.toInt(), 26)
        }
        fun line(text: String, size: Float, strong: Boolean) = TextView(context).apply {
            this.text = text
            textSize = size
            setTextColor(if (strong) Color.WHITE else 0xffbcbcc4.toInt())
            typeface = Typeface.create(Typeface.DEFAULT, if (strong) 600 else 500, false)
        }
        fun add(item: android.view.View, gap: Int = 10) {
            column.addView(item, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = context.dp(gap)
            })
        }
        add(line("Session details", 21f, true).apply { isAccessibilityHeading = true }, 0)
        add(line(message, 15f, false))
        add(line("Only the following device and connection details will be copied.", 14f, false), 18)
        add(line(preview, 13f, false).apply {
            typeface = Typeface.MONOSPACE
            textDirection = android.view.View.TEXT_DIRECTION_LTR
            setTextColor(0xffe4e4e8.toInt())
            setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
            background = context.rim(0xff141416.toInt(), 16)
        })
        add(action(context, "Copy diagnostics", true, copy), 18)
        add(action(context, "Return to local Habble", false, local))
        add(action(context, "Close", false, close))
        return ScrollView(context).apply {
            addView(column, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    fun show(host: Activity, reason: String, report: String,
        copy: () -> Unit, local: () -> Unit, dismissed: () -> Unit): AlertDialog {
        val dialog = AlertDialog.Builder(host).create()
        dialog.setView(sheet(host, reason, report, { copy(); dialog.dismiss() },
            { dialog.dismiss(); local() }, dialog::dismiss), 0, 0, 0, 0)
        dialog.setOnDismissListener { dismissed() }
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }
}
