import argparse,csv,json,collections
from pathlib import Path
from jsonl_evidence import read_records
from runtime_failure_signatures import classify_record
p=argparse.ArgumentParser();p.add_argument('--matrix',required=True);p.add_argument('--directory',required=True);p.add_argument('--output',required=True);a=p.parse_args()
root=Path(a.directory);out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
metadata=list(csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig')));inventory={r['path']:r for r in metadata}
rows=read_records(root/'results.jsonl');results=[];seen=set()
import hashlib
for record in rows:
 name=record['map']
 if name not in inventory or record['sha256']!=inventory[name]['sha256']:raise ValueError('Unknown/hash mismatch: '+name)
 if name in seen:raise ValueError('Duplicate result requires cohort review: '+name)
 seen.add(name);run=root/hashlib.sha256(name.encode()).hexdigest()[:20];text=''
 if not record.get('runtime_300_ticks'):
  log=run/'runtime.log'
  if log.exists():
   # Need only the tail for the last uncaught exception; avoid retaining huge warnings.
   with log.open('rb')as stream:stream.seek(0,2);stream.seek(max(0,stream.tell()-262144));text=stream.read().decode('utf8','replace')
 classified=classify_record(record,text)
 results.append({'map':name,'map_sha256':record['sha256'],'build_id':record.get('build_id','UNRECORDED'),'status':record['status'],'classification':classified,'evidence':str(run.resolve())})
summary={'inventory':len(inventory),'completed':len(rows),'pending':len(inventory)-len(seen),'outcomes':dict(collections.Counter(r['classification']['outcome']for r in results)),'fatal_signatures':dict(collections.Counter(s for r in results for s in r['classification']['observed_signatures'])),'build_ids':dict(collections.Counter(r['build_id']for r in results)),'note':'Snapshot of one result cohort; no mixed-version compatibility rate. Fatal signatures are observed symptoms, not unsupported-map decisions. Runtime milestone does not imply zero warnings or visual/audio/combat correctness.'}
(out/'classified-results.json').write_text(json.dumps(results,indent=2,ensure_ascii=False),encoding='utf8');(out/'summary.json').write_text(json.dumps(summary,indent=2),encoding='utf8')
with(out/'pending-maps.csv').open('w',newline='',encoding='utf-8-sig')as f:
 w=csv.DictWriter(f,fieldnames=metadata[0].keys());w.writeheader();w.writerows(r for r in metadata if r['path']not in seen)
print(json.dumps(summary))
