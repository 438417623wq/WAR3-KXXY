"""Merge evidence at explicit stage granularity; never conflate metadata pass and runtime."""
import argparse,csv,json,collections
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--matrix',required=True);p.add_argument('--desktop');p.add_argument('--desktop-runtime');p.add_argument('--android');p.add_argument('--summary',required=True);a=p.parse_args()
path=Path(a.matrix);rows=list(csv.DictReader(path.open(encoding='utf-8-sig')));lookup={r['path']:r for r in rows}
if a.desktop:
 for line in Path(a.desktop).read_text(encoding='utf8').splitlines():
  r=json.loads(line);target=lookup.get(r['map'])
  if target is None:raise SystemExit('Unknown desktop map '+r['map'])
  target['desktop_stage']='METADATA_COMPLETE' if r['metadataComplete'] else 'METADATA_FAILED:'+r['failedStage'];target['failure_class']=('DESKTOP_METADATA:'+r['failedStage']) if not r['metadataComplete'] else target['failure_class']
if a.android and Path(a.android).exists():
 for line in Path(a.android).read_text(encoding='utf8').splitlines():
  r=json.loads(line);target=lookup.get(r['map'])
  if target is None:raise SystemExit('Unknown Android map '+r['map'])
  if r.get('sha256')!=target['sha256']:raise SystemExit('Map evidence hash mismatch')
  target['android_stage']=r['status'];target['runtime_300_ticks']='ANDROID_ONLY' if r['runtime_300_ticks'] else 'NOT_PASSED';target['failure_class']=target['failure_class'] if r['runtime_300_ticks'] else 'ANDROID:'+r['status']
for row in rows:row.setdefault('desktop_runtime_stage','PENDING');row.setdefault('desktop_cleanup','NOT_CHECKED')
if a.desktop_runtime and Path(a.desktop_runtime).exists():
 for line in Path(a.desktop_runtime).read_text(encoding='utf8').splitlines():
  r=json.loads(line);target=lookup.get(r['map'])
  if target is None:raise SystemExit('Unknown desktop runtime map '+r['map'])
  if r.get('sha256')!=target['sha256']:raise SystemExit('Desktop runtime evidence hash mismatch')
  target['desktop_runtime_stage']=r['status']
  target['desktop_cleanup']='TIMEOUT' if r.get('process_cleanup_timeout') else ('EXITED_ZERO' if r['exit_code']==0 else 'EXITED_CODE_'+str(r['exit_code'])) if 'exit_code' in r else 'UNRECORDED'
for row in rows:
 android_pass=row['android_stage'] in ('RUN_300_TICKS','RUNNING_300_TICKS_OBSERVED')
 desktop_pass=row['desktop_runtime_stage']=='RUN_300_TICKS'
 row['runtime_300_ticks']='BOTH_MILESTONE' if android_pass and desktop_pass else 'ANDROID_ONLY' if android_pass else 'DESKTOP_ONLY' if desktop_pass else row['runtime_300_ticks']
with path.open('w',newline='',encoding='utf-8-sig') as f:
 w=csv.DictWriter(f,fieldnames=rows[0].keys());w.writeheader();w.writerows(rows)
summary={'maps':len(rows),'desktop_stages':dict(collections.Counter(r['desktop_stage'] for r in rows)),'android_stages':dict(collections.Counter(r['android_stage'] for r in rows)),'desktop_runtime_stages':dict(collections.Counter(r['desktop_runtime_stage'] for r in rows)),'desktop_cleanup':dict(collections.Counter(r['desktop_cleanup'] for r in rows)),'both_300_tick_milestones':sum(r['runtime_300_ticks']=='BOTH_MILESTONE' for r in rows),'note':'Separate metadata and runtime milestones; no percentage of full compatibility claimed. Desktop stages reflect the supplied metadata baseline backend; native Storm baseline and backend comparison are recorded separately.'}
Path(a.summary).write_text(json.dumps(summary,indent=2),encoding='utf8');print(json.dumps(summary))
