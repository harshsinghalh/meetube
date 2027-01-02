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
    fun Context.rim(fill: Int, radius: Int): LayerDrawable {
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

    fun compose(host: Activity, submit: (String) -> Unit, closed: () -> Unit): AlertDialog {
        val dialog = AlertDialog.Builder(host).create()
        val input = android.widget.EditText(host).apply {
            hint = "Describe a task for Skydive"
            setHintTextColor(0xffafafb8.toInt())
            setTextColor(Color.WHITE)
            textSize = 16f
            minLines = 2
            maxLines = 5
            gravity = Gravity.TOP or Gravity.START
            isSaveEnabled = false
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            filters = arrayOf(android.text.InputFilter.LengthFilter(8192))
            background = host.rim(0xff141418.toInt(), 18)
            setPadding(host.dp(14), host.dp(14), host.dp(14), host.dp(14))
        }
        val column = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            background = host.rim(0xff0a0a0d.toInt(), 28)
            setPadding(host.dp(20), host.dp(20), host.dp(20), host.dp(16))
            fun row(view: android.view.View, gap: Int = 12) =
                addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = host.dp(gap) })
            row(TextView(host).apply {
                text = "Start with text"
                textSize = 22f
                setTextColor(Color.WHITE)
                isAccessibilityHeading = true
            }, 0)
            row(TextView(host).apply {
                text = "After you approve sharing, Skydive receives your task and can see and control your screen. Your microphone stays off."
                textSize = 15f
                setTextColor(0xffc4c4ce.toInt())
            })
            row(input)
            val proceed = action(host, "Review screen sharing", true) {
                val task = input.text.toString().trim()
                if (task.isNotEmpty()) {
                    dialog.dismiss()
                    submit(task)
                }
            }
            fun update() {
                proceed.isEnabled = input.text.isNotBlank()
                proceed.alpha = if (proceed.isEnabled) 1f else .46f
            }
            input.addTextChangedListener(object : android.text.TextWatcher {
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = update()
                override fun afterTextChanged(s: android.text.Editable?) {}
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            })
            update()
            row(proceed)
            row(action(host, "Cancel", false) { dialog.dismiss() }, 8)
        }
        dialog.setView(ScrollView(host).apply { addView(column, MATCH_PARENT, WRAP_CONTENT) }, 0, 0, 0, 0)
        dialog.setOnDismissListener { input.text.clear(); closed() }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        input.requestFocus()
        return dialog
    }

    fun sheet(context: Context, message: String, preview: String,
        copy: () -> Unit, local: () -> Unit, close: () -> Unit, retry: (() -> Unit)? = null): ScrollView {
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
        if (retry != null) {
            add(line("Skydive rejected an optional feature. Try voice once without drawing or extra controls. Android will ask to share again.", 15f, false))
            add(action(context, "Review basic voice sharing", true, retry))
        }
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
        copy: () -> Unit, local: () -> Unit, retry: (() -> Unit)?, dismissed: () -> Unit): AlertDialog {
        val dialog = AlertDialog.Builder(host).create()
        dialog.setView(sheet(host, reason, report, { copy(); dialog.dismiss() },
            { dialog.dismiss(); local() }, dialog::dismiss,
            retry?.let { run -> { dialog.dismiss(); run() } }), 0, 0, 0, 0)
        dialog.setOnDismissListener { dismissed() }
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        return dialog
    }
}
