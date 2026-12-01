import tempfile,subprocess,sys
from output_lock import OutputLock
with tempfile.TemporaryDirectory()as d:
 with OutputLock(d):
  result=subprocess.run([sys.executable,'-c','from output_lock import OutputLock;import sys;OutputLock(sys.argv[1])',d],cwd=__import__('pathlib').Path(__file__).parent,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  assert result.returncode!=0,'Concurrent runner acquired same output'
 with OutputLock(d):pass
 print('PASS: second process rejected while locked; output reusable after owner closes')
