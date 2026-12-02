package com.war3.mobile;

import android.app.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import com.badlogic.gdx.*;
import com.etheller.warsmash.WarsmashGdxMenuScreen;

/** App-native map browser; lists only deployed files and never implies compatibility. */
public final class MapPicker {
 private final Activity activity;
 private final File game;
 public MapPicker(Activity activity,File game){this.activity=activity;this.game=game;}
 public void show(){
  if(!isMenu()){Toast.makeText(activity,"请先退出当前对局，再选择地图",Toast.LENGTH_LONG).show();return;}
  ArrayList<String> paths=new ArrayList<>();collect(new File(game,"Maps"),paths);Collections.sort(paths,String.CASE_INSENSITIVE_ORDER);
  if(paths.isEmpty()){new AlertDialog.Builder(activity).setTitle("暂无地图").setMessage("请使用部署脚本的 -Maps melee、all 或列表文件导入地图。仅显示已部署文件，未测试地图不保证兼容。").setPositiveButton("确定",null).show();return;}
  LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);
  TextView note=new TextView(activity);note.setText("已部署 "+paths.size()+" 张；列出不代表兼容。可搜索名称或目录。");content.addView(note);
  EditText search=new EditText(activity);search.setSingleLine();search.setHint("搜索地图");content.addView(search);
  ListView list=new ListView(activity);ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_list_item_1,paths);list.setAdapter(adapter);content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("选择单人地图").setView(content).setNegativeButton("取消",null).create();
  search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){adapter.getFilter().filter(s);}public void afterTextChanged(android.text.Editable e){}});
  list.setOnItemClickListener((parent,view,index,id)->{String path=adapter.getItem(index);dialog.dismiss();Gdx.app.postRunnable(()->{
   ApplicationListener listener=Gdx.app.getApplicationListener();if(listener instanceof Game&&((Game)listener).getScreen() instanceof WarsmashGdxMenuScreen){Gdx.app.log("War3Native","MAP_REQUESTED picker "+path);((WarsmashGdxMenuScreen)((Game)listener).getScreen()).startMap(path);}
  });});
  dialog.show();dialog.getWindow().setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*0.75),(int)(activity.getResources().getDisplayMetrics().heightPixels*0.8));
 }
 private boolean isMenu(){ApplicationListener listener=Gdx.app.getApplicationListener();return listener instanceof Game&&((Game)listener).getScreen() instanceof WarsmashGdxMenuScreen;}
 private void collect(File directory,List<String> paths){File[] files=directory.listFiles();if(files==null)return;for(File file:files){if(file.isDirectory())collect(file,paths);else {String name=file.getName().toLowerCase(Locale.ROOT);if(name.endsWith(".w3x")||name.endsWith(".w3m"))paths.add(game.toURI().relativize(file.toURI()).getPath());}}}
}
