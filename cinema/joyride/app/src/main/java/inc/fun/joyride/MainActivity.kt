package inc.`fun`.joyride

import android.Manifest
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.DecelerateInterpolator
import android.widget.*
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import inc.`fun`.joyride.art.*
import inc.`fun`.joyride.skydive.Failure
import inc.`fun`.joyride.skydive.SessionAttempts
import inc.`fun`.joyride.skydive.SessionTrace
import inc.`fun`.joyride.skydive.Stage
import inc.`fun`.joyride.skydive.SkydiveForeground
import inc.`fun`.joyride.skydive.SkydiveWindows
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.net.UnknownHostException

class MainActivity : ComponentActivity() {
    // Only the state-checked loopback request can authenticate the user.
    private val authTab = AuthTabIntent.registerActivityResultLauncher(this) { result ->
        if (result.resultCode == AuthTabIntent.RESULT_CANCELED) cancelCallback?.invoke()
    }
    private enum class Page { WELCOME, SIGN_IN, ACCESS, HOME }
    private val login by lazy { ChatLogin(applicationContext) }
    private val setup by lazy { getSharedPreferences("joyride_setup", MODE_PRIVATE) }
    private val live get() = SkydiveForeground.active != null
    private val connected get() = SkydiveWindows.instance != null
    private val controls by lazy { ComponentName(this, SkydiveWindows::class.java) }
    private val accessGuide = AccessGuide.current()
    // A service can still be enabled while Android is rebinding it after an update.
    private val controlsEnabled get() = connected || isServiceEnabled(contentResolver, controls)
    private val controlsWait = ControlsWait()
    private val main = Handler(Looper.getMainLooper())
    private val reconnectTimeout = Runnable { refresh() }
    private val back = OnBackInvokedCallback { goBack() }
    private lateinit var container: ScrollView
    private lateinit var pages: FrameLayout
    private val current get() = pages.getChildAt(pages.childCount - 1)
    private lateinit var page: Page
    private var unwrapped = false
    private var awaitingLogin = false
    private enum class AccessStep { INTRO, GUIDE, RETRY }
    private var accessStep = AccessStep.INTRO
    private var accessDenied = false
    private val player = PlayerLaunch()
    private var gateGeneration = 0
    private var waitingForHost: Runnable? = null
    private var pendingResult: (() -> Unit)? = null
    private var widgetStart = false
    private var offerWidget = false
    private val history = SessionAttempts.local
    private var pendingStart = false
    private var startAttempt: SessionTrace? = null
    // Bind Android results to the prompt that launched them, also across rotation.
    private fun requestCode(base: Int, attempt: SessionTrace) =
        base + (attempt.number % 16000L).toInt() * 2
    // A tile or widget start returns to the app underneath instead of the home screen.
    private var quickStart = false
    private var popup: PopupMenu? = null
    private var dialog: AlertDialog? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        container = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setOnApplyWindowInsetsListener { v, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                val pad = ((windowManager.currentWindowMetrics.bounds.width() - safe.left - safe.right - dp(520)) / 2).coerceAtLeast(0)
                v.setPadding(safe.left + pad, safe.top, safe.right + pad, safe.bottom)
                insets
            }
        }
        pages = FrameLayout(this)
        container.addView(pages, MATCH_PARENT, MATCH_PARENT)
        // Never show the previous account or session diagnostics in Recents.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        container.visibility = View.INVISIBLE
        setContentView(container)
        unwrapped = state?.getBoolean("unwrapped") == true
        awaitingLogin = state?.getBoolean("awaitingLogin") ?: signing
        accessStep = state?.getString("accessStep")?.let(AccessStep::valueOf) ?: AccessStep.INTRO
        startAttempt = history.current?.takeIf {
            it.number == state?.getLong("startAttempt") && it.active && !it.reached(Stage.SERVICE)
        }
        pendingStart = state?.getBoolean("pendingStart") == true && startAttempt != null
        quickStart = state?.getBoolean("quickStart") == true
        controlsWait.deadline = if (pendingStart) state?.getLong("controlsDeadline") ?: 0L else 0L
        accessDenied = state?.getBoolean("accessDenied") == true
        readLaunch(intent, restored = state != null)
        val saved = state?.getString("page")?.let(Page::valueOf)
        show(when {
            live -> Page.HOME
            saved != null -> saved
            !setup.getBoolean("welcomed", false) -> Page.WELCOME
            !login.signedIn -> Page.SIGN_IN
            !setup.getBoolean("finished", false) -> Page.ACCESS
            else -> Page.HOME
        })
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("page", page.name)
        out.putBoolean("unwrapped", (current as? WelcomeView)?.unwrapped ?: unwrapped)
        out.putBoolean("awaitingLogin", awaitingLogin)
        out.putString("accessStep", accessStep.name)
        out.putBoolean("accessDenied", accessDenied)
        out.putBoolean("pendingStart", pendingStart)
        startAttempt?.let { out.putLong("startAttempt", it.number) }
        out.putBoolean("quickStart", quickStart)
        out.putLong("controlsDeadline", controlsWait.deadline)
    }

    private fun show(next: Page, rebuild: Boolean = false) {
        if (::page.isInitialized && page == next && !rebuild) return
        offerWidget = false
        page = next
        val intro = (current as? WelcomeView)?.takeIf {
            next == Page.SIGN_IN && it.width > 0 && ValueAnimator.areAnimatorsEnabled()
        }
        if (intro == null) pages.removeAllViews()
        val screen = when (next) {
            Page.WELCOME -> WelcomeView(this, unwrapped) {
                unwrapped = true
                setup.edit().putBoolean("welcomed", true).apply()
                show(Page.SIGN_IN)
            }
            Page.SIGN_IN -> SetupView(this, false, ::goBack, ::signIn) {}
            Page.ACCESS -> SetupView(this, true, ::goBack, ::enableAccess, ::skip)
            Page.HOME -> HomeView(this, {
                if (live) SkydiveForeground.active?.end() else startVoice()
            }, ::options) { browse(Uri.parse("https://discord.gg/qYBbGmwBhr")) }
        }
        pages.addView(screen, MATCH_PARENT, MATCH_PARENT)
        if (intro != null) {
            // Cover the greeting in place. Joy stays at his final pose until the new page passes.
            intro.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            screen.setBackgroundColor(Color.BLACK)
            screen.translationX = intro.width.toFloat()
            screen.animate().translationX(0f).setDuration(300).setInterpolator(DecelerateInterpolator())
                .withEndAction { pages.removeView(intro) }.start()
        }
        container.scrollTo(0, 0)
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
        if (next == Page.SIGN_IN || next == Page.ACCESS)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back)
        refresh()
    }

    private fun goBack() {
        player.cancel()
        when (page) {
            Page.SIGN_IN -> { unwrapped = true; show(Page.WELCOME) }
            Page.ACCESS -> {
                if (accessStep != AccessStep.INTRO && controlsEnabled) return finishSetup()
                when (accessStep) {
                    AccessStep.RETRY -> showAccessGuide()
                    AccessStep.GUIDE -> {
                        accessStep = AccessStep.INTRO
                        show(Page.ACCESS, rebuild = true)
                    }
                    AccessStep.INTRO -> if (pendingStart) skip() else show(Page.SIGN_IN)
                }
            }
            else -> Unit
        }
    }

    private fun refresh() {
        if (startAttempt?.active == false || live) {
            pendingStart = false
            startAttempt = null
            controlsWait.deadline = 0L
        }
        if (page == Page.HOME && denialPending && !live) {
            denialPending = false
            player.cancel()
            accessDenied = true
            widgetStart = false
            pendingStart = false
            controlsWait.deadline = 0L
            awaitingLogin = false
            signInError = null
            offerWidget = false
        }
        if (page == Page.SIGN_IN && awaitingLogin && login.signedIn) {
            awaitingLogin = false
            return show(Page.ACCESS)
        }
        if ((page == Page.ACCESS || page == Page.HOME) && !login.signedIn && !live) {
            if (pendingStart) cancelStart(Failure.ACCOUNT)
            return show(Page.SIGN_IN)
        }
        if (page == Page.ACCESS && (accessStep != AccessStep.INTRO || pendingStart) && controlsEnabled) return finishSetup()
        when (val view = current) {
            is SetupView -> if (page == Page.SIGN_IN) {
                val title = "I'm powered by ChatGPT"
                if (finishingLogin) view.show(title, getString(R.string.jr_sharing_notice), "Finishing sign-in…", busy = true)
                else if (signing) view.show(title, "Finish sign-in in your browser, then return here.",
                    if (browserUrl == null) "Opening sign-in…" else "Continue sign-in", busy = browserUrl == null)
                else view.show(title,
                    signInError ?: getString(R.string.jr_sharing_notice),
                    if (login.signedIn) "Continue" else "Sign in with ChatGPT")
            } else {
                val title = "Choose whether to allow control"
                val controls = getString(R.string.jr_controls_name)
                if (controlsEnabled) view.show(title, "You can turn off $controls in Accessibility at any time.", "Continue")
                else if (accessStep != AccessStep.INTRO)
                    view.showAccessHelp(accessStep == AccessStep.RETRY, ::openAppInfo, ::showAccessGuide, accessGuide)
                else view.show(title, getString(R.string.jr_enable_controls, controls),
                    "Enable app access", canSkip = true)
            }
            is HomeView -> {
                val last = history.current
                val idle = !live && !pendingStart && !signing && last?.cleaned != false
                view.alternatives(if (idle && !accessDenied && !awaitingLogin && login.signedIn) ::textSession else null,
                    if (idle && localReceiver() != null) ::localHabble else null)
                view.details(if (!live && !signing && !pendingStart && last?.hasError == true)
                    ({ showDiagnostics(last) }) else null)
                if ((accessDenied || awaitingLogin) && !live) {
                    if (signing || (accessDenied && (!awaitingLogin || signInError != null))) {
                        return view.showAccount(signing, finishingLogin, browserUrl != null, signInError, ::signIn)
                    }
                    message = signInError.orEmpty()
                    awaitingLogin = false
                    accessDenied = false
                }
                if (controlsWait.deadline != 0L && visible.value === this) {
                    main.removeCallbacks(reconnectTimeout)
                    when (controlsWait.advance(SystemClock.uptimeMillis(), connected, controlsEnabled)) {
                        ControlsWait.Result.ENABLE -> return show(Page.ACCESS)
                        ControlsWait.Result.WAIT -> main.postAtTime(reconnectTimeout, controlsWait.deadline)
                        ControlsWait.Result.READY -> requestVoicePermissions()
                        ControlsWait.Result.TIMEOUT -> {
                            cancelStart(Failure.CONTROLS)
                            message = getString(R.string.jr_controls_timeout)
                        }
                        ControlsWait.Result.IDLE -> Unit
                    }
                }
                if (!widgetStart && !live && !pendingStart && message.isEmpty() && visible.value === this) {
                    offerWidget = offerWidget || StartWidget.takeOffer(this, setup)
                }
                val status = if (controlsWait.deadline != 0L) getString(R.string.jr_controls_wait) else message
                view.show(live, pendingStart || (!live && last?.cleaned == false), status, if (offerWidget) ::addWidget else null)
            }
        }
    }

    private fun browse(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "A web browser is required.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openSignIn(uri: Uri): Boolean {
        val browser = CustomTabsClient.getPackageName(this, null)
        if (browser != null && CustomTabsClient.isAuthTabSupported(this, browser)) {
            val tab = AuthTabIntent.Builder().build()
            tab.intent.setPackage(browser)
            try {
                tab.launch(authTab, uri, ChatLogin.RETURN_SCHEME)
                return true
            } catch (_: ActivityNotFoundException) {
                // The browser may have changed since the capability check.
            }
        }
        startActivity(Intent(Intent.ACTION_VIEW, uri))
        return false
    }

    private fun signIn() {
        val switching = page == Page.HOME
        if (!switching && login.signedIn) return show(Page.ACCESS)
        if (history.current?.cleaned == false) return
        awaitingLogin = true
        if (signing) {
            try {
                browserUrl?.let { openSignIn(it) }
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "A web browser is required.", Toast.LENGTH_LONG).show()
            }
            return
        }
        signing = true
        signInError = null
        refresh()
        val auth = login
        val app = applicationContext
        val service = Intent(app, SignInService::class.java)
        fun finishCallback() {
            if (cancelCallback == null) return
            cancelCallback = null
            browserUrl = null
            app.stopService(service)
        }
        loginScope.launch {
            val failure = runCatching {
                auth.login(switching = switching, openBrowser = { uri, cancel ->
                    withContext(Dispatchers.Main) {
                        val activity = awaitActivity()
                        activity.startForegroundService(service)
                        cancelCallback = cancel
                        browserUrl = uri
                        activity.openSignIn(uri)
                    }
                }, awaitReturn = {
                    withContext(Dispatchers.Main) {
                        finishCallback()
                        finishingLogin = true
                        visible.value?.refresh()
                        awaitActivity()
                        Unit
                    }
                })
            }.exceptionOrNull()
            withContext(Dispatchers.Main) {
                finishCallback()
                signing = false
                finishingLogin = false
                signInError = when (failure) {
                    null -> null
                    is ActivityNotFoundException -> "A web browser is required."
                    is ChatLogin.Denied -> "Sign-in didn’t complete. Try again."
                    is UnknownHostException -> "Couldn’t reach OpenAI. Check your connection and try again."
                    is TimeoutCancellationException, is java.net.SocketTimeoutException -> "Sign-in timed out. Try again."
                    is ChatLogin.ExchangeFailed -> "OpenAI couldn’t complete sign-in (HTTP ${failure.status}). Try again."
                    else -> "Sign-in didn’t finish. Check your browser and try again."
                }
                if (failure != null) android.util.Log.w("Joyride", "Sign-in failed: " + failure.javaClass.simpleName)
                visible.value?.refresh()
            }
        }
    }

    private fun showAccessGuide() {
        accessStep = AccessStep.GUIDE
        refresh()
    }

    private fun openAppInfo() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            accessStep = AccessStep.RETRY
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Touch and hold Joyride, then tap App info.", Toast.LENGTH_LONG).show()
        }
    }

    private fun enableAccess() {
        if (controlsEnabled) return finishSetup()
        try {
            // Stock Settings scrolls to and highlights this preference. Other Settings apps can ignore it.
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(":settings:fragment_args_key", controls.flattenToString()))
            accessStep = AccessStep.GUIDE
            val hint = if (accessGuide == AccessGuide.ANDROID) R.string.jr_controls_hint else R.string.jr_galaxy_hint
            Toast.makeText(this, getString(hint, getString(R.string.jr_controls_name)),
                Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Open Accessibility in Android Settings.", Toast.LENGTH_LONG).show()
        }
    }

    private fun skip() {
        player.cancel()
        if (pendingStart) cancelStart(Failure.CANCELLED)
        finishSetup()
    }

    private fun finishSetup() {
        accessStep = AccessStep.INTRO
        setup.edit().putBoolean("finished", true).apply()
        if (pendingStart) controlsWait.begin(SystemClock.uptimeMillis())
        show(Page.HOME)
        handleLaunch()
    }

    private fun addWidget() {
        offerWidget = false
        refresh()
        if (!StartWidget.requestPin(this, setup)) {
            dialog = AlertDialog.Builder(this).setTitle(R.string.jr_add_widget).setMessage(R.string.jr_manual_widget)
                .setPositiveButton(android.R.string.ok, null).show()
        }
    }

    private fun addTile() {
        val manager = getSystemService(StatusBarManager::class.java)
        if (manager == null) {
            Toast.makeText(this, R.string.jr_manual_tile, Toast.LENGTH_LONG).show()
            return
        }
        manager.requestAddTileService(
            ComponentName(this, StartTile::class.java),
            getString(R.string.jr_app_name),
            Icon.createWithResource(this, R.drawable.jr_notification_cursor),
            mainExecutor
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Unit
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    Toast.makeText(this, R.string.jr_tile_already_added, Toast.LENGTH_SHORT).show()
                else -> Toast.makeText(this, R.string.jr_manual_tile, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun chooseSessionLimit() {
        val limit = SessionLimit(this)
        val labels = limit.choices.map {
            resources.getQuantityString(R.plurals.jr_session_minutes, it, it)
        }.toTypedArray()
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.jr_session_limit)
            .setSingleChoiceItems(labels, limit.choices.indexOf(limit.minutes)) { picker, index ->
                limit.minutes = limit.choices[index]
                picker.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun options(anchor: View) {
        if (pendingStart || signing || popup != null) return
        val options = PopupMenu(this, anchor, Gravity.END, 0, R.style.jr_InstantPopupMenu)
        val session = SkydiveForeground.active
        if (session != null) {
            val current = session.muted ?: return
            options.menu.add(if (current) R.string.jr_unmute_microphone else R.string.jr_mute_microphone).setOnMenuItemClickListener {
                session.setMicrophoneMuted(!current)
                true
            }
            options.setOnDismissListener { popup = null }
            popup = options
            return options.show()
        }
        history.current?.takeIf { it.hasError }?.let { last ->
            options.menu.add("Session details").setOnMenuItemClickListener {
                showDiagnostics(last)
                true
            }
        }
        if (history.current?.cleaned == false) return
        val basic = setup.getBoolean("basic_request", false)
        options.menu.add(if (basic) "Use full Android request" else "Use basic Android request")
            .setOnMenuItemClickListener {
                setup.edit().putBoolean("basic_request", !basic).apply()
                message = if (basic) "Full request selected. Optional controls and drawing enabled."
                    else "Basic request selected. Optional controls and drawing off. Tap Start for a new session."
                refresh()
                true
            }
        val hidden = setup.getBoolean(HomeView.HIDE_SHARE_TIP, false)
        options.menu.add(if (hidden) "Show screen sharing tip" else "Hide screen sharing tip").setOnMenuItemClickListener {
            setup.edit().putBoolean(HomeView.HIDE_SHARE_TIP, !hidden).apply()
            refresh()
            true
        }
        options.menu.add(R.string.jr_session_limit).setOnMenuItemClickListener {
            chooseSessionLimit()
            true
        }
        options.menu.add(R.string.jr_add_widget).setOnMenuItemClickListener {
            addWidget()
            true
        }
        options.menu.add(R.string.jr_add_tile).setOnMenuItemClickListener {
            addTile()
            true
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            options.menu.add(R.string.jr_replay_setup).setOnMenuItemClickListener {
                unwrapped = false
                show(Page.WELCOME)
                true
            }
        }
        val accountAction = if (history.current?.failure == Failure.AUTH) "Sign in again" else getString(R.string.jr_switch_account)
        if (!accessDenied) options.menu.add(accountAction).setOnMenuItemClickListener {
            signIn()
            true
        }
        options.menu.add(R.string.jr_sign_out).setOnMenuItemClickListener {
            accessDenied = false
            awaitingLogin = false
            if (history.current?.cleaned == false) return@setOnMenuItemClickListener true
            login.signOut()
            history.clear()
            setup.edit().remove("finished").apply()
            message = ""
            show(Page.SIGN_IN)
            true
        }
        options.setOnDismissListener { popup = null }
        popup = options
        options.show()
    }

    private fun localReceiver() = intent.getParcelableExtra("lighting.habble.return", android.os.ResultReceiver::class.java)

    private fun localHabble() {
        if (live || pendingStart || history.current?.cleaned == false || isFinishing) return
        // Empty one-shot callback to the originating screen. No remote command,
        // account, task or captured content can cross this boundary.
        localReceiver()?.send(1, null)
        intent.removeExtra("lighting.habble.return")
        finish()
    }

    private fun textSession() {
        if (dialog != null || live || pendingStart || signing || isFinishing) return
        dialog = SessionDetails.compose(this, { text ->
            if (!isFinishing && visible.value === this) startVoice(task = text)
        }) { dialog = null }
    }

    private fun startVoice(quick: Boolean = false, task: String = "", basicOnce: Boolean = false) {
        if (visible.value !== this || isFinishing) return
        if (page != Page.HOME || accessDenied || signing || live || pendingStart) return
        if (!login.signedIn) return show(Page.SIGN_IN)
        val trace = history.begin(login.revision, task, basicOnce || setup.getBoolean("basic_request", false)) ?: return
        startAttempt = trace
        trace.mark(Stage.CONTROLS)
        quickStart = quick
        offerWidget = false
        message = ""
        pendingStart = true
        controlsWait.begin(SystemClock.uptimeMillis())
        refresh()
    }

    private fun cancelStart(cause: Failure) {
        val trace = startAttempt
        startAttempt = null
        pendingStart = false
        quickStart = false
        controlsWait.deadline = 0L
        pendingResult = null
        if (trace != null && !trace.reached(Stage.SERVICE) && trace.finish(cause)) {
            trace.released()
            message = cause.message
        }
    }

    private fun requestVoicePermissions() {
        val attempt = startAttempt ?: return
        if (!attempt.mark(Stage.PERMISSIONS)) return
        val missing = listOfNotNull(Manifest.permission.RECORD_AUDIO.takeIf { attempt.voice },
            Manifest.permission.POST_NOTIFICATIONS)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) share(attempt)
        else try {
            requestPermissions(missing.toTypedArray(), requestCode(MICROPHONE, attempt))
        } catch (_: RuntimeException) {
            cancelStart(Failure.SERVICE)
        }
    }

    private fun share(attempt: SessionTrace) {
        if (attempt !== startAttempt || !attempt.mark(Stage.CONSENT)) return
        SkydiveForeground.blocker(this, voice = attempt.voice)?.let {
            cancelStart(it)
            return
        }
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)!!
            val prompt = if (Build.VERSION.SDK_INT >= 34) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else manager.createScreenCaptureIntent()
            startActivityForResult(prompt, requestCode(SCREEN, attempt))
        } catch (_: RuntimeException) {
            cancelStart(Failure.CAPTURE)
        }
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, names, grants)
        val attempt = startAttempt ?: return
        if (code != requestCode(MICROPHONE, attempt) || !pendingStart || attempt.reached(Stage.CONSENT)) return
        if (grants.isNotEmpty() && grants.all { it == PackageManager.PERMISSION_GRANTED })
            afterHostCheck { share(attempt) }
        else cancelStart(SkydiveForeground.blocker(this, voice = attempt.voice) ?: Failure.CANCELLED)
        refresh()
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val attempt = startAttempt ?: return
        if (code != requestCode(SCREEN, attempt) || !pendingStart || !attempt.reached(Stage.CONSENT) ||
            attempt.reached(Stage.GRANTED)) return
        if (result != RESULT_OK || data == null) {
            cancelStart(Failure.CANCELLED)
            return refresh()
        }
        afterHostCheck { acceptProjection(attempt, data) }
    }

    // Android delivers permission results before onResume. Never start a
    // foreground service in the background or from an expired profile.
    private fun afterHostCheck(action: () -> Unit) {
        if (visible.value === this) action() else if (pendingResult == null) pendingResult = action
    }

    private fun acceptProjection(attempt: SessionTrace, data: Intent) {
        if (attempt !== startAttempt || !pendingStart || !attempt.active) return
        val blocker = SkydiveForeground.blocker(this, voice = attempt.voice)
        when {
            !login.signedIn || login.revision != attempt.revision -> cancelStart(Failure.ACCOUNT)
            !connected -> cancelStart(Failure.CONTROLS)
            blocker != null -> cancelStart(blocker)
            !live && attempt.mark(Stage.GRANTED) -> try {
                startForegroundService(Intent(this, SkydiveForeground::class.java)
                    .putExtra("projection", data).putExtra("home", !quickStart)
                    .putExtra("attempt", attempt.number))
                startAttempt = null
                pendingStart = false
                if (quickStart) moveTaskToBack(true)
            } catch (_: RuntimeException) {
                cancelStart(Failure.SERVICE)
            }
        }
        quickStart = false
        refresh()
    }

    private fun showDiagnostics(trace: SessionTrace) {
        if (dialog != null || live || trace !== history.current || !trace.hasError) return
        val abi = Build.SUPPORTED_ABIS.firstOrNull { it in setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86") }
        val build = packageManager.getPackageInfo(packageName, 0).longVersionCode
        val diagnostic = "build=$build api=${Build.VERSION.SDK_INT} abi=${abi ?: "other"}\n" + trace.snapshot()
        val retry: (() -> Unit)? = if (!trace.canTryBasic() || login.revision != trace.revision) null else ({
            if (trace === history.current && trace.canTryBasic() && login.revision == trace.revision)
                startVoice(basicOnce = true)
        })
        dialog = SessionDetails.show(this, trace.failure!!.message, diagnostic, {
            if (trace === history.current && !live) {
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                    ClipData.newPlainText("Joyride session details", diagnostic))
            }
        }, ::localHabble, retry) { dialog = null }
    }

    private fun readLaunch(source: Intent, restored: Boolean = false) {
        val history = source.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        widgetStart = !restored && !history && source.component?.className == "$packageName.WidgetStart"
        player.received(source.action == PlayerLaunch.ACTION &&
            source.component == ComponentName(this, MainActivity::class.java),
            restored, history, SystemClock.elapsedRealtime())
        if (source.action == PlayerLaunch.ACTION) source.action = null
    }

    private fun handleLaunch() {
        if (visible.value !== this || isFinishing) return
        val quick = widgetStart
        widgetStart = false
        // An explicit player launch may finish onboarding before it reaches Home.
        if (page != Page.HOME) return
        val idle = !live && !pendingStart && !signing && !accessDenied &&
            !awaitingLogin && history.current?.cleaned != false
        val fromPlayer = player.take(SystemClock.elapsedRealtime(), idle)
        if (idle && (quick || fromPlayer)) {
            dialog?.dismiss()
            // Player starts stay on this page until Skydive accepts. Only the
            // tile and widget return to the app underneath immediately.
            startVoice(quick = quick)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLaunch(intent)
    }

    override fun onResume() {
        super.onResume()
        // The host process alone owns the current Kids profile and PIN timeout.
        // Explicit, non-exported, result-code-only IPC. A missing reply fails closed.
        val generation = ++gateGeneration
        fun checked(allowed: Boolean) {
            if (generation != gateGeneration || isFinishing || isDestroyed) return
            gateGeneration++
            waitingForHost?.let(main::removeCallbacks)
            waitingForHost = null
            if (!allowed) {
                SkydiveForeground.active?.end()
                pendingResult = null
                if (pendingStart) cancelStart(Failure.CANCELLED)
                Toast.makeText(this, "Unlock your MeeTube profile before opening Joyride.", Toast.LENGTH_LONG).show()
                return finish()
            }
            visible.value = this
            container.visibility = View.VISIBLE
            val result = pendingResult
            pendingResult = null
            result?.invoke()
            refresh()
            handleLaunch()
        }
        waitingForHost = Runnable { checked(false) }.also { main.postDelayed(it, 8_000L) }
        try {
            val check = Intent("lighting.joyride.CHECK_PROFILE")
                .setClassName(this, "com.newtube.mobile.ui.hable.JoyrideProfileGate")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            sendOrderedBroadcast(check, null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = checked(resultCode == RESULT_OK)
            }, main, RESULT_CANCELED, null, null)
        } catch (_: RuntimeException) {
            checked(false)
        }
    }

    override fun onPause() {
        gateGeneration++
        waitingForHost?.let(main::removeCallbacks)
        waitingForHost = null
        main.removeCallbacks(reconnectTimeout)
        popup?.dismiss()
        offerWidget = false
        visible.compareAndSet(this, null)
        super.onPause()
    }

    override fun onStop() {
        // A result received just before a background transition cannot be
        // retained for some later visit. A new tap must get a new grant.
        if (pendingResult != null) cancelStart(Failure.CANCELLED)
        container.visibility = View.INVISIBLE
        dialog?.dismiss()
        super.onStop()
    }

    override fun onDestroy() {
        if ((isFinishing || pendingResult != null) && pendingStart) cancelStart(Failure.CANCELLED)
        dialog?.dismiss()
        super.onDestroy()
    }

    companion object {
        internal fun isServiceEnabled(resolver: ContentResolver, service: ComponentName): Boolean {
            val enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return enabled?.split(':')?.any { ComponentName.unflattenFromString(it) == service } == true
        }

        private const val MICROPHONE = 1
        private const val SCREEN = 2
        internal val inFront get() = visible.value != null
        private val visible = MutableStateFlow<MainActivity?>(null)
        private val loginScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("ChatGPT sign-in"))
        private const val RETURN_TIMEOUT_MS = 180_000L
        private suspend fun awaitActivity() = withTimeout(RETURN_TIMEOUT_MS) { visible.filterNotNull().first() }

        private var finishingLogin = false
        private var signing = false
        private var browserUrl: Uri? = null
        private var cancelCallback: (() -> Unit)? = null
        private var signInError: String? = null
        private var message = ""
        private var denialPending = false

        internal fun skydiveDenied() {
            denialPending = true
            update("")
        }

        fun update(text: String? = null) {
            if (text != null) message = text
            visible.value?.refresh()
        }
    }
}
