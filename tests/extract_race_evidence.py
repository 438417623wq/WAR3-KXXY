import json,os,subprocess
from pathlib import Path
root=Path(__file__).resolve().parent.parent;cp=os.pathsep.join(json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8')));out=root/'tests/race-evidence-classes';out.mkdir(exist_ok=True)
java=Path(os.environ['JAVA_HOME'])/'bin';env=os.environ.copy();env['PATH']=str(root/'.tools/llvm-mingw-20261117-ucrt-x86_64/bin')+os.pathsep+env['PATH']
subprocess.run([str(java/'javac.exe'),'-cp',cp,'-d',str(out),str(root/'tests/RaceMapEvidence.java')],check=True)
subprocess.run([str(java/'java.exe'),'-Djava.library.path='+str(root/'native/build-windows'),'-cp',str(out)+os.pathsep+cp,'RaceMapEvidence',str(root/'../war3data'),str(root/'diagnostics/race-map-evidence')],env=env,check=True)
