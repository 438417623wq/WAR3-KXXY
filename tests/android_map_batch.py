"""Device runtime probes, one process per map. This does NOT test same-process exit/reentry.
No shell interpolation of original map paths; staging filenames are SHA identifiers.
"""
import argparse,csv,json,re,subprocess,time,hashlib
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--adb',required=True);p.add_argument('--serial',default='2d77a485');p.add_argument('--maps',required=True);p.add_argument('--matrix',required=True);p.add_argument('--output',required=True);p.add_argument('--limit',type=int);p.add_argument('--category');p.add_argument('--timeout',type=int,default=120);p.add_argument('--build-id',default='UNRECORDED');a=p.parse_args()
root=Path(a.maps).resolve();out=Path(a.output);out.mkdir(parents=True,exist_ok=True);results=out/'results.jsonl'
rows=list(csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig')))
if a.category:rows=[r for r in rows if r['category']==a.category]
if a.limit:rows=rows[:a.limit]
seq=0

def adb(args,log,timeout=30,check=True):
 with log.open('wb') as f:r=subprocess.run([a.adb,'-s',a.serial]+args,stdout=f,stderr=subprocess.STDOUT,timeout=timeout)
 if check and r.returncode:raise RuntimeError('adb failed: '+str(args)+' see '+str(log))
 return log.read_text(encoding='utf8',errors='replace').strip()
for row in rows:
 source=(root/row['path'].removeprefix('Maps/')).resolve()
 if not source.is_relative_to(root):raise SystemExit('Map escaped root')
 token=hashlib.sha256(row['path'].encode()).hexdigest()[:20];run=out/token;run.mkdir(exist_ok=True);done=run/'result.json'
 if done.exists():continue
 result={'build_id':a.build_id,'map':row['path'],'sha256':row['sha256'],'mode':'isolated_process','status':'NOT_STARTED','runtime_300_ticks':False,'observed_java_alloc_kib':[],'note':'300ticks is simulation milestone, not full combat/AI/visual/audio acceptance.'}
 stage='/data/local/tmp/war3-batch-'+token+source.suffix.lower();target='files/War3/Maps/Compat/'+token+source.suffix.lower();map_path=target.removeprefix('files/War3/')
 try:
  result['status']='DEPLOYING'
  adb(['shell','am','force-stop','com.war3.mobile'],run/'stop.log')
  adb(['shell','run-as','com.war3.mobile','mkdir','-p','files/War3/Maps/Compat'],run/'mkdir.log')
  adb(['push',str(source),stage],run/'push.log',120)
  adb(['shell','run-as','com.war3.mobile','cp',stage,target],run/'copy.log')
  actual=adb(['shell','run-as','com.war3.mobile','sha256sum',target],run/'hash.log').split()[0]
  if actual.lower()!=row['sha256'].lower():raise RuntimeError('Map SHA256 mismatch')
  # Exact safe ASCII staging file created above, verified before removal.
  if not re.fullmatch(r'/data/local/tmp/war3-batch-[a-f0-9]{20}\.w3[xm]',stage):raise RuntimeError('Unsafe staging path')
  adb(['shell','rm',stage],run/'cleanup.log')
  adb(['shell','input','keyevent','KEYCODE_WAKEUP'],run/'wake.log')
  adb(['shell','wm','dismiss-keyguard'],run/'unlock.log')
  adb(['shell','am','start','-W','-n','com.war3.mobile/.AndroidLauncher','--es','map',map_path],run/'launch.log',30)
  result['status']='TIMEOUT';deadline=time.monotonic()+a.timeout;pid='';last={}
  while time.monotonic()<deadline:
   pid_text=adb(['shell','pidof','com.war3.mobile'],run/'pid.log',check=False)
   if not re.fullmatch(r'\d+',pid_text):result['status']='PROCESS_EXITED';break
   pid=pid_text;result['pid']=int(pid)
   text=adb(['shell','run-as','com.war3.mobile','cat','files/diag/maps/latest.json'],run/'progress.log',check=False)
   try:last=json.loads(text)
   except json.JSONDecodeError:last={}
   if last.get('map')==map_path:
    result['progress']=last
    if last.get('runtime_300_ticks'):result['status']='RUN_300_TICKS';result['runtime_300_ticks']=True
   memory=adb(['shell','dumpsys','meminfo','com.war3.mobile'],run/'memory-latest.log',check=False)
   match=re.search(r'^\s*Dalvik Heap\s+(.+)$',memory,re.M)
   if match:
    columns=match.group(1).split()
    if len(columns)>=8:result['observed_java_alloc_kib'].append(int(columns[6].replace(',','')))
   if result['runtime_300_ticks']:break
   time.sleep(3)
  if pid:adb(['logcat','-d','--pid='+pid],run/'runtime.log',30,False)
  if result['runtime_300_ticks']:
   with (run/'screen.png').open('wb') as image:
    capture=subprocess.run([a.adb,'-s',a.serial,'exec-out','screencap','-p'],stdout=image,stderr=subprocess.DEVNULL,timeout=20)
   result['screenshot_captured']=capture.returncode==0
  result['observed_java_alloc_peak_kib']=max(result['observed_java_alloc_kib'],default=None)
  result['memory_note']='Sampled maximum, not allocation-instrumented exact peak.'
 except Exception as e:result['status']='HARNESS_ERROR';result['error']=str(e)
 done.write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf8')
 with results.open('a',encoding='utf8') as f:f.write(json.dumps(result,ensure_ascii=False)+'\n')
 seq+=1;print(row['path'],result['status'],flush=True)
print('Batch finished; exact per-map outcomes in',results,flush=True)
