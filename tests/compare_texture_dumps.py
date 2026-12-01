import argparse,csv,json
from pathlib import Path
import numpy as np
from PIL import Image
p=argparse.ArgumentParser();p.add_argument('--reference',required=True);p.add_argument('--mobile',required=True);p.add_argument('--output',required=True);a=p.parse_args()
ref=Path(a.reference);mobile=Path(a.mobile);out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
manifest={row['path'].replace('/','\\').lower():row for row in csv.DictReader((ref/'manifest.tsv').open(encoding='utf8'),delimiter='\t') if row['status']=='OK'}
rows=[]
for sidecar in sorted(mobile.glob('*.txt')):
 name=sidecar.read_text(encoding='utf8').strip();r=manifest.get(name.replace('/','\\').lower())
 if not r:continue
 w,h=int(r['width']),int(r['height']);expected=np.frombuffer((ref/(r['id']+'.rgba')).read_bytes(),dtype=np.uint8).reshape(h,w,4)
 raw=sidecar.with_suffix('.rgba');source='raw_rgba' if raw.exists() else 'png'
 actual=np.frombuffer(raw.read_bytes(),dtype=np.uint8).reshape(h,w,4) if raw.exists() else np.asarray(Image.open(sidecar.with_suffix('.png')).convert('RGBA'))
 if actual.shape!=expected.shape:rows.append({'id':r['id'],'path':name,'status':'size_mismatch'});continue
 d=np.abs(actual.astype(np.int16)-expected.astype(np.int16));bad_alpha=int((d[:,:,3]>1).sum())
 rows.append({'id':r['id'],'path':name,'encoding':int(r['encoding']),'source':source,'max_error':int(d.max()),'alpha_max_error':int(d[:,:,3].max()),'alpha_pixels_over_one':bad_alpha,'reference_transparent_pixels':int((expected[:,:,3]<255).sum()),'mobile_alpha_min':int(actual[:,:,3].min()),'reference_alpha_min':int(expected[:,:,3].min()),'status':'PASS' if d.max()<=1 else 'FAIL'})
 if bad_alpha and int(r['encoding'])==0:
  Image.fromarray(expected).save(out/(r['id']+'-reference.png'));Image.fromarray(actual).save(out/(r['id']+'-mobile.png'))
summary={'matched':len(rows),'passed':sum(r['status']=='PASS' for r in rows),'jpeg_alpha_mismatch':sum(r.get('encoding')==0 and r.get('alpha_pixels_over_one',0)>0 for r in rows),'rows':rows,'note':'Raw RGBA is authoritative. PNG dumps pass through Android premultiplication and may lose RGB precision at low alpha.'}
(out/'comparison.json').write_text(json.dumps(summary,indent=2,ensure_ascii=False),encoding='utf8');print(json.dumps({k:v for k,v in summary.items() if k not in ('rows',)}))
