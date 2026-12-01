import tempfile,json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent))
from probe_build_identity import fingerprint
with tempfile.TemporaryDirectory()as temp:
 root=Path(temp);(root/'resources').mkdir();(root/'classes').mkdir();(root/'classes/A.class').write_bytes(b'class-v1');(root/'dependency.jar').write_bytes(b'jar');(root/'resources/common.j').write_bytes(b'script')
 cp=[str(root/'classes'),str(root/'dependency.jar')]
 a=fingerprint(root,cp);b=fingerprint(root,cp);assert a==b,'Unchanged artifacts must be stable'
 (root/'classes/A.class').write_bytes(b'class-v2');c=fingerprint(root,cp);assert c['build_id']!=a['build_id'],'Compiled class changes must alter identity'
 (root/'resources/common.j').write_bytes(b'script-v2');d=fingerprint(root,cp);assert d['build_id']!=c['build_id'],'Script changes must alter identity'
 (root/'native/build-windows').mkdir(parents=True);(root/'native/build-windows/war3mpq.dll').write_bytes(b'native');e=fingerprint(root,cp);assert e['build_id']!=d['build_id'],'Native library included'
 print('PASS: deterministic compiled-input fingerprint detects class, resource script and JNI library changes')
