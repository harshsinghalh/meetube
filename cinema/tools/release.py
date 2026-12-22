"""Validate Cinema release inputs, generate the update manifest and refresh the README."""
from pathlib import Path
import argparse
import hashlib
import json
import re
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]
CINEMA = ROOT / 'cinema'
REPO = 'harshsinghalh/meetube'
PACKAGE = 'io.github.harshsinghalh.meetube'
CONFIG = dict(line.split('=', 1) for line in (CINEMA / 'release.properties').read_text().splitlines() if line)
VERSION = CONFIG['version']
CODE = int(CONFIG['code'])
TAG = 'cinema-v' + VERSION

def check(condition, reason):
    if not condition:
        raise SystemExit(reason)

def notes():
    check(re.fullmatch(r'[1-9]\d?\.\d{1,2}\.\d{1,2}',VERSION), 'Use major.minor.patch')
    a,b,c = map(int,VERSION.split('.'))
    check(CODE == a * 10000 + b * 100 + c, 'Wrong Cinema version code')
    releases = (CINEMA / 'CHANGES.md').read_text().split('\n## ')[1:]
    check(releases and releases[0].splitlines()[0] == VERSION, 'Add release notes for ' + VERSION)
    lines = [line[2:] for line in releases[0].splitlines() if line.startswith('- ')]
    check(lines, 'Release notes are empty')
    return lines

def readme(write):
    file = ROOT / 'README.md'
    text = file.read_text()
    marker = '<!-- cinema-release -->'
    end = '<!-- /cinema-release -->'
    check(text.count(marker) == text.count(end) == 1, 'README release markers missing')
    release = (marker + '\n' + f'**[Cinema {VERSION}](https://github.com/{REPO}/releases/tag/{TAG})**'
               + ' · ' + notes()[0] + '\n' + end)
    updated = text[:text.index(marker)] + release + text[text.index(end) + len(end):]
    if write:
        file.write_text(updated)
    else:
        check(text == updated, 'Refresh README with python3 cinema/tools/release.py --refresh')

def package(apk,tag):
    check(tag == TAG, 'Tag and Cinema version differ')
    check(apk.name == f'MeeTube-Cinema-{VERSION}.apk', 'Unexpected APK name')
    details = subprocess.check_output(['aapt','dump','badging',apk], text=True)
    check(f"package: name='{PACKAGE}' versionCode='{CODE}' versionName='{VERSION} Cinema'" in details,
          'Wrong application, version code or version name')
    check('application-debuggable' not in details, 'Refusing a debug build')
    manifest = subprocess.check_output(['aapt','dump','xmltree',apk,'AndroidManifest.xml'],text=True)
    authorities = re.findall(r'android:authorities\(0x[0-9a-f]+\)="([^"]+)"', manifest)
    check(PACKAGE+'.update_provider' in authorities and all(s.startswith(PACKAGE+'.') for s in authorities),
          'Check app provider authorities for a collision with upstream')
    check('com.newtube.mobile.cinema.CinemaPreview' in manifest, 'Missing offline preview')
    resources = subprocess.check_output(['aapt2','dump','resources',apk],text=True)
    feed = re.search(r'array/update_urls\n(.*?)(?=\n    (?:resource |type )|\n  type |\Z)',resources,re.S)
    url = f'https://github.com/{REPO}/releases/latest/download/cinema.json'
    check(feed and re.findall(r'"([^"]*)"',feed.group(1)) == [url], 'Incorrect compiled update channel')
    with zipfile.ZipFile(apk) as bundle:
        check(bundle.testzip() is None, 'Corrupt APK entry')
        for name in ('core.js','index.html','player.js','faces.css'):
            check(bundle.read('assets/sakuga/' + name) == (CINEMA/'src/main/assets/sakuga'/name).read_bytes(),
                  'Missing or stale player effect ' + name)
    cert = subprocess.check_output(['apksigner','verify','--print-certs',apk],text=True)
    fingerprints = re.findall(r'Signer #\d+ certificate SHA-256 digest: (\w+)',cert)
    check(fingerprints == [(CINEMA / 'signer.sha256').read_text().strip()], 'Unexpected signing identity')
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    link = f'https://github.com/{REPO}/releases/download/{tag}/{apk.name}'
    manifest = {'package': {'downloadUrlList':[link], 'downloadSize':apk.stat().st_size,
                            'sha256':digest}, VERSION:{'versionCode':CODE, 'changelog':notes()}}
    (apk.parent / 'cinema.json').write_text(json.dumps(manifest,indent=2)+'\n')
    (apk.parent / 'SHA256SUMS').write_text(f'{digest}  {apk.name}\n')
    (apk.parent / 'notes.md').write_text('\n'.join('- '+s for s in notes())+'\n')

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--refresh',action='store_true')
    parser.add_argument('--apk',type=Path)
    parser.add_argument('--tag')
    args = parser.parse_args()
    readme(args.refresh)
    if args.apk:
        package(args.apk,args.tag)
    print(TAG)
