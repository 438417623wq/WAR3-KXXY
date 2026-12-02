package com.war3.mobile;

import android.os.Bundle;
import android.widget.TextView;
import java.io.*;
import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.backends.android.*;
import com.etheller.warsmash.*;
import com.etheller.warsmash.units.*;
import com.etheller.warsmash.util.*;
import com.etheller.warsmash.viewer5.*;
import com.etheller.warsmash.viewer5.gl.*;
import com.war3.mobile.controls.ControlOverlayManager;

public class AndroidLauncher extends AndroidApplication {
 private ControlOverlayManager controls;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  try {
   File root=getFilesDir();if(root==null)throw new IOException("App data storage unavailable");
   if(!GameStorage.ready(GameStorage.preferredGameDir(this))){
    android.content.Intent launcher=new android.content.Intent(this,LauncherActivity.class);
    launcher.putExtra(LauncherActivity.EXTRA_STAY_IN_LAUNCHER,true);
    startActivity(launcher);finish();return;
   }
   File game=GameStorage.resolve(this);
   File resources=new File(root,"engine");resources.mkdirs();copyAssets("",resources);
   StringBuilder ini=new StringBuilder("[DataSources]\nCount=6\n");int i=0;
   for(String name:new String[]{"war3.mpq","War3x.mpq","War3xLocal.mpq","war3patch.mpq"})ini.append(String.format(java.util.Locale.ROOT,"Type%02d=MPQ\nPath%02d=\"%s\"\n",i,i++,new File(game,name).getAbsolutePath()));
   ini.append("Type04=Folder\nPath04=\"").append(resources).append("\"\nType05=Folder\nPath05=\"").append(game).append("\"\n");
   ini.append("[GamingNetwork]\nServer=warsmash.net\n[Emulator]\nMaxPlayers=16\nGameVersion=1\nCatchCursor=0\nInputHotkeyMode=1\n");
   DataTable config=new DataTable(StringBundle.EMPTY);config.readTXT(new ByteArrayInputStream(ini.toString().getBytes("UTF-8")),true);
   WarsmashConstants.loadConstants(config.get("Emulator"),config);
   AndroidApplicationConfiguration options=new AndroidApplicationConfiguration();options.useGL30=true;options.useImmersiveMode=true;options.useAccelerometer=false;options.useCompass=false;
   initialize(new WarsmashGdxMultiScreenGame(){@Override public void create(){
    // Load persisted settings first: it pushes music/sound/video flags into
    // WarsmashConstants before any screen or map is constructed.
    GameSettings.get();
    if(BuildConfig.DEBUG && getIntent().getBooleanExtra("glProfile",false)) {
     com.badlogic.gdx.graphics.profiling.GLProfiler profiler=new com.badlogic.gdx.graphics.profiling.GLProfiler(Gdx.graphics);
     profiler.setListener(RenderDiagnostics::glError);profiler.enable();
     android.util.Log.i("War3Native","GL_PROFILE_ENABLED");
    }
    if(BuildConfig.DEBUG && getIntent().getBooleanExtra("dumpShaders",false))System.setProperty("warsmash.diag.shaders","true");
    if(BuildConfig.DEBUG && getIntent().hasExtra("dumpTexture"))System.setProperty("warsmash.diag.texture",getIntent().getStringExtra("dumpTexture"));
    if(BuildConfig.DEBUG && getIntent().getBooleanExtra("stormProbe",false)) {
     try {
      String report=com.etheller.warsmash.datasources.StormProbe.inspect(new File(game,"war3patch.mpq").getAbsolutePath());
      Gdx.files.local("diag/mpq/storm-probe.txt").writeString(report,false,"UTF-8");
      android.util.Log.i("War3Native","STORM_PROBE_OK "+report);
     }catch(Exception e){android.util.Log.e("War3Native","STORM_PROBE_FAILED",e);}
    }
    if(BuildConfig.DEBUG && getIntent().getBooleanExtra("heapDump",false))System.setProperty("warsmash.diag.heap","true");
    int lifecycleCycles=BuildConfig.DEBUG?getIntent().getIntExtra("lifecycleCycles",0):0;
    if(lifecycleCycles<0||lifecycleCycles>10)throw new IllegalArgumentException("lifecycleCycles must be 0..10");
    if(lifecycleCycles>0){
     String lifecycleMap=getIntent().getStringExtra("map");
     if(lifecycleMap==null||lifecycleMap.isEmpty())throw new IllegalArgumentException("Lifecycle probe requires explicit map");
     System.setProperty("warsmash.probe.cycles",Integer.toString(lifecycleCycles));
     System.setProperty("warsmash.probe.map",lifecycleMap);
     // Preserve prior probe evidence; caller must use a fresh process and export
     // or clear only diagnostics before starting a new acceptance run.
     if(Gdx.files.local("diag/lifecycle/cycles.jsonl").exists())throw new IllegalStateException("Prior lifecycle evidence exists; export before a fresh run");
     android.util.Log.i("War3Lifecycle","ANDROID_CYCLES_REQUESTED "+lifecycleCycles);
    }
    System.setProperty("warsmash.mpq.backend","storm");
    installExtensions();
    WarsmashGdxMenuScreen menu=new WarsmashGdxMenuScreen(config,this);
    setScreen(menu);
    android.util.Log.i("War3Native","MENU_READY renderer="+Gdx.gl.glGetString(GL20.GL_RENDERER));
    String map=getIntent().getStringExtra("map");
    if(map!=null&&!map.isEmpty()){menu.startMap(map);android.util.Log.i("War3Native","MAP_REQUESTED "+map);}
   }},options);
   installNativeTextInput();
   getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   controls=new ControlOverlayManager(this,((AndroidGraphics)getGraphics()).getView(),game);
   controls.attach();
  }catch(Exception e){android.util.Log.e("War3Native","Startup failed",e);initialize(new ApplicationAdapter(){},new AndroidApplicationConfiguration());TextView error=new TextView(this);error.setText("原生引擎初始化失败\n"+e.toString()+"\n请部署 MPQ 到应用 War3 目录后重新启动。");error.setTextColor(0xffffffff);error.setPadding(32,32,32,32);setContentView(error);}
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
  if(controls!=null)controls.onActivityResult(requestCode,resultCode,data);
  super.onActivityResult(requestCode,resultCode,data);
 }
 @Override public void onDestroy(){if(controls!=null)controls.detach();super.onDestroy();}
 private void copyAssets(String path,File dest)throws IOException {
  String[] names=getAssets().list(path);if(names!=null&&names.length>0){dest.mkdirs();for(String name:names)copyAssets(path.isEmpty()?name:path+"/"+name,new File(dest,name));}
  else {if(dest.isFile())return;dest.getParentFile().mkdirs();try(InputStream in=getAssets().open(path);OutputStream out=new FileOutputStream(dest)){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
 }
 private void installExtensions(){
  AudioFactory.setBackend(new AudioFactory.Backend(){
   public Sound sound(com.badlogic.gdx.files.FileHandle source){return com.etheller.warsmash.portable.MobileAudio.newSound(source);}
   public com.badlogic.gdx.audio.Music music(com.badlogic.gdx.files.FileHandle source){return com.etheller.warsmash.portable.MobileAudio.newMusic(source);}
  });
  Extensions.angleInstancedArrays=new ANGLEInstancedArrays(){public void glVertexAttribDivisorANGLE(int i,int d){Gdx.gl30.glVertexAttribDivisor(i,d);}public void glDrawElementsInstancedANGLE(int m,int c,int t,int o,int n){Gdx.gl30.glDrawElementsInstanced(m,c,t,o,n);}public void glDrawArraysInstancedANGLE(int m,int f,int c,int n){Gdx.gl30.glDrawArraysInstanced(m,f,c,n);}};
  Extensions.wireframeExtension=(face,mode)->{};
  Extensions.dynamicShadowExtension=new DynamicShadowExtension(){public void glFramebufferTexture(int t,int a,int texture,int level){Gdx.gl30.glFramebufferTexture2D(t,a,GL20.GL_TEXTURE_2D,texture,level);}public void glDrawBuffer(int mode){java.nio.IntBuffer b=java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();b.put(mode).flip();Gdx.gl30.glDrawBuffers(1,b);}};
  Extensions.audio=new AudioExtension(){public AudioContext createContext(boolean world){return new AudioContext(AudioContext.Listener.DO_NOTHING,new AudioDestination(){});}public float getDuration(Sound sound){return 1f;}public long play(Sound sound,float volume,float pitch,float x,float y,float z,boolean spatial,float max,float ref,boolean looping){
   final com.etheller.warsmash.util.GameSettings settings=com.etheller.warsmash.util.GameSettings.get();
   final float effective=volume;
   return looping?sound.loop(effective,pitch,0):sound.play(effective,pitch,0);}};
 }

 /** Native single-line text prompt used by the save-game panel (Chinese IME friendly). */
 private void installNativeTextInput(){
  NativeTextInput.install(new NativeTextInput.Provider(){
   @Override public void prompt(final String title,final String message,final String initialText,final java.util.function.Consumer<String> onText){
    runOnUiThread(new Runnable(){@Override public void run(){
     final android.widget.EditText input=new android.widget.EditText(AndroidLauncher.this);
     input.setSingleLine(true);
     input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
     input.setText(initialText==null?"":initialText);
     input.setSelection(input.getText().length());
     new android.app.AlertDialog.Builder(AndroidLauncher.this).setTitle(title).setMessage(message).setView(input)
      .setPositiveButton("确定",new android.content.DialogInterface.OnClickListener(){@Override public void onClick(android.content.DialogInterface dialog,int which){
       final String value=input.getText().toString().trim();
       if(!value.isEmpty())Gdx.app.postRunnable(new Runnable(){@Override public void run(){onText.accept(value);}});
      }}).setNegativeButton("取消",null).show();
    }});
   }
  });
 }
}
