"""Validate AND link every exported shader pair; compiler output saved per program."""
import argparse,csv,json,subprocess
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--validator',required=True);p.add_argument('--directory',required=True);a=p.parse_args()
root=Path(a.directory).resolve();tool=Path(a.validator).resolve();logs=root/'logs';logs.mkdir(exist_ok=True)
rows=list(csv.DictReader((root/'manifest.tsv').open(encoding='utf8'),delimiter='\t'));results=[]
for row in rows:
 log=logs/(row['target']+'-'+row['program']+'.log')
 with log.open('wb') as f:
  run=subprocess.run([str(tool),'-l',str(root/row['vertex']),str(root/row['fragment'])],stdout=f,stderr=subprocess.STDOUT)
 results.append({'target':row['target'],'program':row['program'],'exit_code':run.returncode,'log':str(log)})
summary={'pairs':len(results),'passed':sum(r['exit_code']==0 for r in results),'failed':sum(r['exit_code']!=0 for r in results),'results':results}
(root/'validation.json').write_text(json.dumps(summary,indent=2),encoding='utf8')
print('Shader validation:',summary['passed'],'passed,',summary['failed'],'failed')
for r in results:
 if r['exit_code']:print(r['target'],r['program'],r['log'])
raise SystemExit(1 if summary['failed'] else 0)
