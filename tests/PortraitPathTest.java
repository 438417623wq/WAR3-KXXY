import java.lang.reflect.*;
import com.etheller.warsmash.datasources.*;
import com.etheller.warsmash.viewer5.handlers.mdx.*;
import com.etheller.warsmash.viewer5.handlers.w3x.*;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.*;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.War3ID;
public final class PortraitPathTest {
 static class Types extends RenderWidgetTypeData<Object>{Types(DataSource source,MdxAssetLoader loader){super(null,source,loader);}protected Object createTypeData(War3ID id,GameObject row){throw new AssertionError();}MdxModel portrait(String name){return getPortraitModel(name,null);}}
 public static void main(String[] args){
  String[] looked={null},loaded={null};int[] checks={0};
  DataSource source=(DataSource)Proxy.newProxyInstance(DataSource.class.getClassLoader(),new Class[]{DataSource.class},(p,m,v)->{if(m.getName().equals("has")){checks[0]++;looked[0]=(String)v[0];return true;}throw new AssertionError(m);});
  MdxAssetLoader loader=new MdxAssetLoader(){public MdxModel loadModelMdx(String path){loaded[0]=path;return null;}public java.awt.image.BufferedImage loadPathingTexture(String p){throw new AssertionError();}};
  Types types=new Types(source,loader);
  for(String p:new String[]{null,"","_"})types.portrait(p);if(checks[0]!=0)throw new AssertionError("Absent model queried invalid portrait");
  for(String p:new String[]{"Items/Foo.mdx","Items/Foo.MDL","Items/Foo"}){types.portrait(p);if(!"Items/Foo_portrait.mdx".equals(looked[0])||!looked[0].equals(loaded[0]))throw new AssertionError(p+" -> "+looked[0]);}
  types.portrait("a");if(!"a_portrait.mdx".equals(loaded[0]))throw new AssertionError("Short extensionless path");
  System.out.println("PASS: optional absent portrait uses model fallback, MDL/MDX and extensionless item stems resolve without truncation");
 }
}
