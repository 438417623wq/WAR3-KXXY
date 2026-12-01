"""Read flushed JSONL records, allowing ONLY an unfinished final append."""
import json

def read_records(path):
 text=path.read_text(encoding='utf8');lines=text.splitlines();rows=[]
 for index,line in enumerate(lines):
  if not line.strip():continue
  try:rows.append(json.loads(line))
  except json.JSONDecodeError as error:
   if index==len(lines)-1 and not text.endswith(('\n','\r')):break
   raise ValueError(f'Invalid completed JSONL record at {path}:{index+1}') from error
 return rows
