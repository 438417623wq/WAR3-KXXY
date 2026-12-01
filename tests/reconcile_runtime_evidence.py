"""Recover unique durable evidence, preserve journal duplicates and expose conflicts."""
import argparse,json,csv,collections,hashlib
from pathlib import Path
from jsonl_evidence import read_records
p=argparse.ArgumentParser();p.add_argument('--directory',required=True);p.add_argument('--matrix',required=True);p.add_argument('--output',required=True);a=p.parse_args()
root=Path(a.directory);out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
inventory={r['path']:r for r in csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig'))}
journal=read_records(root/'results.jsonl');byname=collections.defaultdict(list)
for row in journal:
 if row['map']not in inventory or row['sha256']!=inventory[row['map']]['sha256']:raise ValueError('Unexpected map/hash in journal')
 byname[row['map']].append(row)
canonical=[];issues=[]
for file in sorted(root.glob('*/result.json')):
 row=json.loads(file.read_text(encoding='utf8'));name=row['map'];token=hashlib.sha256(name.encode()).hexdigest()[:20]
 if file.parent.name!=token or name not in inventory or row['sha256']!=inventory[name]['sha256']:raise ValueError('Bad durable result '+str(file))
 records=byname.get(name,[]);signatures={(x['status'],x.get('runtime_300_ticks'),x.get('build_id','UNRECORDED'))for x in records}
 issue=None
 if len(records)>1 or row not in records:
  issue={'map':name,'journal_records':len(records),'different_outcomes_or_builds':len(signatures)>1,'journal_outcomes':[{'status':x['status'],'runtime_300_ticks':x.get('runtime_300_ticks'),'build_id':x.get('build_id','UNRECORDED')}for x in records],'durable_status':row['status'],'durable_build_id':row.get('build_id','UNRECORDED'),'evidence_warning':'Directory log/screenshot may have been overwritten by concurrent runner. Rerun in a fresh directory for acceptance.'}
  issues.append(issue)
 if issue:row=dict(row,evidence_integrity='CONCURRENT_WRITE_REVIEW_REQUIRED')
 else:row=dict(row,evidence_integrity='NO_DUPLICATE_OBSERVED')
 canonical.append(row)
seen={x['map']for x in canonical};missing_journal=[name for name in byname if name not in seen]
with(out/'durable-results.jsonl').open('w',encoding='utf8')as f:
 for row in canonical:f.write(json.dumps(row,ensure_ascii=False)+'\n')
report={'journal_rows':len(journal),'unique_journal_maps':len(byname),'durable_maps':len(canonical),'durable_statuses':dict(collections.Counter(x['status']for x in canonical)),'review_required_maps':len(issues),'issues':issues,'journal_without_result':missing_journal,'pending':len(inventory)-len(seen),'note':'Recovery snapshot only. Duplicate evidence not silently certified; original journal unchanged. Directory outcome is not a substitute for conflicting overwritten logs.'}
(out/'integrity-report.json').write_text(json.dumps(report,indent=2,ensure_ascii=False),encoding='utf8')
fields=list(next(iter(inventory.values())).keys())
for label,names in [('pending',set(inventory)-seen),('integrity-retry',{x['map']for x in issues})]:
 with(out/(label+'.csv')).open('w',newline='',encoding='utf-8-sig')as f:
  w=csv.DictWriter(f,fieldnames=fields);w.writeheader();w.writerows(inventory[n]for n in sorted(names,key=str.lower))
print(json.dumps({k:v for k,v in report.items()if k not in ('issues','journal_without_result')}))
