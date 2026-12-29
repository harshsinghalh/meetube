package inc.`fun`.joyride

import android.content.Context
import androidx.core.content.edit
import java.util.concurrent.TimeUnit

internal class SessionLimit(context: Context) {
    companion object {
        const val KEY = "session_limit_minutes"
    }

    private val setup = context.getSharedPreferences("joyride_setup", Context.MODE_PRIVATE)
    val choices = listOf(10, 30, 60)

    var minutes: Int
        get() = setup.getInt(KEY, 0).takeIf { it in choices } ?: choices.last()
        set(value) {
            require(value in choices)
            setup.edit { putInt(KEY, value) }
        }

    val timeoutMs get() = TimeUnit.MINUTES.toMillis(minutes.toLong())
}
