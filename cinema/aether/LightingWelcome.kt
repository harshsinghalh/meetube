package app.aether

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.media.MediaMetadataRetriever
import android.os.PowerManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Avoid opening a second software decoder on the welcome screen. Keep codec discovery
// and the still frame extraction away from composition and cancel on leaving MeeTune.
private fun canLoop(context: Context): Boolean {
    if (context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true ||
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return false
    return MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
        !codec.isEncoder && codec.isHardwareAccelerated &&
            codec.supportedTypes.any { it.equals("video/avc", ignoreCase = true) } &&
            runCatching {
                codec.getCapabilitiesForType("video/avc").videoCapabilities
                    ?.areSizeAndRateSupported(720, 1280, 24.0) == true
            }.getOrDefault(false)
    }
}

private fun still(context: Context): android.graphics.Bitmap? {
    val reader = MediaMetadataRetriever()
    try {
        context.resources.openRawResourceFd(R.raw.welcome_water).use { file ->
            reader.setDataSource(file.fileDescriptor, file.startOffset, file.length)
            return reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 540, 960)
        }
    } finally {
        reader.release()
    }
}

@Composable
internal fun LightingWelcome(modifier: Modifier, reduced: Boolean, original: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val motion by produceState<Boolean?>(null, reduced, context) {
        value = if (reduced) false else withContext(Dispatchers.IO) {
            runCatching { canLoop(context) }.getOrDefault(false)
        }
    }
    if (motion == true && !reduced) {
        original()
        return
    }
    Box(modifier.background(Color.Black)) {
        if (motion == false) {
            val poster by produceState<android.graphics.Bitmap?>(null, context) {
                value = withContext(Dispatchers.IO) { runCatching { still(context) }.getOrNull() }
            }
            poster?.let {
                Image(it.asImageBitmap(), null, Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop, alpha = .56f)
            }
        }
    }
}
