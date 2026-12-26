"""Vendor the MIT Sakuga engine as a local classic script for Android System WebView."""
from pathlib import Path
import re, subprocess, sys

source = Path(sys.argv[1])
revision = 'fcb5255a6a961cffdfdeade15ac028c17c2c566d'
if subprocess.check_output(['git','rev-parse','HEAD'], cwd=source, text=True).strip() != revision:
    raise SystemExit('Review the motion presets and translations before upgrading Sakuga')
target = Path(__file__).resolve().parents[1] / 'src/main/assets/sakuga'
script = (source / 'dist/sakuga.core.js').read_text()
body, exports = script.rsplit('export{', 1)
bindings = ','.join(':'.join(reversed(pair.split(' as '))) for pair in exports.split('}')[0].split(','))
words = {
    'ドン!': 'BOOM!', 'ハッ': 'AHA!', 'ずーん': 'GLOOM', 'パッ': 'POOF',
    'ピシャッ': 'ZAP!', 'ぱあぁ': 'GLOW', 'ブルブル': 'BRRR', 'ピキッ': 'CRACK!',
    'ダンッ': 'THUD!', 'ゴゴゴ': 'RUMBLE', 'ジャーン!': 'TA-DA!', 'パンッ!': 'POP!',
    'メラメラ': 'BLAZE', 'ホカホカ': 'TOASTY', 'カチーン': 'CLINK!',
    'ダッ': 'DASH!', 'ヒュオッ': 'WHOOSH!',
}
for ja, en in words.items():
    # Replace complete lettering literals only. Preserve voice, timing and original sound logic.
    before = '"' + ja.encode('unicode_escape').decode().upper().replace('\\U','\\u') + '"'
    assert before in body, (ja, before)
    body = body.replace(before, '"' + en + '"')
# The stock Android 10 WebView (Chromium 74) cannot even parse optional chaining.
# Compile at import time so building and playing the app never require Node or a network.
classic = ('/*! Sakuga UI ' + revision + ', MIT. See LICENSE.txt */\n'
    + 'window.Sakuga=(()=>{' + body + 'return {' + bindings + '}})();\n')
compiled = subprocess.run(
    ['npx', '--yes', 'esbuild@0.25.12', '--target=es2018,chrome70', '--format=iife', '--minify', '--legal-comments=inline'],
    input=classic, text=True, check=True, stdout=subprocess.PIPE)
(target / 'core.js').write_text(compiled.stdout)
(target / 'LICENSE.txt').write_bytes((source / 'LICENSE').read_bytes())
