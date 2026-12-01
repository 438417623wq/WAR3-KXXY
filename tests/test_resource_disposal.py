import json,os,subprocess
from pathlib import Path
root=Path(__file__).resolve().parent.parent
classpath=os.pathsep.join(json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8')))
out=root/'tests/disposal-classes';out.mkdir(exist_ok=True)
java=Path(os.environ['JAVA_HOME'])/'bin'
sources=[root/'core/src/com/etheller/warsmash/viewer5'/name for name in ('Resource.java','GenericResource.java','RawOpenGLTextureResource.java','GdxTextureResource.java','handlers/mdx/MdxModel.java')]+[root/'tests/ResourceDisposalTest.java']
subprocess.run([str(java/'javac.exe'),'-cp',classpath,'-d',str(out)]+list(map(str,sources)),check=True)
subprocess.run([str(java/'java.exe'),'-cp',str(out)+os.pathsep+classpath,'ResourceDisposalTest'],check=True)
