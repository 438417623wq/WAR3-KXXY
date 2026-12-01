"""Inventory every local map; PENDING means not yet runtime-tested, never a fabricated pass."""
import argparse,csv,hashlib,json
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--maps',required=True);p.add_argument('--output',required=True);a=p.parse_args();root=Path(a.maps).resolve();out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
rows=[]
for path in sorted(root.rglob('*'),key=lambda p:str(p).lower()):
 if not path.is_file() or path.suffix.lower() not in ('.w3x','.w3m'):continue
 relative=path.relative_to(root).as_posix();parts=relative.lower().split('/');category='custom' if 'download' in parts else 'campaign' if 'campaign' in parts else 'standard-candidate'
 h=hashlib.sha256()
 with path.open('rb') as f:
  for data in iter(lambda:f.read(1048576),b''):h.update(data)
 rows.append({'path':'Maps/'+relative,'bytes':path.stat().st_size,'sha256':h.hexdigest(),'category':category,'desktop_stage':'PENDING','android_stage':'PENDING','runtime_300_ticks':'NOT_TESTED','failure_class':''})
with (out/'map-matrix.csv').open('w',newline='',encoding='utf-8-sig') as f:
 w=csv.DictWriter(f,fieldnames=rows[0].keys());w.writeheader();w.writerows(rows)
summary={'maps':len(rows),'bytes':sum(r['bytes'] for r in rows),'categories':{c:sum(r['category']==c for r in rows) for c in sorted({r['category'] for r in rows})},'runtime_tested':0,'note':'Filesystem inventory only. Standard-candidate is directory-based, not proof of melee rules or engine compatibility.'}
(out/'inventory.json').write_text(json.dumps(summary,indent=2),encoding='utf8');print(json.dumps(summary))
