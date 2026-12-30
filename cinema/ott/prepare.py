"""Extract only the public Android source and binaries at a reviewed upstream revision."""
from pathlib import Path
import argparse
import re
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1] / "build"
PIN = "21057f853bbbb8066ae6097751d5c221523ddc63"  # Euthopiar v1.9.9
UPSTREAM = "https://github.com/TheARCreactorGUY/Euthopiar.git"


def change(path, old, new, count=1):
    text = path.read_text()
    if text.count(old) != count:
        raise ValueError(f"Review upstream adapter for {path.name}: {old}")
    path.write_text(text.replace(old, new))


def adapt(root):
    from effects import install
    app = root / "app/src/main"
    code = app / "java/com/euthopiar"
    # Scope upstream resources. In particular, never replace the host launcher or app_name.
    for folder in (app / "res").glob("mipmap*"):
        shutil.rmtree(folder)
    shutil.rmtree(app / "res/xml")
    for path in (app / "res").glob("*/*"):
        kind = path.parent.name.split("-")[0]
        if path.suffix == ".xml":
            data = re.sub(r'(<(?:string|plurals|color) name=")', r'\1myott_', path.read_text())
            data = re.sub(r'@(string|plurals|color|drawable|font)/', r'@\1/myott_', data)
            path.write_text(data)
        if kind in ("drawable", "font"):
            path.rename(path.with_name("myott_" + path.name))
    for path in code.rglob("*.kt"):
        data = path.read_text()
        scoped = re.sub(r'(?<![\w.])((?:com\.euthopiar\.)?R\.(?:drawable|font|color|plurals|string)\.)',
                        r'\1myott_', data)
        if scoped != data:
            path.write_text(scoped)

    change(code / "EuthopiarApp.kt", "    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)", """
    fun startInHost(host: android.app.Application) {
        attachBaseContext(host)
        coil3.SingletonImageLoader.setSafe(this)
        onCreate()
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)""")
    change(code / "EuthopiarApp.kt", "com.euthopiar.data.telemetry.AppCrashReporter.install(this)",
           "// No process-wide third-party crash reporter in the embedded build.")
    change(code / "EuthopiarApp.kt", "val crashEnabled = PreferencesRepository.getInstance(this@EuthopiarApp).crashReportingEnabled.first()",
           "val crashEnabled = false")
    # Only MeeTube's own signed updates can replace these libraries.
    updates = code / "data/update/AppUpdateManager.kt"
    data = updates.read_text()
    updates.write_text(data[:data.index("    fun getCurrentVersionName")] + """
    fun getCurrentVersionName() = "1.9.9"
    suspend fun checkForUpdates(forceManual: Boolean = false) {
        if (forceManual) _updateState.value = UpdateCheckState.Error("My OTT updates with MeeTube Lighting.")
    }
    fun downloadAndInstallUpdate(release: ReleaseInfo) = Unit
    fun triggerInstallApk(apkFile: File, fallbackUrl: String) = Unit

""" + data[data.index("    fun openInBrowser"):])
    change(code / "data/icons/AppIconManager.kt",
           "fun applyAppIcon(context: Context, requestedId: String): Boolean {",
           """fun applyAppIcon(context: Context, requestedId: String): Boolean {
        if (context.packageName != "com.euthopiar") return false""")
    change(code / "data/cache/AppCacheManager.kt", 'DIR_UPDATES = "updates"', 'DIR_UPDATES = "myott_updates"')
    storage = code / "ui/settings/pages/StorageSettingsPage.kt"
    data = storage.read_text()
    storage.write_text(data[:data.index("private fun restartApp(")] + """private fun restartApp(context: android.content.Context) {
    context.startActivity(Intent(context, com.euthopiar.MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
}
""")
    # Media3 1.10 names the former default mono and stereo matrix factory explicitly.
    change(code / "ui/player/PlayerViewModel.kt", "ChannelMixingMatrix.create(",
           "ChannelMixingMatrix.createForConstantGain(", 2)
    onboarding = code / "ui/onboarding/OnboardingScreen.kt"
    change(onboarding, "            OnboardingGoogleSignInButton(\n", "            if (com.euthopiar.core.BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()) OnboardingGoogleSignInButton(\n", 2)
    poster = code / "ui/onboarding/OnboardingPosterMarquee.kt"
    change(poster, "import androidx.compose.foundation.layout.Row",
           "import androidx.compose.foundation.layout.Row\nimport androidx.compose.foundation.layout.padding")
    change(poster, "        if (item.posterUrl.isNotBlank()) {", """
        // Remains readable during offline starts. The network image covers this layer.
        val hue = (item.title.hashCode() and 0x7fffffff) % 360
        Column(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
                Color.hsl(hue.toFloat(), 0.49f, 0.41f),
                Color.hsl(((hue + 40) % 360).toFloat(), 0.52f, 0.12f)
            ))).padding(10.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            androidx.compose.material3.Text(item.title, maxLines = 3, color = Color.White,
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            androidx.compose.material3.Text(item.year, color = Color.White.copy(alpha = 0.68f),
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        }
        if (item.posterUrl.isNotBlank()) {""")
    main = code / "MainActivity.kt"
    change(main, "    override fun onCreate(savedInstanceState: Bundle?) {", """
    val myOttTools = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        HostHooks.styles.accept(this, it.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {""")
    change(main, "        super.onCreate(savedInstanceState)", """        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) HostHooks.styles.accept(this, intent)""")
    change(main, "        super.onNewIntent(intent)", """        super.onNewIntent(intent)
        HostHooks.styles.accept(this, intent)""")
    settings = code / "ui/settings/SettingsRootScreen.kt"
    change(settings, "title = stringResource(SettingsPage.Updates.titleRes)", 'title = "My OTT"')
    change(settings, "subtitle = stringResource(SettingsPage.Updates.subtitleRes)",
           'subtitle = "Side lighting, Sakuga, local videos & companion updates"')
    change(settings, "onClick = { onNavigateToPage(SettingsPage.Updates.route) }", """onClick = {
                                val tools = android.content.Intent().setClassName(context, "com.newtube.mobile.ott.MyOttActivity")
                                val host = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                                    .filterIsInstance<com.euthopiar.MainActivity>().firstOrNull()
                                if (host != null) host.myOttTools.launch(tools) else context.startActivity(tools)
                            }""")
    change(code / "ui/player/PlayerScreen.kt", "                        this.player = exoPlayer",
           """                        this.player = exoPlayer
                        com.euthopiar.HostHooks.video.accept(this)""")


    install(code, change)
    import studio
    studio.install(code, change)
    import pins
    pins.install(code, change)
    import streaming
    streaming.install(code, root / "core/src/main/java/com/euthopiar/core", change)

def prepare(repo):
    ROOT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
        if not repo:
            repo = Path(tmp) / "public"
            subprocess.run(["git", "init", "-q", repo], check=True)
            subprocess.run(["git", "-C", repo, "fetch", "--depth=1", UPSTREAM, PIN], check=True)
        out = Path(tmp) / "extracted"
        out.mkdir()
        with subprocess.Popen(["git", "-C", repo, "archive", PIN, "core/libs", "core/src/main",
                               "app/src/main/java", "app/src/main/res", "app/src/main/assets"],
                              stdout=subprocess.PIPE) as git:
            subprocess.run(["tar", "-xf", "-", "-C", out], stdin=git.stdout, check=True)
            if git.wait():
                raise RuntimeError("Missing pinned commit")
        adapt(out)
        (out / "revision").write_text(PIN + "\n")
        target = ROOT / "euthopiar"
        if target.exists():
            target.rename(Path(tmp) / "previous")
        out.rename(target)
        print("Prepared public Euthopiar", PIN)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, help="existing local upstream git repository")
    prepare(parser.parse_args().repo)
