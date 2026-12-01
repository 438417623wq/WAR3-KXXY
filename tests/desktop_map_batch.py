"""Real GL desktop runtime per map; independent workdirs, no metadata-only passes."""
import argparse,csv,hashlib,json,os,subprocess,time
from pathlib import Path
from probe_build_identity import fingerprint
from output_lock import OutputLock
p=argparse.ArgumentParser();p.add_argument('--game',required=True);p.add_argument('--matrix',required=True);p.add_argument('--output',required=True);p.add_argument('--java',required=True);p.add_argument('--limit',type=int);p.add_argument('--category');p.add_argument('--timeout',type=int,default=120);a=p.parse_args()
root=Path(__file__).resolve().parent.parent;game=Path(a.game).resolve();out=Path(a.output).resolve();out.mkdir(parents=True,exist_ok=True)
output_lock=OutputLock(out)
classpath=json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8'));classpath.append(str(root/'core/assets'))
identity=fingerprint(root,classpath)
(out/('build-'+identity['build_id']+'.json')).write_text(json.dumps(identity,indent=2),encoding='utf8')
rows=list(csv.DictReader(Path(a.matrix).open(encoding='utf-8-sig')))
if a.category:rows=[r for r in rows if r['category']==a.category]
if a.limit:rows=rows[:a.limit]
env=os.environ.copy();env['PATH']=str(root/'.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+os.pathsep+env.get('PATH','')
for row in rows:
 token=hashlib.sha256(row['path'].encode()).hexdigest()[:20];run=out/token;run.mkdir(exist_ok=True);result_path=run/'result.json'
 if result_path.exists():continue
 result={'build_id':identity['build_id'],'map':row['path'],'sha256':row['sha256'],'mode':'desktop_isolated_process','runtime_300_ticks':False,'status':'NOT_STARTED','note':'Real GL/JASS300ticks milestone, not full game acceptance.'}
 sources=[('MPQ',game/name) for name in ('war3.mpq','War3x.mpq','War3xLocal.mpq','war3patch.mpq')]+[('Folder',root/'resources'),('Folder',game)]
 ini='[DataSources]\nCount='+str(len(sources))+'\n'
 for i,(kind,path) in enumerate(sources):ini+=f'Type{i:02d}={kind}\nPath{i:02d}="{path.as_posix()}"\n'
 ini+='[GamingNetwork]\nServer=warsmash.net\n[Emulator]\nMaxPlayers=16\nGameVersion=1\nCatchCursor=0\nEnableMusic=0\nInputHotkeyMode=1\n'
 (run/'probe.ini').write_text(ini,encoding='utf8')
 command=[a.java,'-Xmx1024m','-Dwarsmash.mpq.backend=storm','-Dwarsmash.probe.exitAfter300=true','-Djava.library.path='+str(root/'native/build-windows'),'-cp',os.pathsep.join(classpath),'com.etheller.warsmash.desktop.DesktopLauncher','-window','-nolog','-ini','probe.ini','-loadfile',row['path']]
 try:
  with (run/'runtime.log').open('wb') as log:
   process=subprocess.Popen(command,cwd=run,env=env,stdout=log,stderr=subprocess.STDOUT)
   try:result['exit_code']=process.wait(timeout=a.timeout)
   except (KeyboardInterrupt,SystemExit):process.kill();process.wait();raise
   except subprocess.TimeoutExpired:process.kill();result['exit_code']=process.wait();result['status']='TIMEOUT';result['process_cleanup_timeout']=True
  progress=run/'diag/maps/latest.json'
  if progress.exists():
   data=json.loads(progress.read_text(encoding='utf8'));result['progress']=data
   if data.get('map')==row['path'] and data.get('runtime_300_ticks'):result['runtime_300_ticks']=True;result['status']='RUN_300_TICKS'
  if result['status']=='NOT_STARTED':result['status']='EXIT_WITHOUT_300_TICKS'
 except Exception as e:result['status']='HARNESS_ERROR';result['error']=str(e)
 result_path.write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf8')
 with (out/'results.jsonl').open('a',encoding='utf8') as f:f.write(json.dumps(result,ensure_ascii=False)+'\n')
 print(row['path'],result['status'],flush=True)
