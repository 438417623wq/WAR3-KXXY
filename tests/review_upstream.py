from pathlib import Path
import zipfile,difflib
root=Path(__file__).resolve().parent.parent
parts=[]
with zipfile.ZipFile(root/'.review/upstream-main.zip') as z:
 for info in z.infolist():
  path=info.filename.partition('/')[2]
  local=root/path
  if not path.endswith(('.java','.gradle','.properties','.toc')) or not local.is_file():continue
  old=z.read(info).decode('utf-8-sig').replace('\r\n','\n')
  new=local.read_text(encoding='utf-8-sig').replace('\r\n','\n')
  if old!=new:parts.extend(difflib.unified_diff(old.splitlines(True),new.splitlines(True),fromfile='upstream/'+path,tofile='local/'+path,n=3))
(root/'SOURCE_REVIEW.diff').write_text(''.join(parts),encoding='utf-8')
print('Unified source review written:',len(parts),'lines')
