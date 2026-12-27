#!/usr/bin/env bash
# Run from the repository root with JDK 21 and FFmpeg with libflite.
set -eu
H="$PWD/mobile/src/stmobile/java/com/newtube/mobile/ui/hable"
D="${1:?Supply an empty output directory}"
mkdir -p "$D"
javac -d "$D" "$H/WakePhrase.java" "$H/Segmenter.java" cinema/tools/hable-check/WakeCheck.java
cd "$D"
python3 - <<'PY'
import subprocess
for v in ['slt','rms','awb','kal']:
 for i,text in enumerate(['hay bull']*6+['table','cable','a bowl','hello','stop now','do not listen','open','play','hey there','cancel','able','hey bill','hello there','stable','label','fable','hey boo','apple','hubble','hey google','maple','heavy','hey ball','enable','pebble','stay still']):
    rate=[1,.93,1.07,.88,1.12,1.023][i] if i<6 else 1
    subprocess.run(['ffmpeg','-loglevel','error','-y','-threads','1','-f','lavfi','-i',f'flite=text={text}:voice={v}','-af',f'atempo={rate}','-ar','16000','-f','s16le',v+str(i)+'.pcm'],check=True)
PY
java com.newtube.mobile.ui.hable.WakeCheck slt rms awb kal
