"""Create explicit, full-resolution orientation evidence from a raw GL capture."""
import argparse
from pathlib import Path
from PIL import Image
p=argparse.ArgumentParser()
p.add_argument('image',type=Path)
p.add_argument('output',type=Path)
a=p.parse_args()
a.output.mkdir(exist_ok=False,parents=True)
with Image.open(a.image) as im:
    for name,op in [('flip-v',Image.Transpose.FLIP_TOP_BOTTOM),('flip-h',Image.Transpose.FLIP_LEFT_RIGHT),('rotate-180',Image.Transpose.ROTATE_180)]:
        im.transpose(op).save(a.output/(name+'.png'))
(a.output/'source.txt').write_text(str(a.image.resolve())+'\nFull resolution orientation variants; source is unchanged.\n',encoding='utf-8')
