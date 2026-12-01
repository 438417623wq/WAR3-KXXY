"""Create explicit retry cohorts; previous results and evidence directories remain untouched."""
import argparse,csv,json
from pathlib import Path
from jsonl_evidence import read_records

ALLOWED={'HARNESS_ERROR','TIMEOUT','PROCESS_EXITED','EXIT_WITHOUT_300_TICKS'}
def select(matrix,records,statuses):
 lookup={row['path']:row for row in matrix}; chosen={};seen={}
 for record in records:
  path=record['map'];expected=lookup.get(path)
  if expected is None or expected['sha256']!=record.get('sha256'):raise ValueError('Unknown map or changed hash: '+path)
  # A single input cohort should contain exactly one immutable result per map.
  if path in seen:raise ValueError('Duplicate map results require explicit cohort review: '+path)
  seen[path]=record
  if record['status']in statuses:
   if record.get('runtime_300_ticks'):raise ValueError('Contradictory failure and runtime milestone: '+path)
   chosen[path]=expected
 return [chosen[path]for path in sorted(chosen,key=str.lower)]
def main():
 p=argparse.ArgumentParser();p.add_argument('--matrix',required=True);p.add_argument('--results',required=True);p.add_argument('--status',action='append',required=True,choices=sorted(ALLOWED));p.add_argument('--output',required=True);a=p.parse_args()
 matrix=list(csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig')));records=read_records(Path(a.results));rows=select(matrix,records,set(a.status));out=Path(a.output)
 if out.exists():raise SystemExit('Refusing to replace prior retry cohort: '+str(out))
 out.parent.mkdir(parents=True,exist_ok=True)
 with out.open('w',newline='',encoding='utf-8-sig')as f:
  w=csv.DictWriter(f,fieldnames=matrix[0].keys());w.writeheader();w.writerows(rows)
 manifest={'source_matrix':str(Path(a.matrix).resolve()),'source_results':str(Path(a.results).resolve()),'selected_statuses':a.status,'maps':len(rows),'map_hashes':{row['path']:row['sha256']for row in rows},'note':'Selection only, not a rerun. Use a fresh runtime output directory; preserve previous failures. Timeouts are not automatically infrastructure failures.'}
 out.with_suffix('.selection.json').write_text(json.dumps(manifest,indent=2,ensure_ascii=False),encoding='utf8');print(json.dumps({'maps':len(rows),'statuses':a.status,'output':str(out)}))
if __name__=='__main__':main()
