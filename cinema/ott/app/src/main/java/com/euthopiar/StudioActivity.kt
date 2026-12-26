package com.euthopiar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme

/** Open the same editor without constructing the entire navigation and playback stack. */
class StudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HostHooks.styles.accept(this, if (savedInstanceState == null) intent else null)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                StudioPanel("Appearance") { finish() }
            }
        }
    }
}
