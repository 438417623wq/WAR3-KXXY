import csv,hashlib,json,subprocess,sys,tempfile
from pathlib import Path
with tempfile.TemporaryDirectory()as directory:
 root=Path(directory);source=root/'raw';source.mkdir();inventory=root/'matrix.csv'
 names=['Maps/A.w3x','Maps/B.w3x'];rows=[{'path':n,'sha256':n,'category':'fixture'}for n in names]
 with inventory.open('w',newline='',encoding='utf-8-sig')as f:w=csv.DictWriter(f,fieldnames=rows[0]);w.writeheader();w.writerows(rows)
 original={'map':names[0],'sha256':names[0],'status':'EXIT_WITHOUT_300_TICKS','runtime_300_ticks':False,'build_id':'old'}
 latest=dict(original,status='RUN_300_TICKS',runtime_300_ticks=True,build_id='new')
 journal='\n'.join(json.dumps(r)for r in [original,latest])+'\n';(source/'results.jsonl').write_text(journal,encoding='utf8')
 token=hashlib.sha256(names[0].encode()).hexdigest()[:20];(source/token).mkdir();(source/token/'result.json').write_text(json.dumps(latest),encoding='utf8')
 script=Path(__file__).parent/'reconcile_runtime_evidence.py';subprocess.run([sys.executable,str(script),'--directory',str(source),'--matrix',str(inventory),'--output',str(root/'audit')],check=True,stdout=subprocess.DEVNULL)
 report=json.loads((root/'audit/integrity-report.json').read_text(encoding='utf8'))
 assert report['journal_rows']==2 and report['durable_maps']==1 and report['review_required_maps']==1 and report['pending']==1
 assert report['issues'][0]['different_outcomes_or_builds']
 assert(source/'results.jsonl').read_text(encoding='utf8')==journal,'Source journal changed'
 durable=json.loads((root/'audit/durable-results.jsonl').read_text(encoding='utf8'));assert durable['evidence_integrity']=='CONCURRENT_WRITE_REVIEW_REQUIRED'
 print('PASS: conflicting records retained, durable map uniquely counted, retry/pending separated and original journal immutable')
