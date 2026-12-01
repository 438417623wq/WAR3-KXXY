"""Build append-only-cohort review report; never select an old PASS over a newer FAIL."""
import argparse,json,csv,collections
from pathlib import Path
from jsonl_evidence import read_records
p=argparse.ArgumentParser();p.add_argument('--matrix',required=True);p.add_argument('--cohort',action='append',default=[],help='name=results.jsonl');p.add_argument('--output',required=True);a=p.parse_args()
base=list(csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig')));maps={r['path']:r for r in base};cohorts=[];evidence=collections.defaultdict(list)
for spec in a.cohort:
 name,path=spec.split('=',1);file=Path(path);rows=[]
 if file.exists():
  for r in read_records(file):
   if r['map']not in maps or r['sha256']!=maps[r['map']]['sha256']:raise SystemExit('Unknown/hash-mismatched map in '+name)
   rows.append(r);evidence[r['map']].append({'cohort':name,'build_id':r.get('build_id','UNRECORDED'),'status':r['status'],'runtime_300_ticks':r['runtime_300_ticks'],'mode':r['mode']})
 cohorts.append({'name':name,'file':str(file),'completed':len(rows),'statuses':dict(collections.Counter(r['status']for r in rows)),'builds':dict(collections.Counter(r.get('build_id','UNRECORDED')for r in rows))})
output=Path(a.output);output.mkdir(parents=True,exist_ok=True)
with(output/'map-evidence.csv').open('w',newline='',encoding='utf-8-sig')as f:
 writer=csv.DictWriter(f,fieldnames=['map','sha256','category','evidence_count','cohort_outcomes_json']);writer.writeheader()
 for name,meta in maps.items():writer.writerow({'map':name,'sha256':meta['sha256'],'category':meta['category'],'evidence_count':len(evidence[name]),'cohort_outcomes_json':json.dumps(evidence[name],ensure_ascii=False)})
summary={'inventory_maps':len(maps),'maps_with_any_recorded_run':sum(bool(evidence[n])for n in maps),'cohorts':cohorts,'note':'Each cohort/version remains separate. No mixed-version aggregate compatibility pass rate. Missing metadata is UNRECORDED, not inferred.'}
(output/'cohorts.json').write_text(json.dumps(summary,indent=2),encoding='utf8');print(json.dumps(summary))
