"""OS-held output lock, automatically released on process exit; lock file may persist."""
import os
from pathlib import Path
class OutputLock:
 def __init__(self,directory):
  path=Path(directory)/'.runner.lock';path.parent.mkdir(parents=True,exist_ok=True)
  self.file=path.open('a+b');self.file.seek(0)
  if path.stat().st_size==0:self.file.write(b'0');self.file.flush()
  self.file.seek(0)
  try:
   if os.name=='nt':
    import msvcrt;msvcrt.locking(self.file.fileno(),msvcrt.LK_NBLCK,1)
   else:
    import fcntl;fcntl.flock(self.file,fcntl.LOCK_EX|fcntl.LOCK_NB)
  except OSError as error:self.file.close();raise RuntimeError('Another runner owns output directory: '+str(directory))from error
 def close(self):
  if self.file.closed:return
  self.file.seek(0)
  if os.name=='nt':
   import msvcrt;msvcrt.locking(self.file.fileno(),msvcrt.LK_UNLCK,1)
  else:
   import fcntl;fcntl.flock(self.file,fcntl.LOCK_UN)
  self.file.close()
 def __enter__(self):return self
 def __exit__(self,*args):self.close()
