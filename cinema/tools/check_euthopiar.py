"""Verify Android compatibility of the official companion release, without executing it."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

PROJECT = 'TheARCreactorGUY/Euthopiar'
TOOLS = Path(os.environ['ANDROID_HOME']) / 'build-tools' / '36.0.0'
MAX = 160 * 1024 * 1024

def require(condition, message):
    if not condition:
        raise SystemExit(message)

def output(*args):
    return subprocess.check_output(args, text=True, timeout=60)

def inspect(apk):
    require(0 < apk.stat().st_size <= MAX, 'Unexpected APK size')
    config = Path('cinema/src/main/java/com/newtube/mobile/ott/Euthopiar.java').read_text()
    signer = re.search(r'SIGNER = "([0-9a-f]{64})"', config).group(1)
    signing = output(TOOLS/'apksigner', 'verify', '--print-certs', apk)
    actual = re.findall(r'^Signer #\d+ certificate SHA-256 digest: (\w+)$', signing, re.M)
    require(actual == [signer], 'Signing certificate changed. Review the publisher and Android update path.')
    meta = output(TOOLS/'aapt', 'dump', 'badging', apk)
    info = re.search(r"package: name='com\.euthopiar' versionCode='(\d+)' versionName='([\d.]+)'", meta)
    require(info and int(info[1]) >= 27, 'Unexpected package or version rollback')
    require(apk.name == f'Euthopiar-v{info[2]}.apk', 'Unexpected release name')
    require("sdkVersion:'26'" in meta, 'Minimum Android version changed. Review installation guidance.')
    manifest = output(TOOLS/'aapt','dump','xmltree',apk,'AndroidManifest.xml')
    require('android.intent.action.MAIN' in manifest and 'android.intent.category.LAUNCHER' in manifest,
            'Android launcher missing')
    print(f'Checked com.euthopiar v{info[2]} (code {info[1]}), SDK, launcher and signer.')

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('apk', type=Path, nargs='?', help='Existing release APK. Omit to check the latest release.')
    args = parser.parse_args()
    if args.apk:
        inspect(args.apk)
        return
    meta = json.loads(output('gh','api',f'repos/{PROJECT}/releases/latest'))
    tag = meta['tag_name']
    require(re.fullmatch(r'v[0-9]{1,5}(\.[0-9]{1,5}){1,3}', tag)
            and not meta['prerelease'] and not meta['draft'], 'Unexpected release channel')
    name = f'Euthopiar-{tag}.apk'
    url = f'https://github.com/{PROJECT}/releases/download/{tag}/{name}'
    asset = next((a for a in meta['assets'] if a['browser_download_url'] == url), None)
    require(asset and 0 < asset['size'] <= MAX,'Expected compatible APK asset')
    with tempfile.TemporaryDirectory() as folder:
        apk = Path(folder)/name
        subprocess.run(['curl','--proto','=https','--proto-redir','=https','--max-filesize',str(MAX),
                        '--max-time','120','-fsSL',url,'-o',apk],check=True)
        require(apk.stat().st_size == asset['size'],'Download was incomplete')
        inspect(apk)

if __name__ == '__main__':
    main()
