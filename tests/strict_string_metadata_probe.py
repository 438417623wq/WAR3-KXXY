import os,json,subprocess
from pathlib import Path
root=Path(__file__).resolve().parent.parent
classpath=[str(root/'tests/map-string-classes')]+json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8'))
env=os.environ.copy();env['PATH']=str(root/'.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+os.pathsep+env['PATH']
output=root/'diagnostics/map-compat/strict-string-metadata';output.mkdir(parents=True,exist_ok=True)
with(output/'run.log').open('wb')as log:
 result=subprocess.run([str(Path(env['JAVA_HOME'])/'bin/java.exe'),'-Xmx768m','-Dwarsmash.mpq.backend=storm','-Djava.library.path='+str(root/'native/build-windows'),'-cp',os.pathsep.join(classpath),'com.etheller.warsmash.desktop.MapMetadataBatch',str(root/'../war3data/Maps'),str(output)],env=env,stdout=log,stderr=subprocess.STDOUT)
raise SystemExit(result.returncode)
