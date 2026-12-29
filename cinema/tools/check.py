"""Check integration points after merging an upstream revision. Run from the repository root."""
from pathlib import Path
import xml.etree.ElementTree as xml
import subprocess

def require(condition, msg):
    if not condition:
        raise SystemExit(msg)

def contains(path, *needles):
    source = Path(path).read_text()
    for needle in needles:
        require(needle in source, f'{path}: missing {needle}')

def guard(base):
    # Compose bridges share a few host classes outside cinema/. Require review
    # before replacing animation, artwork or touch-handling integration code.
    screen = 'mobile/src/stmobile/java/com/newtube/mobile/ui/'
    for directory in ('cinema/', '.github/workflows/', screen+'hable/', screen+'playback/MiniPlayerBridge.java',
                      screen+'vision/', screen+'common/Prism.java', screen+'designsystem/',
                      screen+'common/GlassView.java', screen+'search/GlowEditText.java',
                      'mobile/src/stmobile/java/com/newtube/mobile/player/HomePreviewPlayer.java',
                      'mobile/src/stmobile/java/com/newtube/mobile/player/ShortsPeekPlayer.java',
                      'mobile/src/main/res/xml/backup_rules.xml', 'mobile/src/main/res/xml/data_extraction_rules.xml',
                      'meetube-windows/src/components/layout/Universe*.tsx', 'meetube-windows/src/components/layout/universe*.ts',
                      'meetube-windows/src/components/layout/Hable.tsx', 'meetube-windows/src/components/layout/hable.css',
                      screen+'meetune/Joi*.java', screen+'meetune/Aether*.java', screen+'meetune/MeeTuneActivity.java', screen+'meetune/MeeTuneMiniPill.java',
                      screen+'meetune/MeeTune.java', screen+'meetune/MeeTuneSettings.java',
                      screen+'playback/MobilePlaybackActivity.java', screen+'playback/LockPanel.java',
                      screen+'playback/Joi*.java', screen+'common/HomeEffect.java',
                      screen+'common/GlowProgressBar.java', screen+'common/HighRefresh.java',
                      screen+'search/SiriGlow.java', screen+'playback/MeeTunePlayerSkin.java'):
        changed = subprocess.check_output(['git','diff','--name-only',base,'--',directory],text=True)
        require(not changed, f'Upstream changes protected files. Review manually.\n{changed}')

ui = Path('mobile/src/stmobile/java/com/newtube/mobile')
contains('mobile/build.gradle', 'apply from: rootProject.file("cinema/cinema.gradle")')
contains('cinema/cinema.gradle','io.github.harshsinghalh.meetube', 'cinema/release.properties')
contains(ui/'ui/playback/MobilePlaybackActivity.java','LightStrip.attach(', 'mCinemaStrip.close()',
         'GlassControls.style(', 'SakugaLayer.open(', 'SakugaLayer.close(', 'SakugaMotion.seek(')
contains(ui/'ui/settings/SettingsPages.java','CinemaPage.build(context)', 'CinemaPage.TITLE')
contains(ui/'ui/common/Haptics.java','SakugaMotion.tap(')
contains(ui/'update/AppUpdates.java', 'CinemaUpdate.trusted(', 'R.array.update_urls')
contains('mobile/src/stmobile/AndroidManifest.xml','com.newtube.mobile.cinema.CinemaPreview')
feeds = xml.parse('cinema/src/main/res/values/cinema.xml').findall("string-array[@name='update_urls']/item")
require([f.text for f in feeds] == ['https://github.com/harshsinghalh/meetube/releases/latest/download/cinema.json'],
        'Unexpected update channel')
import sys
if len(sys.argv) > 1:
    guard(sys.argv[1])
print('Cinema connections and update channel checked.')

# The three app areas keep different entry points, private state and update identities.
ott = Path('cinema/src/main/java/com/newtube/mobile/ott')
contains(ott/'Euthopiar.java', 'ID = "com.euthopiar"', 'PROJECT = "TheARCreactorGUY/Euthopiar"',
         'c6f1c6d87dad2f044c286d4c4e54a62268964838507ce4e20cf46eb75df1d376',
         'trusted(candidate)', 'code(candidate) > code(current)', 'systemInstaller(')
contains(ott/'OttStore.java', 'getSharedPreferences("myott_style"', 'getSharedPreferences("myott_library"')
contains(ott/'OttPlayer.java', 'LightStrip.attach(', 'lights.close()', 'SakugaLayer.open(', 'SakugaLayer.close(')
contains(ui/'ui/meetune/JoiDock.java', 'new JoiSwitcher(')
contains(ui/'ui/playback/MeeTunePlayerSkin.java', 'new JoiStage(', 'new JoiDeck(', 'new JoiPlaybackCheck(')
contains(ui/'ui/browse/GreetingOverlay.java','MyOttActivity.open(')
contains(ui/'ui/settings/SettingsPages.java','MyOttActivity.open(', 'MeeTune.open(')
contains('cinema/cinema.gradle', "applicationIdSuffix '.lighting'", "'IN_APP_UPDATES', 'false'")
manifest = xml.parse('mobile/src/stmobile/AndroidManifest.xml')
android = '{http://schemas.android.com/apk/res/android}'
activities = {a.get(android+'name'): a for a in manifest.findall('application/activity')}
for name, exported in [('ott.MyOttActivity','false'),('ott.OttPlayer','false'),('ott.StreamReceiver','true'),
                       ('ui.meetune.MeeTuneActivity','false')]:
    component = activities.get('com.newtube.mobile.' + name)
    require(component is not None and component.get(android+'exported') == exported, f'Check visibility of {name}')
receiver = activities['com.newtube.mobile.ott.StreamReceiver']
schemes = {d.get(android+'scheme') for d in receiver.findall('intent-filter/data') if d.get(android+'scheme')}
require(schemes == {'https','http'}, 'Review My OTT external stream schemes')
require('com.euthopiar' in {p.get(android+'name') for p in manifest.findall('queries/package')},'Euthopiar visibility lost')
for src in ott.glob('*.java'):
    source = src.read_text()
    for forbidden in ['MeeTune.prefs(', 'Cinema.prefs(', 'DexClassLoader', 'setComponentEnabledSetting(']:
        require(forbidden not in source, f'Review possible cross-feature changes in {src}')
print('My OTT, MeeTune and Lighting connections checked.')

# The host and public app must have different startup paths. No upstream launcher,
# exported activity, provider, or second APK installer may be merged into the host.
contains('settings.gradle', "include ':ottApp', ':ottCore'", "containsKey('embeddedOtt')")
contains('build.gradle', 'compose-compiler-gradle-plugin', 'symbol-processing-gradle-plugin')
contains('cinema/cinema.gradle', "stmobileImplementation project(':ottApp')", "hasProperty('embeddedOtt')")
contains(ui/'MobileMainApplication.java', 'inProcess(":myott")', 'setDataDirectorySuffix("myott")')
contains(ott/'MyOttActivity.java', 'setClassName(context,"com.euthopiar.MainActivity")')
contains('cinema/ott/host/com/newtube/mobile/ott/EmbeddedOtt.java', 'runtime.startInHost(app)',
         'LightStrip.attach(', 'SakugaLayer.close(', 'player.removeListener(this)')
contains('cinema/ott/prepare.py', '21057f853bbbb8066ae6097751d5c221523ddc63', 'My OTT updates with MeeTube Lighting.')
embedded = xml.parse('cinema/ott/app/src/main/AndroidManifest.xml').find('application')
require(not embedded.attrib, 'Embedded app must not override host Application or theme')
expected = {'com.euthopiar.HableCueSettings','com.euthopiar.StudioActivity', 'com.euthopiar.MainActivity', 'com.euthopiar.download.EuthopiarDownloadService',
            'com.euthopiar.download.EuthopiarDownloadJobService'}
provider = embedded.findall('provider')
require(len(provider)==1 and provider[0].get(android+'name')=='com.newtube.mobile.ott.OttStyleProvider'
        and provider[0].get(android+'authorities')=='${applicationId}.myott.styles'
        and all(provider[0].get(android+k)=='false' for k in ('exported','grantUriPermissions'))
        and provider[0].get(android+'process') is None and not list(provider[0]),
        'Review the My OTT settings bridge')
contains('cinema/ott/host/com/newtube/mobile/ott/OttStyleProvider.java', 'Binder.getCallingUid() != Process.myUid()',
         'StudioCatalog.filter(data)', 'new OttStore(getContext()).settings')
contains('cinema/ott/prepare.py','studio.install(')
contains(ui/'ui/meetune/JoiPortrait.java', 'FLAG_SECURE', 'PixelCopy.request(', 'token!=generation')
require({item.get(android+'name') for item in embedded if item.tag != 'provider'} == expected, 'Review My OTT component changes')
for item in embedded:
    if item.tag == 'provider': continue
    require(item.get(android+'process') == ':myott' and item.get(android+'exported') == 'false',
            'My OTT component is no longer process-scoped and private')
    require(item.tag in ('activity','service') and not item.findall('.//data'),
            'Review possible My OTT intent collisions')
print('Embedded source, process boundaries and playback wiring checked.')
contains('cinema/aether/prepare.py', '5294b7e55a9c2df32bde2f5a671a8cff11730401',
         'val release = false', 'lightingEnvironment(application)', 'app/"MainActivity.kt").unlink()')
contains('cinema/aether/LightingPane.kt', 'ComposeView(activity)', 'AetherRoot(container', 'playback.inherit(')
contains('cinema/aether/PlaybackHost.inc', 'old.removeListener(hostListener)', 'fun pauseForLighting()')
contains(ui/'ui/meetune/MeeTuneSettings.java','"Joi editor"', '"Use AETHER"')
contains('cinema/cinema.gradle', "hasProperty('embeddedAether')", 'minSdk = 29')
contains(ui/'ui/meetune/MeeTuneActivity.java','new JoiEditor(', 'mJoiDock.select(')
contains(ui/'ui/playback/MobilePlaybackActivity.java','mLockPanel.up()', 'LockPanel.TIMEOUT_MS')
contains(ott/'LightingRelease.java', 'Euthopiar.matches(candidate,PACKAGE,SIGNER)', 'code > Euthopiar.code(installed)')
require(activities['com.newtube.mobile.ott.UpdateActivity'].get(android+'exported')=='false', 'Exported host updater')
print('AETHER, Joi and shared update protections checked.')

contains(ui/'MobileMainApplication.java', 'Hable.install(this)')
contains(ui/'ui/settings/SettingsPages.java', 'HableSettings.open')
contains(ui/'ui/playback/MobilePlaybackActivity.java', 'Hable.lockChanged(this)', 'hableCommand(')
contains(ui/'ui/meetune/MeeTuneActivity.java', 'hableCommand(')
contains(ui/'ui/hable/HablePanel.java','createOnDeviceSpeechRecognizer', 'if(!confirmed)', 'cancelTurn();')
contains('cinema/ott/host/com/newtube/mobile/ott/EmbeddedOtt.java', 'HableOtt::command')
require(activities['com.newtube.mobile.ui.hable.HableSettings'].get(android+'exported')=='false',
        'Hable settings must stay private')
require(activities['com.newtube.mobile.ui.hable.HableEntry'].get(android+'exported')=='false',
        'Hable notification actions must stay private')
listener=next((s for s in manifest.findall('application/service')
               if s.get(android+'name')=='com.newtube.mobile.ui.hable.HableService'), None)
require(listener is not None and listener.get(android+'exported')=='false'
        and listener.get(android+'foregroundServiceType')=='microphone'
        and listener.get(android+'stopWithTask')=='true' and not list(listener),
        'Review the private microphone service lifecycle')
contains(ui/'ui/hable/HableService.java','START_NOT_STICKY', 'ACTION_SCREEN_OFF', 'STOP_FOREGROUND_REMOVE')
contains(ui/'ui/hable/HomeLens.java','SpeechRecognizer.createOnDeviceSpeechRecognizer',
         'FLAG_NOT_TOUCHABLE', 'Settings.canDrawOverlays')
contains(ott/'OttPlayer.java', 'Hable.shortcut(this)', 'hableSession()')
contains('cinema/ott/host/com/newtube/mobile/ott/EmbeddedOtt.java', 'Hable::shortcut')
contains('cinema/cinema.gradle', "stmobileImplementation project(':joyride')")
contains(ui/'ui/hable/Hable.java', 'JoyrideAccess.open(a)', 'JoyrideAccess.sharing(a)')
contains(ui/'ui/hable/JoyrideAccess.java', 'sdk<33', 'inc.fun.joyride.MainActivity')
contains('settings.gradle', "include ':joyride'")
print('Hable command, player and privacy integration checked.')
require(activities['com.newtube.mobile.ui.vision.VisionStudio'].get(android+'exported')=='false','MeeVision must stay private')
contains(ui/'ui/hable/Hable.java','TwoFingerTap','Prism.touch')
contains(ui/'ui/vision/Vision.java','PixelCopy.request','setVideoEffects','drmInitData','COLOR_SPACE_BT2020')
contains(ui/'ui/playback/MobilePlaybackActivity.java','Vision.bind','Vision.end')
contains('cinema/ott/host/com/newtube/mobile/ott/EmbeddedOtt.java','Vision.bind(view)','Vision::toggle')
contains(ui/'player/HomePreviewPlayer.java','Vision.bindRaw')
contains(ui/'player/ShortsPeekPlayer.java','Vision.bind')
contains(ui/'ui/meetune/MeeTuneSettings.java','Vision.open','HableSettings.open')
for name in ('ui/meetune/JoiArtwork','ui/meetune/JoiStripLoop','ui/playback/MeeTunePlayerSkin'):
    contains(ui/(name+'.java'),'Vision.bind')
for name in ('ui/meetune/MeeTuneActivity','ui/meetune/JoiDock','ui/browse/MobileBrowseActivity'):
    contains(ui/(name+'.java'),'Prism.attach')
print('MeeVision media boundaries and private editor checked.')
