import tempfile
from pathlib import Path
from jsonl_evidence import read_records
with tempfile.TemporaryDirectory()as directory:
 file=Path(directory)/'evidence.jsonl'
 file.write_text('{"ok":1}\n{"partial":',encoding='utf8');assert read_records(file)==[{'ok':1}]
 for text in ('broken\n{"ok":1}\n','{"ok":1}\nbroken\n'):
  file.write_text(text,encoding='utf8')
  try:read_records(file);raise AssertionError('Completed corrupted record was suppressed')
  except ValueError:pass
 file.write_text('{"ok":1}\n\n{"ok":2}\n',encoding='utf8');assert len(read_records(file))==2
 print('PASS: active incomplete tail excluded; corrupted completed records fail visibly; valid records preserved')
