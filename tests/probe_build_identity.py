"""Content identity of compiled probe inputs, not a source-version or compatibility claim."""
import hashlib,json
from pathlib import Path

def fingerprint(root,classpath):
 root=Path(root);artifacts=[]
 for value in classpath:
  path=Path(value)
  if path.is_file():artifacts.append((str(path.resolve()),path))
  elif path.is_dir():
   for file in sorted(path.rglob('*')):
    if file.is_file():artifacts.append((str(path.resolve())+'/'+file.relative_to(path).as_posix(),file))
 for path in [root/'native/build-windows/war3mpq.dll']:
  if path.is_file():artifacts.append((str(path.resolve()),path))
 # Shared resource scripts affect execution too; game MPQs are large immutable local inputs
 # and have separate recorded hashes in earlier deployment evidence.
 for file in sorted((root/'resources').rglob('*')):
  if file.is_file():artifacts.append(('engine-resources/'+file.relative_to(root/'resources').as_posix(),file))
 entries=[]
 for name,file in artifacts:
  h=hashlib.sha256()
  with file.open('rb')as stream:
   for block in iter(lambda:stream.read(1048576),b''):h.update(block)
  entries.append({'path':name,'bytes':file.stat().st_size,'sha256':h.hexdigest()})
 aggregate=hashlib.sha256(json.dumps(entries,sort_keys=True).encode()).hexdigest()
 return {'build_id':aggregate,'artifacts':entries,'note':'Compiled inputs plus engine resources; paths included, so identity is local-workspace specific. Original game MPQ hashes recorded separately.'}
