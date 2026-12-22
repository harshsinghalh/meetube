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
