import java.lang.reflect.*;
import java.nio.*;
import java.util.*;
import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.*;
import com.etheller.warsmash.viewer5.gl.*;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;

public final class GlOwnershipTest {
 public static void main(String[] args){
  Map<String,Integer> calls=new HashMap<>();int[] id={1};Set<String> deleted=new HashSet<>();
  GL30 gl=(GL30)Proxy.newProxyInstance(GL30.class.getClassLoader(),new Class[]{GL30.class},(proxy,method,values)->{
   String name=method.getName();calls.merge(name,1,Integer::sum);
   if(name.startsWith("glGen")&&method.getReturnType()==int.class)return id[0]++;
   if(name.startsWith("glDelete")&&values.length==1){if(!deleted.add(name+values[0]))throw new AssertionError("Double native delete "+name+values[0]);}
   if(name.equals("glCheckFramebufferStatus"))return GL30.GL_FRAMEBUFFER_COMPLETE;
   if(method.getReturnType()==int.class)return 0;if(method.getReturnType()==boolean.class)return false;return null;
  });
  Gdx.gl=gl;Gdx.gl20=gl;Gdx.gl30=gl;
  Extensions.dynamicShadowExtension=new DynamicShadowExtension(){public void glFramebufferTexture(int t,int a,int tex,int l){}public void glDrawBuffer(int mode){}};
  DataTexture texture=new DataTexture(gl,4,4,1);texture.dispose();texture.dispose();check(texture.texture==0,"Texture handle zeroed");
  boolean rejected=false;try{texture.bind(0);}catch(IllegalStateException expected){rejected=true;}check(rejected,"Texture use after free");
  ClientBuffer buffer=new ClientBuffer(gl,16);buffer.dispose();buffer.dispose();check(buffer.byteView==null&&buffer.floatView==null,"CPU buffer references clear");
  rejected=false;try{buffer.reserve(64);}catch(IllegalStateException expected){rejected=true;}check(rejected,"Buffer use after free");
  DynamicShadowManager shadow=new DynamicShadowManager();check(shadow.setup(null),"Shadow setup");shadow.dispose();shadow.dispose();
  check(calls.getOrDefault("glDeleteTexture",0)==2,"One data and one shadow texture released");
  check(calls.getOrDefault("glDeleteBuffer",0)==1,"One dynamic buffer released");
  check(calls.getOrDefault("glDeleteFramebuffer",0)==1,"One shadow framebuffer released");
  com.etheller.warsmash.viewer5.handlers.w3x.environment.CliffMesh cliff;
  try{cliff=new com.etheller.warsmash.viewer5.handlers.w3x.environment.CliffMesh("fixture.txt",null,gl);}catch(java.io.IOException e){throw new AssertionError(e);}
  cliff.vertexBuffer=100;cliff.uvBuffer=101;cliff.normalBuffer=102;cliff.indexBuffer=103;cliff.instanceBuffer=104;
  cliff.dispose();cliff.dispose();check(calls.get("glDeleteBuffer")==6,"Cliff five buffers exactly once");
  com.etheller.warsmash.viewer5.handlers.w3x.SplatModel splat=new com.etheller.warsmash.viewer5.handlers.w3x.SplatModel(gl,null,new java.util.ArrayList<>(),new float[]{0,0},null,false,false,false,false);
  splat.dispose();splat.dispose();check(calls.get("glDeleteBuffer")==6,"Empty splat owns no buffers");
  System.out.println("PASS: exactly-once GL data texture, client/cliff buffers, shadow framebuffer and empty splat disposal");
 }
 static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
