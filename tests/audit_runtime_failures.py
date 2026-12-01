"""Read completed immutable per-map records; no device or active process interaction."""
import argparse,collections,hashlib,json,re
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--directory',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.directory);rows=[]
for file in root.glob('*/result.json'):
 record=json.loads(file.read_text(encoding='utf8'));entry={k:record.get(k) for k in ('map','sha256','build_id','status','runtime_300_ticks','exit_code','process_cleanup_timeout','observed_java_alloc_peak_kib')};entry['evidence_directory']=str(file.parent.resolve())
 if not record.get('runtime_300_ticks'):
  lines=[];log=file.parent/'runtime.log'
  if log.exists():
   with log.open(encoding='utf8',errors='replace') as f:
    for line in f:
     if re.search(r'Exception in thread|FATAL EXCEPTION| E AndroidRuntime: (?:java\.|com\.)|Caused by:|OutOfMemoryError|Bad shader',line):lines.append(line.strip())
  entry['failure_excerpts']=lines[-12:];entry['classification']='NEEDS_REVIEW'
 rows.append(entry)
rows.sort(key=lambda r:r['map']);summary={'completed':len(rows),'statuses':dict(collections.Counter(r['status']for r in rows)),'failures':[r for r in rows if not r['runtime_300_ticks']],'build_ids':dict(collections.Counter(r.get('build_id')or'UNRECORDED'for r in rows)),'note':'Snapshot of completed runs. Failure excerpts are evidence, not inferred root cause.300ticks does not establish visual/audio/combat correctness.'}
Path(a.output).write_text(json.dumps(summary,indent=2,ensure_ascii=False),encoding='utf8');print(json.dumps({k:v for k,v in summary.items()if k!='failures'}))
