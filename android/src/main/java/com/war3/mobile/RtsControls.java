package com.war3.mobile;

import android.app.Activity;
import android.graphics.Rect;
import android.view.*;
import android.widget.*;
import com.badlogic.gdx.*;

/** Small in-app controls; no overlay permission or accessibility injection. */
final class RtsControls {
 private final Activity activity;
 private final View gameView;
 private LinearLayout toolbar;
 private Button rightButton;
 private boolean rightArmed, rightGesture;
 RtsControls(Activity activity,View gameView){this.activity=activity;this.gameView=gameView;}
 void attach(){
  toolbar=new LinearLayout(activity);toolbar.setOrientation(LinearLayout.HORIZONTAL);toolbar.setBackgroundColor(0x99101010);
  rightButton=button("右键:关");rightButton.setOnClickListener(v->{rightArmed=!rightArmed;rightButton.setText(rightArmed?"点目标移动":"右键:关");});
  button("地图").setOnClickListener(v->new MapPicker(activity,new java.io.File(activity.getFilesDir(),"War3")).show());
  key("A",Input.Keys.A);key("停止",Input.Keys.S);key("F1",Input.Keys.F1);key("Esc",Input.Keys.ESCAPE);
  FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
  activity.addContentView(toolbar,p);
 }
 private Button button(String label){Button b=new Button(activity);b.setText(label);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);toolbar.addView(b,new LinearLayout.LayoutParams(-2,-2));return b;}
 private void key(String label,int code){button(label).setOnClickListener(v->Gdx.app.postRunnable(()->{InputProcessor p=Gdx.input.getInputProcessor();if(p!=null){p.keyDown(code);p.keyUp(code);}}));}
 boolean intercept(MotionEvent event){
  if(toolbar==null)return false;
  Rect bounds=new Rect();toolbar.getGlobalVisibleRect(bounds);
  int action=event.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){rightGesture=rightArmed&&!bounds.contains((int)event.getRawX(),(int)event.getRawY());}
  if(!rightGesture)return false;
  if(action==MotionEvent.ACTION_UP){
   int[] origin=new int[2];gameView.getLocationOnScreen(origin);
   final int x=Math.round((event.getRawX()-origin[0])*Gdx.graphics.getWidth()/Math.max(1,gameView.getWidth()));
   final int y=Math.round((event.getRawY()-origin[1])*Gdx.graphics.getHeight()/Math.max(1,gameView.getHeight()));
   Gdx.app.postRunnable(()->{InputProcessor p=Gdx.input.getInputProcessor();if(p!=null){p.mouseMoved(x,y);boolean down=p.touchDown(x,y,0,Input.Buttons.RIGHT);boolean up=p.touchUp(x,y,0,Input.Buttons.RIGHT);Gdx.app.log("War3Native","RIGHT_TAP x="+x+" y="+y+" handled="+down+"/"+up);}});
   rightGesture=false;rightArmed=false;rightButton.setText("右键:关");
  }else if(action==MotionEvent.ACTION_CANCEL){rightGesture=false;}
  return true;
 }
}
