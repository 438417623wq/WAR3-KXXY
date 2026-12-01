"""Compare reproducible screenshots; no implicit resizing/alignment or invented pass threshold."""
import argparse,json
from pathlib import Path
import numpy as np
from PIL import Image
p=argparse.ArgumentParser()
p.add_argument('desktop');p.add_argument('android');p.add_argument('--output',required=True)
p.add_argument('--desktop-crop',nargs=4,type=int);p.add_argument('--android-crop',nargs=4,type=int)
a=p.parse_args();out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
left=Image.open(a.desktop).convert('RGBA');right=Image.open(a.android).convert('RGBA')
if a.desktop_crop:left=left.crop(tuple(a.desktop_crop))
if a.android_crop:right=right.crop(tuple(a.android_crop))
if left.size!=right.size:raise SystemExit(f'Image sizes differ {left.size} vs {right.size}; supply matching explicit crops/capture resolution. No automatic resizing.')
x=np.asarray(left).astype(np.int16);y=np.asarray(right).astype(np.int16);delta=np.abs(x-y)
Image.fromarray(delta.astype(np.uint8),'RGBA').save(out/'difference.png')
heat=np.zeros((*delta.shape[:2],3),dtype=np.uint8);heat[:,:,0]=np.max(delta[:,:,:3],axis=2);Image.fromarray(heat).save(out/'heatmap.png')
metrics={'desktop':str(Path(a.desktop).resolve()),'android':str(Path(a.android).resolve()),'size':left.size,'mean_absolute_rgba':delta.mean(axis=(0,1)).tolist(),'maximum_channel_error':int(delta.max()),'different_pixels':int(np.any(delta,axis=2).sum()),'total_pixels':left.width*left.height,'note':'Screenshot difference only. Camera, animation, GPU and UI layout differences require manual interpretation; this does not establish texture decoder accuracy.'}
(out/'metrics.json').write_text(json.dumps(metrics,indent=2),encoding='utf8');print(json.dumps(metrics))
