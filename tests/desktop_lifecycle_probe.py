import json,os,subprocess,argparse
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--cycles',type=int,default=10);p.add_argument('--output',required=True);p.add_argument('--timeout',type=int,default=900);a=p.parse_args()
root=Path(__file__).resolve().parent.parent;out=Path(a.output).resolve();out.mkdir(parents=True,exist_ok=True)
if(out/'diag/lifecycle/cycles.jsonl').exists():raise SystemExit('Use a fresh output directory; do not append separate processes into one cycle acceptance run')
game=(root/'../war3data').resolve();sources=[('MPQ',game/n) for n in ('war3.mpq','War3x.mpq','War3xLocal.mpq','war3patch.mpq')]+[('Folder',root/'resources'),('Folder',game)]
ini='[DataSources]\nCount=6\n'
for i,(kind,path) in enumerate(sources):ini+=f'Type{i:02d}={kind}\nPath{i:02d}="{path.as_posix()}"\n'
ini+='[GamingNetwork]\nServer=warsmash.net\n[Emulator]\nMaxPlayers=16\nGameVersion=1\nCatchCursor=0\nEnableMusic=0\nInputHotkeyMode=1\n';(out/'probe.ini').write_text(ini,encoding='utf8')
cp=json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8'))+[str(root/'core/assets')]
java=Path(os.environ['JAVA_HOME'])/'bin/java.exe';env=os.environ.copy();env['PATH']=str(root/'.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+os.pathsep+env['PATH']
map_path='Maps/FrozenThrone/(2)EchoIsles.w3x'
cmd=[str(java),'-Xmx1024m','-Dwarsmash.mpq.backend=storm','-Dwarsmash.probe.cycles='+str(a.cycles),'-Dwarsmash.probe.map='+map_path,'-Djava.library.path='+str(root/'native/build-windows'),'-cp',os.pathsep.join(cp),'com.etheller.warsmash.desktop.DesktopLauncher','-window','-nolog','-ini','probe.ini','-loadfile',map_path]
with(out/'runtime.log').open('wb')as log:
 process=subprocess.Popen(cmd,cwd=out,env=env,stdout=log,stderr=subprocess.STDOUT)
 result={'requested_cycles':a.cycles,'pid':process.pid,'mode':'same_process_desktop','exit_code':None,'timed_out':False}
 try:result['exit_code']=process.wait(a.timeout)
 except subprocess.TimeoutExpired:process.kill();result['exit_code']=process.wait();result['timed_out']=True
rows=[];progress=out/'diag/lifecycle/cycles.jsonl'
if progress.exists():rows=[json.loads(s)for s in progress.read_text(encoding='utf8').splitlines()]
result['returned_cycles']=len(rows);result['complete_marker']=(out/'diag/lifecycle/complete.txt').exists();result['samples']=rows;result['note']='Desktop heap samples after requested GC, not Android peak or native/GPU retention proof.'
result['cycles_completed']=len(rows)==a.cycles and result['complete_marker']
result['clean_exit']=result['exit_code']==0 and not result['timed_out']
result['used_heap_growth_bytes']=rows[-1]['java_used_bytes']-rows[0]['java_used_bytes'] if rows else None
(out/'result.json').write_text(json.dumps(result,indent=2),encoding='utf8');print(json.dumps(result))
raise SystemExit(0 if result['cycles_completed'] and result['clean_exit'] else 1)
