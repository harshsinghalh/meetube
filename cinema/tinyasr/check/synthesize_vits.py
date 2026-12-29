"""Optional internal synthetic fixture generator. Supply separately obtained test voices.
No TTS models, generated clips or third-party voice files ship with the app.
"""
import csv
import sys
from pathlib import Path
import numpy as np
from scipy.signal import resample_poly
import sherpa_onnx as sdk


def voice(path):
    root=Path(path)
    vits=sdk.OfflineTtsVitsModelConfig(model=str(next(root.glob('*.onnx'))),
        tokens=str(root/'tokens.txt'), data_dir=str(root/'espeak-ng-data'))
    config=sdk.OfflineTtsConfig(model=sdk.OfflineTtsModelConfig(vits=vits, num_threads=1))
    if not config.validate():
        raise ValueError('Missing synthetic voice assets')
    return sdk.OfflineTts(config)


dest=Path(sys.argv[2])
dest.mkdir(exist_ok=True,parents=True)
en,hi=voice(sys.argv[3]),voice(sys.argv[4])
with open(sys.argv[1],encoding='utf-8-sig') as f:
    for row in csv.DictReader(f):
        name=row['case_id']
        if not (name.startswith(('HI-', 'EN-', 'MIX-')) and name.count('-') == 1 and
                name.split('-')[1].isdigit()):
            raise ValueError(name)
        engine=hi if name.startswith('HI-') else en
        utterance=row['utterance']
        clip=engine.generate(utterance, sid=0, speed=1)
        samples=resample_poly(clip.samples,16000,clip.sample_rate)
        if len(samples)<320 or not np.all(np.isfinite(samples)):
            raise ValueError("No synthetic audio for "+name)
        # Fixed quiet margins to catch both endpoints without touching spoken samples.
        data=np.pad(samples,(3200,12800))
        path=dest/(name+'.pcm')
        tmp=path.with_suffix('.tmp')
        (np.clip(data,-1,1)*32767).astype('<i2').tofile(tmp)
        tmp.replace(path)
        print(name,len(data),flush=True)
