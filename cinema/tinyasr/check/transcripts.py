"""Convert the synthetic event runner's TSV into one row per utterance."""
from collections import defaultdict
import csv
import json
from pathlib import Path
import sys

rows = defaultdict(dict)
stats = []
for line in Path(sys.argv[1]).read_bytes().splitlines(keepends=True):
    if not line.endswith(b'\n'):
        raise ValueError('Truncated synthetic event row')
    name, lang, samples, nanos, events = line.decode().split('\t')
    words=[]
    for batch in json.loads(events):
        for event in batch:
            if event['type']=='commit':
                words.extend(event['words'])
            elif event['type']=='replace':
                words=event['words']
            else:
                assert event['type'] in ('partial','eou')
    text=''.join(('' if w.get('join') else ' ')+w['text'] for w in words).strip()
    if lang in rows[name]:
        raise ValueError('Duplicate result')
    rows[name][lang]=text
    stats.append((name,lang,float(samples)/16000,float(nanos)/1e6,len(words)))
if '--partial' not in sys.argv:
    assert len(rows)==120 and len(stats)==160
    for name, row in rows.items():
        assert set(row) == {'EN':{'en'},'HI':{'hi'},'MIX':{'en','hi'}}[name.split('-')[0]]
with open(sys.argv[2],'w',encoding='utf-8',newline='') as f:
    out=csv.writer(f, dialect="excel-tab",lineterminator='\n')
    out.writerow(['case_id','en','hi'])
    for name, row in rows.items():
        out.writerow([name,row.get('en',''),row.get('hi','')])
with open(sys.argv[3],'w',encoding='utf-8',newline='') as f:
    out=csv.writer(f,lineterminator='\n')
    out.writerow(['case_id','language','audio_seconds','decode_ms','committed_words'])
    out.writerows(stats)
print('Synthetic utterances',len(rows),'native sessions',len(stats),'empty',sum(not s[-1] for s in stats))
