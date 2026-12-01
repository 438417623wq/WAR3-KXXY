"""One Android process, 10 map cycles. Requires explicit debug intent and fresh evidence."""
import argparse,subprocess,json,time,re,hashlib
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--adb',required=True);p.add_argument('--serial',default='2d77a485');p.add_argument('--apk',required=True);p.add_argument('--output',required=True);p.add_argument('--map',default='Maps/EchoIsles.w3x');p.add_argument('--cycles',type=int,default=10);p.add_argument('--timeout',type=int,default=1200);a=p.parse_args()
out=Path(a.output);out.mkdir(parents=True,exist_ok=True)
if(out/'result.json').exists():raise SystemExit('Use a fresh lifecycle output directory')
if not 1<=a.cycles<=10:raise SystemExit('Cycle limit1..10')

def call(args,name,check=True,timeout=30):
 log=out/name
 with log.open('wb')as f:r=subprocess.run([a.adb,'-s',a.serial]+args,stdout=f,stderr=subprocess.STDOUT,timeout=timeout)
 text=log.read_text(encoding='utf8',errors='replace').strip()
 if check and r.returncode:raise RuntimeError(str(args)+' see '+str(log))
 return text,r.returncode
result={'mode':'android_same_process','requested_cycles':a.cycles,'map':a.map,'apk_sha256':hashlib.sha256(Path(a.apk).read_bytes()).hexdigest(),'samples':[],'pids':[],'complete_marker':False,'returned_cycles':0}
try:
 call(['install','-r',str(Path(a.apk).resolve())],'install.log',timeout=90)
 call(['shell','am','force-stop','com.war3.mobile'],'stop.log')
 prior,code=call(['shell','run-as','com.war3.mobile','test','-e','files/diag/lifecycle/cycles.jsonl'],'prior-evidence.log',False)
 if code==0:raise RuntimeError('Existing phone lifecycle evidence: export and clear that exact diagnostic file before a fresh run; no automatic deletion')
 call(['shell','input','keyevent','KEYCODE_WAKEUP'],'wake.log');call(['shell','wm','dismiss-keyguard'],'unlock.log')
 call(['shell','am','start','-W','-n','com.war3.mobile/.AndroidLauncher','--es','map',a.map,'--ei','lifecycleCycles',str(a.cycles)],'launch.log')
 deadline=time.monotonic()+a.timeout
 while time.monotonic()<deadline:
  text,code=call(['shell','run-as','com.war3.mobile','cat','files/diag/lifecycle/cycles.jsonl'],'cycles-latest.jsonl',False)
  if code==0:
   try:rows=[json.loads(line)for line in text.splitlines()];result['returned_cycles']=len(rows);result['cycle_samples']=rows
   except json.JSONDecodeError:pass
  complete,code=call(['shell','run-as','com.war3.mobile','cat','files/diag/lifecycle/complete.txt'],'complete-latest.txt',False)
  if code==0 and complete.strip()=='cycles='+str(a.cycles):result['complete_marker']=True;break
  pid,code=call(['shell','pidof','com.war3.mobile'],'pid.log',False)
  if not re.fullmatch(r'\d+',pid):result['failure']='PROCESS_EXITED_BEFORE_COMPLETION';break
  if int(pid)not in result['pids']:result['pids'].append(int(pid))
  memory,code=call(['shell','dumpsys','meminfo','com.war3.mobile'],'memory-latest.log',False)
  match=re.search(r'^\s*Dalvik Heap\s+(.+)$',memory,re.M)
  if match:
   columns=match.group(1).split()
   if len(columns)>=8:result['samples'].append({'monotonic':time.monotonic(),'java_alloc_kib':int(columns[6].replace(',','')),'java_size_kib':int(columns[5].replace(',','')),'completed_cycles':result['returned_cycles']})
  time.sleep(4)
 else:result['failure']='TIMEOUT'
 for pid in result['pids']:call(['logcat','-d','--pid='+str(pid)],'runtime-'+str(pid)+'.log',False)
 result['single_process']=len(result['pids'])==1
 result['cycle_milestone_complete']=result['complete_marker']and result['returned_cycles']==a.cycles and result['single_process']
 result['sampled_java_alloc_max_kib']=max((s['java_alloc_kib']for s in result['samples']),default=None)
 result['note']='Sampled heap maxima, not exact peak; process/GPU/native memory separate. Cycles completion is not no-growth acceptance.'
except Exception as e:result['failure']='HARNESS_ERROR';result['error']=str(e)
(out/'result.json').write_text(json.dumps(result,indent=2),encoding='utf8');print(json.dumps({k:v for k,v in result.items()if k not in ('samples','cycle_samples')}))
raise SystemExit(0 if result.get('cycle_milestone_complete')else 1)
