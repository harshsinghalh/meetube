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
    for directory in ('cinema/', '.github/workflows/'):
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
