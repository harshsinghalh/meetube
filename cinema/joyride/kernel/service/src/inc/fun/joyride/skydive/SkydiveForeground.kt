package inc.`fun`.joyride.skydive

import android.accessibilityservice.AccessibilityService
import android.Manifest
import android.content.pm.PackageManager
import java.io.RandomAccessFile
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.*
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import inc.`fun`.joyride.MainActivity
import inc.`fun`.joyride.ChatLogin
import inc.`fun`.joyride.R
import inc.`fun`.joyride.SessionLimit
import inc.`fun`.joyride.StartWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

class SkydiveForeground : android.app.Service() {
    companion object {
        private const val CHANNEL = "joyride_session"
        internal fun permitted(context: Context, running: Boolean = false): Boolean = blocker(context, running) == null

        internal fun blocker(context: Context, running: Boolean = false, voice: Boolean = true): Failure? {
            if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
                context.getSystemService(PowerManager::class.java)?.isInteractive != true) return Failure.LOCKED
            if (voice && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                return Failure.MICROPHONE
            val manager = context.getSystemService(NotificationManager::class.java) ?: return Failure.NOTIFICATIONS
            if (!manager.areNotificationsEnabled() ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                return Failure.NOTIFICATIONS
            val channel = manager.getNotificationChannel(CHANNEL)
            return if ((channel == null && running) || channel?.importance == NotificationManager.IMPORTANCE_NONE)
                Failure.NOTIFICATIONS else null
        }
        private val current = MutableStateFlow<SkydiveForeground?>(null)
        val session = current.asStateFlow()
        val active get() = current.value
    }
    private val main = Handler(Looper.getMainLooper())
    private val timing by lazy { JSONObject(assets.open("skydive/timing.json").bufferedReader()
        .use { it.readText() }) }
    val handshake get() = timing.getJSONObject("transport").getInt("skydiveHandshakeMs")
    private val deadline = Runnable { fail(Failure.TIMEOUT) }
    private lateinit var trace: SessionTrace
    private val start = SystemClock.elapsedRealtime()
    private lateinit var ax: SkydiveWindows
    private lateinit var screen: Rect
    private var controls: SkydiveOverlays? = null
    private var gesture: SkydiveGesture? = null
    private var peer: SkydivePeer? = null
    private var microphone: SessionMicrophone? = null
    internal val muted get() = microphone?.muted
    private var target: SkydiveWindows.Target? = null
    private var serial = 0L
    private var w = 0
    private var h = 0
    private var count = 0
    // Use the encoder clock. Main-thread delivery can batch several callbacks.
    private var secondStart = 0L
    private var inSecond = 0
    private var peak = 0
    @Volatile var generation = -1L
        private set
    private var sharing: RandomAccessFile? = null
    private var input: RandomAccessFile? = null
    private fun releaseInput() {
        runCatching { input?.close() }; input = null
        runCatching { sharing?.close() }; sharing = null
        System.clearProperty("lighting.joyride.active")
    }
    private val locked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) fail(Failure.LOCKED)
            else blocker(context, running = true, voice = trace.voice)?.let { fail(it) }
        }
    }
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val serial = intent?.getLongExtra("attempt", 0L) ?: 0L
        if (intent?.action == "stop") {
            if (active == null) stopSelf()
            else if (::trace.isInitialized && trace.number == serial) end()
            return START_NOT_STICKY
        }
        if (active != null) return START_NOT_STICKY
        val attempts = SessionAttempts.local
        if (!attempts.claim(serial, ChatLogin(this).revision)) {
            attempts.current?.takeIf { it.number == serial && it.failure == Failure.ACCOUNT }?.let {
                MainActivity.update(Failure.ACCOUNT.message)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        trace = checkNotNull(attempts.current)
        val projection = intent?.getParcelableExtra("projection", Intent::class.java)
        val task = trace.takeTask()
        val access = SkydiveWindows.instance
        fun refuse(cause: Failure): Int {
            trace.finish(cause)
            trace.released()
            MainActivity.update(cause.message)
            stopSelf()
            return START_NOT_STICKY
        }
        if (access == null) return refuse(Failure.CONTROLS)
        if (task == null || projection == null) return refuse(Failure.CANCELLED)
        ax = access
        ax.dismissEndAlert()
        val manager = getSystemService(NotificationManager::class.java) ?: return refuse(Failure.NOTIFICATIONS)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.jr_app_name), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, serial.toInt(), Intent(this, javaClass).setAction("stop")
            .putExtra("attempt", serial), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val note = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.jr_notification_cursor)
            .setContentTitle(getString(R.string.jr_session_active)).setContentText("Tap to stop sharing and control")
            .setContentIntent(stop).setOngoing(true).build()
        val audio = if (task.isEmpty()) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        blocker(this, running = true, voice = trace.voice)?.let { return refuse(it) }
        try {
            startForeground(43183, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or audio)
        } catch (_: Exception) { return refuse(Failure.SERVICE) }
        current.value = this
        microphone = if (task.isEmpty()) SessionMicrophone(
            record = { enabled, applied -> peer?.setRecording(enabled, applied) },
            status = { if (active === this) MainActivity.update(getString(it)) }
        ) else null
        try {
            registerReceiver(locked, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
                addAction(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED)
                addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
            }, RECEIVER_NOT_EXPORTED)
            MainActivity.update(getString(R.string.jr_connecting))
            StartWidget.refresh(this)
            trace.mark(Stage.LEASE)
            sharing = RandomAccessFile(noBackupFilesDir.resolve("joyride-sharing.lock"), "rw")
            checkNotNull(sharing?.channel?.tryLock())
            System.setProperty("lighting.joyride.active", "true")
            if (trace.voice) input = RandomAccessFile(noBackupFilesDir.resolve("hable-input.lock"), "rw")
            awaitInput(task, projection, intent.getBooleanExtra("home", true), SystemClock.elapsedRealtime() + 1800)
        } catch (_: Exception) { fail(Failure.BUSY) }
        return START_NOT_STICKY
    }

    // Wake listening may still own the file immediately after the sharing
    // flag changes. Give it time to yield without blocking the main thread.
    private fun awaitInput(task: String, projection: Intent, home: Boolean, until: Long) {
        if (active !== this || !trace.active) return
        blocker(this, running = true, voice = trace.voice)?.let { return fail(it) }
        if (SkydiveWindows.instance !== ax) return fail(Failure.CONTROLS)
        val taken = try { !trace.voice || input?.channel?.tryLock() != null }
        catch (_: java.nio.channels.OverlappingFileLockException) { false }
        catch (_: Exception) { return fail(Failure.BUSY) }
        if (!taken) {
            if (SystemClock.elapsedRealtime() >= until) return fail(Failure.BUSY)
            main.postDelayed({ awaitInput(task, projection, home, until) }, 60)
            return
        }
        try {
            screen = ax.getSystemService(WindowManager::class.java)!!.maximumWindowMetrics.bounds
            controls = SkydiveOverlays(ax, timing.getJSONObject("overlay").getLong("announcementMs"))
            gesture = SkydiveGesture(ax, screen, controls!!, timing.getJSONObject("input").getLong("skydiveHoldMs"))
            startAtHome = home
            peer = SkydivePeer(this, task, projection, captureSize(), trace).also { it.start() }
            main.postDelayed(deadline, handshake.toLong())
            main.postDelayed({ end(getString(R.string.jr_pill_timeout), timedOut = true) },
                SessionLimit(this).timeoutMs)
        } catch (_: Exception) { fail(Failure.SERVICE) }
    }

    private var startAtHome = false
    private var movedHome = false

    // Stay on the consent page through signaling. Never take the user away
    // from another app if they switched while waiting for the remote peer.
    fun prepareCapture(): Boolean {
        if (active !== this || !trace.active) return false
        blocker(this, running = true, voice = trace.voice)?.let { fail(it); return false }
        if (SkydiveWindows.instance !== ax) { fail(Failure.CONTROLS); return false }
        if (startAtHome && MainActivity.inFront) {
            movedHome = runCatching { ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }.getOrDefault(false)
            if (!movedHome) { fail(Failure.CONTROLS); return false }
        }
        return true
    }

    fun connected(voice: Boolean) {
        if (active !== this) return
        if (!trace.mark(Stage.LIVE)) return fail(Failure.UNKNOWN)
        main.removeCallbacks(deadline)
        controls?.connected(voice)
        if (voice) microphone?.connect() else MainActivity.update(getString(R.string.jr_working))
        observe()
        Log.i("Joyride", "Connected in ${SystemClock.elapsedRealtime()-start} ms")
    }

    internal fun setMicrophoneMuted(value: Boolean) {
        if (active === this) microphone?.mute(value)
    }

    private fun captureSize() = SkydiveVideo.captureSize(screen.width(), screen.height())

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::screen.isInitialized) observe()
    }

    fun observe() {
        if (active !== this || !::screen.isInitialized) return
        val bounds = ax.getSystemService(WindowManager::class.java)!!.maximumWindowMetrics.bounds
        val resized = bounds != screen
        val next = runCatching { ax.target() }.getOrNull()
        if (!resized && target == next) return
        if (resized) {
            // The gesture mapper shares this Rect. Invalidate old coordinates even
            // when the same app and focused view survive rotation.
            screen.set(bounds)
            w = 0
            h = 0
            peer?.resize(captureSize())
        }
        controls?.targetChanged(next != null)
        target = next
        interruptInput()
    }

    fun interruptInput() {
        generation = if (target == null) -1L else ++serial
        gesture?.cancel()
        peer?.interrupt()
    }

    fun frame(epoch: Long, stamp: Long, width: Int, height: Int): Boolean {
        if (active !== this || epoch != generation || epoch < 0) return false
        // The encoder can still have a picture from the previous orientation queued.
        if ((width > height) != (screen.width() > screen.height())) return false
        if (w != 0 && (w != width || h != height)) {
            end("Video resolution changed")
            return false
        }
        w = width
        h = height
        if (stamp - secondStart >= 1000) {
            secondStart = stamp
            inSecond = 0
        }
        peak = maxOf(peak, ++inSecond)
        if (++count == 1) trace.mark(Stage.VIDEO)
        return true
    }

    fun dispatch(method: String, p: JSONObject, done: (Boolean) -> Unit) {
        if (active !== this) return done(false)
        if (method == "drag" && p.optString("phase") == "cancel") {
            gesture?.cancel(p.optLong("gesture_id", -1))
            return done(true)
        }
        observe()
        val window = target ?: return done(false)
        if (p.optLong("input_window", -1) != generation || w == 0) return done(false)
        trace.mark(Stage.ACTION)
        // Shortcuts and typing can start an action without moving the pointer.
        if (method == "press_key" || method == "type_text") controls?.dismissGreeting()
        try {
            when (method) {
                "skydive_label" -> done(controls?.announce(p.getString("text")) == true)
                "skydive_ink" -> done(controls?.draw(p, w, h) == true)
                "type_text" -> done(SkydiveEditor.apply(ax, window, p, p.getString("text")))
                "press_key" -> done(when (p.getString("key").lowercase()) {
                    "back","esc","escape","browser_back","browserback","alt+left" ->
                        ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    "spotlight" -> {
                        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                        val pkg = home?.activityInfo?.packageName ?: return done(false)
                        ax.startActivity(Intent(Intent.ACTION_ALL_APPS).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        true
                    }
                    else -> SkydiveEditor.apply(ax, window, p, null)
                })
                else -> gesture!!.apply(method, p, w, h, done)
            }
        } catch (_: Exception) { done(false) }
    }

    internal fun fail(cause: Failure, at: Stage? = null) = end(cause.message, cause = cause, at = at)

    internal fun end(reason: String? = null, timedOut: Boolean = false,
        cause: Failure = if (reason == null || timedOut) Failure.STOPPED else Failure.INTERRUPTED,
        at: Stage? = null) {
        if (active !== this || !trace.finish(cause, at)) return
        val ended = trace
        current.value = null
        ax.clearBinding()
        generation = -1
        main.removeCallbacksAndMessages(null)
        gesture?.cancel()
        runCatching { unregisterReceiver(locked) }
        // The native release runs on the WebRTC worker. Keep both file locks
        // until it has actually relinquished the recorder and projection.
        val endingPeer = peer
        peer = null
        fun released(ok: Boolean) {
            releaseInput()
            ended.released(ok)
            if (SessionAttempts.local.current === ended) MainActivity.update()
        }
        if (endingPeer == null) released(true) else endingPeer.close(::released)
        val pillShown = try {
            timedOut && reason != null && controls?.showEndPill(reason) == true
        } catch (e: RuntimeException) {
            Log.w("Joyride", "Could not show timeout message", e)
            false
        }
        if (!pillShown) controls?.close()
        StartWidget.refresh(this)
        if (reason == null && count > 0) StartWidget.sessionCompleted(this)
        if (cause == Failure.ACCESS) MainActivity.skydiveDenied() else MainActivity.update(reason.orEmpty())
        if (movedHome && ended.hasError && !ended.reached(Stage.LIVE) && cause != Failure.LOCKED) {
            // We sent the user home for startup. Don't interrupt another app
            // if they moved on while waiting for the server.
            runCatching {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                val launcher = packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
                if (launcher != null && ax.target()?.app == launcher) {
                    ax.startActivity(Intent(ax, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }.onFailure { Log.w("Joyride", "Could not return to Joyride") }
        }
        if (reason != null && !pillShown && cause != Failure.ACCESS && cause != Failure.LOCKED) Toast.makeText(this, reason, Toast.LENGTH_SHORT).show()
        Log.i("Joyride", "Session closed · $count usable frames · peak $peak in one second")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() { end(); super.onDestroy() }
}
