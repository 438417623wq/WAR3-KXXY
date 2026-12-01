import json,os,subprocess
from pathlib import Path
root=Path(__file__).resolve().parent.parent
cp=os.pathsep.join(json.loads((root/'diagnostics/desktop-runtime-classpath.json').read_text(encoding='utf8')))
out=root/'tests/gl-disposal-classes';out.mkdir(exist_ok=True)
base=root/'core/src/com/etheller/warsmash/viewer5'
files=['gl/DataTexture.java','gl/ClientBuffer.java','handlers/w3x/DynamicShadowManager.java','SceneLightManager.java','handlers/w3x/W3xSceneWorldLightManager.java','handlers/w3x/W3xScenePortraitLightManager.java','ModelInstance.java','handlers/mdx/MdxComplexInstance.java','Scene.java','SimpleScene.java','WorldScene.java','ModelViewer.java','Resource.java','GenericResource.java','RawOpenGLTextureResource.java','GdxTextureResource.java','handlers/mdx/MdxModel.java','gl/WebGL.java','handlers/w3x/environment/GroundTexture.java','handlers/w3x/environment/CliffMesh.java','handlers/w3x/SplatModel.java','handlers/w3x/environment/Terrain.java','handlers/w3x/War3MapViewer.java','handlers/w3x/ui/MenuUI.java']
java=Path(os.environ['JAVA_HOME'])/'bin'
subprocess.run([str(java/'javac.exe'),'-cp',cp,'-d',str(out)]+[str(base/name) for name in files]+[str(root/'tests/GlOwnershipTest.java')],check=True)
subprocess.run([str(java/'java.exe'),'-cp',str(out)+os.pathsep+cp,'GlOwnershipTest'],check=True)
