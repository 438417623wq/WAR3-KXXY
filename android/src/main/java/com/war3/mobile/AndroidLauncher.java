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
import com.etheller.warsmash.android.RtsOverlayHost;

public class AndroidLauncher extends AndroidApplication {
 private RtsOverlayHost rtsOverlay;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  // Read before the layer is built: the touch router takes its logging flag at construction.
  if(BuildConfig.DEBUG&&getIntent().getBooleanExtra("touchDebug",false))System.setProperty("warsmash.diag.touch","true");
  try {
   File root=getFilesDir();if(root==null)throw new IOException("App data storage unavailable");
   File preferred=GameStorage.preferredGameDir(this);
   if(!GameStorage.ready(preferred)){
    // Say why instead of silently bouncing to the launcher: an unreadable directory here looks
    // exactly like a crash from the outside, and the old build shipped no log at all.
    android.util.Log.w("War3Native","GAME_DATA_NOT_READY dir="+preferred
     +" external="+GameStorage.external(this)+"(ready="+GameStorage.ready(GameStorage.external(this))+")"
     +" legacy="+GameStorage.legacy(this)+"(ready="+GameStorage.ready(GameStorage.legacy(this))+")");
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
    // Debug-only bridge from `am start -e <key> ...` to the engine's existing diag system properties.
    // The glue/menu UI is drawn with GL, so adb `input tap` cannot address its widgets reliably; these
    // switches let the acceptance runs drive the real code paths and screenshot the result.
    if(BuildConfig.DEBUG){
     System.clearProperty("warsmash.diag.scenario");
     String scenarioName=getIntent().getStringExtra("scenario");
     if(scenarioName!=null&&!scenarioName.isEmpty()){
      if(!scenarioName.matches("[a-z0-9-]+"))throw new IllegalArgumentException("Invalid scenario name");
      File scenarioFile=new File(root,"diag/scenario-input/"+scenarioName+".json");
      if(!scenarioFile.isFile())throw new IllegalArgumentException("Scenario file not found: "+scenarioName);
      System.setProperty("warsmash.diag.scenario",scenarioFile.getAbsolutePath());
     }
     String optionsPage=getIntent().getStringExtra("diagOptionsPage");
     if(optionsPage!=null&&!optionsPage.isEmpty())System.setProperty("warsmash.diag.optionsPage",optionsPage);
     if(getIntent().getBooleanExtra("openMainMenuOptions",false))System.setProperty("warsmash.diag.openMainMenuOptions","true");
     if(getIntent().getBooleanExtra("openLoadSavedScreen",false))System.setProperty("warsmash.diag.openLoadSavedScreen","true");
     if(getIntent().getBooleanExtra("dumpOptionsFrames",false))System.setProperty("warsmash.diag.dumpOptionsFrames","true");
     String toggleOption=getIntent().getStringExtra("toggleOption");
     if(toggleOption!=null&&!toggleOption.isEmpty())System.setProperty("warsmash.diag.toggleOption",toggleOption);
     if(getIntent().getBooleanExtra("commitOptions",false))System.setProperty("warsmash.diag.commitOptions","true");
     if(getIntent().getBooleanExtra("holdOptions",false))System.setProperty("warsmash.diag.holdOptions","true");
     String loadSaveName=getIntent().getStringExtra("loadSaveName");
     if(loadSaveName!=null&&!loadSaveName.isEmpty())System.setProperty("warsmash.diag.loadSaveName",loadSaveName);
     if(getIntent().getBooleanExtra("holdLoadScreen",false))System.setProperty("warsmash.diag.holdLoadScreen","true");
     String openEscMenuAt=getIntent().getStringExtra("openEscMenuAtTick");
     if(openEscMenuAt!=null&&!openEscMenuAt.isEmpty())System.setProperty("warsmash.diag.openEscMenuAtTick",openEscMenuAt);
     if(getIntent().getBooleanExtra("touchDebug",false))System.setProperty("warsmash.diag.touch","true");
    }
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
    MemoryState.note(AndroidLauncher.this,"engine start");
    WarsmashGdxMenuScreen menu=new WarsmashGdxMenuScreen(config,this);
    setScreen(menu);
    android.util.Log.i("War3Native","MENU_READY renderer="+Gdx.gl.glGetString(GL20.GL_RENDERER));
    MemoryState.note(AndroidLauncher.this,"menu ready");
    String map=getIntent().getStringExtra("map");
    if(map!=null&&!map.isEmpty()){
     MemoryState.resetPeak();
     MemoryState.note(AndroidLauncher.this,"map load start "+map);
     menu.startMap(map);
     android.util.Log.i("War3Native","MAP_REQUESTED "+map);
    }
   }},options);
   installNativeTextInput();
   getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   rtsOverlay=new RtsOverlayHost(this);
   rtsOverlay.install();
  }catch(Exception e){android.util.Log.e("War3Native","Startup failed",e);initialize(new ApplicationAdapter(){},new AndroidApplicationConfiguration());TextView error=new TextView(this);error.setText("原生引擎初始化失败\n"+e.toString()+"\n请部署 MPQ 到应用 War3 目录后重新启动。");error.setTextColor(0xffffffff);error.setPadding(32,32,32,32);setContentView(error);}
 }
 /** The floating layer decides which finger is its own; every other one is handed to the game. */
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
  if(System.getProperty("warsmash.diag.touch")!=null&&event.getActionMasked()!=android.view.MotionEvent.ACTION_MOVE)
   android.util.Log.i("War3RtsOverlay","DISPATCH action="+event.getActionMasked()+" tool="+event.getToolType(0));
  if(rtsOverlay!=null&&rtsOverlay.handleTouch(event))return true;
  return super.dispatchTouchEvent(event);
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
  if(rtsOverlay!=null)rtsOverlay.onActivityResult(requestCode,resultCode,data);
  super.onActivityResult(requestCode,resultCode,data);
 }
 @Override public void onDestroy(){if(rtsOverlay!=null)rtsOverlay.detach();MemoryState.note(this,"engine destroy");super.onDestroy();}
 @Override protected void onPause(){MemoryState.note(this,"activity paused");super.onPause();}
 @Override protected void onResume(){super.onResume();MemoryState.note(this,"activity resumed");}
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
