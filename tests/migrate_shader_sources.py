"""One-time, narrowly scoped source migration; inspect diff and shader validation afterwards."""
from pathlib import Path
import re,json
root=Path(__file__).resolve().parent.parent
paths=[root/'core/src/com/etheller/warsmash/viewer5'/p for p in ['Shaders.java','handlers/mdx/MdxShaders.java','handlers/w3x/W3xShaders.java','handlers/w3x/environment/TerrainShaders.java']]
replacements=[('vPosition.x + pos.x%2','vPosition.x + float(pos.x%2)'),('vPosition.y + pos.y%2','vPosition.y + float(pos.y%2)'),('vPosition + pos','vPosition + vec2(pos)'),('vPosition.x + pos.x','vPosition.x + float(pos.x)'),('vPosition.y + pos.y','vPosition.y + float(pos.y)'),('1 - vPosition.y','1.0 - vPosition.y'),(') * 4;',') * 4.0;'),(') / size;',') / vec2(size);'),('size.x * 128.0','float(size.x) * 128.0'),('size.y * 128.0','float(size.y) * 128.0'),('1 - color.a','1.0 - color.a'),(' / 128 +',' / 128.0 +'),(' / 128)',' / 128.0)'),(' / shadowSize',' / vec2(shadowSize)'),('vPosition.y + 64,','vPosition.y + 64.0,'),('-vPosition.x + 64)','-vPosition.x + 64.0)'),(' * 128 )',' * 128.0 )'),('.f / 128;','.0 / 128.0;')]
for path in paths:
 text=path.read_text(encoding='utf8');out=[];stage='vertex';declare=False
 for line in text.splitlines(True):
  m=re.search(r'public static (?:final )?String (\w+)',line)
  if m:
   stage='fragment' if m[1].startswith(('fs','frag')) else 'vertex'
   declare=stage=='fragment' and path.name=='MdxShaders.java'
  def convert(match):
   global declare
   value=json.loads(match[0],strict=False)
   value=re.sub(r'#version[^\r\n]*\r?\n','',value)
   value=re.sub(r'\battribute\b','in',value)
   value=re.sub(r'\bvarying\b','in' if stage=='fragment' else 'out',value)
   value=re.sub(r'\btexture2D\b|\btextureCube\b','texture',value)
   value=value.replace('gl_FragColor','warsmashFragColor')
   value=value.replace('precision mediump float;','precision highp float;')
   for before,after in replacements:value=value.replace(before,after)
   if declare:
    value='out vec4 warsmashFragColor;\r\n'+value;declare=False
   return json.dumps(value,ensure_ascii=False)
  # Skip Java comments; only modify actual quoted GLSL source lines.
  if not line.lstrip().startswith('//'):line=re.sub(r'"(?:\\.|[^"\\])*"',convert,line)
  out.append(line)
 path.write_text(''.join(out),encoding='utf8',newline='\n')
 print('Migrated',path.relative_to(root))
