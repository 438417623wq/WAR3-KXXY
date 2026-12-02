"""R3 real-GL campaign regression with immutable classpath copies and independent logs."""
import argparse,hashlib,json,os,shutil,subprocess,time
from pathlib import Path
p=argparse.ArgumentParser()
p.add_argument('--output',required=True,type=Path)
p.add_argument('--java',required=True)
p.add_argument('--timeout',type=int,default=180)
a=p.parse_args()
root=Path(__file__).resolve().parent.parent
out=a.output.resolve()
out.mkdir(parents=True,exist_ok=False)
cp=(root/'diagnostics/campaign-crash/desktop-run/cp.txt').read_text(encoding='utf-8-sig').strip().split(';')
frozen=out/'classpath';frozen.mkdir()
classpath=[];identity=[]
for i,entry in enumerate(cp):
    source=Path(entry)
    if not source.exists():continue
    target=frozen/(str(i)+'-'+source.name)
    if source.is_dir():
        shutil.copytree(source,target)
        digest=hashlib.sha256()
        for file in sorted(target.rglob('*')):
            if file.is_file():digest.update(str(file.relative_to(target)).encode());digest.update(file.read_bytes())
        sha=digest.hexdigest()
    else:shutil.copy2(source,target);sha=hashlib.sha256(target.read_bytes()).hexdigest()
    classpath.append(str(target));identity.append({'source':str(source),'copy':str(target),'sha256':sha})
(out/'identity.json').write_text(json.dumps(identity,indent=2),encoding='utf-8')
ini=(root/'diagnostics/campaign-crash/desktop-run/probe.ini').read_text(encoding='utf-8-sig')
maps=(root/'diagnostics/campaign-crash/campaign-maps.txt').read_text(encoding='utf-8-sig').splitlines()
env=os.environ.copy();env['PATH']=str(root/'.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+os.pathsep+env.get('PATH','')
results=[]
for index,map_path in enumerate(maps):
    if not map_path.strip():continue
    run=out/(f'{index+1:02d}-'+Path(map_path).stem);run.mkdir()
    (run/'probe.ini').write_text(ini,encoding='utf-8')
    command=[a.java,'-Xmx1024m','-Dfile.encoding=UTF-8','-Dwarsmash.mpq.backend=storm','-Dwarsmash.probe.exitAfter300=true',
        '-Djava.library.path='+str(root/'native/build-windows'),'-cp',';'.join(classpath),'com.etheller.warsmash.desktop.DesktopLauncher',
        '-window','-ini',str(run/'probe.ini'),'-loadfile',map_path]
    started=time.monotonic()
    with (run/'bootstrap.log').open('wb') as log:
        process=subprocess.Popen(command,cwd=run,env=env,stdout=log,stderr=subprocess.STDOUT)
        timeout=False
        try:code=process.wait(a.timeout)
        except subprocess.TimeoutExpired:timeout=True;process.kill();code=process.wait()
    text='\n'.join(file.read_text(encoding='utf-8',errors='replace') for file in (run/'Logs').glob('*.log'))
    progress=run/'diag/maps/latest.json'
    data=json.loads(progress.read_text(encoding='utf-8')) if progress.exists() else {}
    failures={signature:text.count(signature) for signature in ('FATAL EXCEPTION','Exception in thread','OutOfMemoryError')}
    result={'map':map_path,'seconds':time.monotonic()-started,'exitCode':code,'timeout':timeout,'failures':failures,
        'runtime300':data.get('runtime_300_ticks',False),'pass':not timeout and data.get('runtime_300_ticks',False) and not any(failures.values())}
    (run/'result.json').write_text(json.dumps(result,indent=2),encoding='utf-8')
    results.append(result)
    (out/'summary.json').write_text(json.dumps({'completed':len(results),'total':len(maps),'passed':sum(r['pass'] for r in results),'results':results},indent=2),encoding='utf-8')
    print(f'{index+1}/{len(maps)} {map_path} {"PASS" if result["pass"] else "FAIL"}',flush=True)
