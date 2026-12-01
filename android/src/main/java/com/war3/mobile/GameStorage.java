package com.war3.mobile;

import android.content.Context;
import java.io.*;
import java.util.Arrays;

/** Shared storage policy for launcher, picker and deployment. Never deletes old data. */
final class GameStorage {
 static final String[] CORE={"war3.mpq","War3x.mpq","War3xLocal.mpq","war3patch.mpq"};
 private GameStorage(){}
 static File external(Context context){File base=context.getExternalFilesDir(null);return base==null?null:new File(base,"War3");}
 static boolean ready(File directory){
  if(directory==null||!directory.isDirectory())return false;
  for(String name:CORE){File file=new File(directory,name);if(!file.isFile()||file.length()==0)return false;
   // Shell-created external folders may exist but still be unreadable to this UID.
   try(InputStream input=new FileInputStream(file)){if(input.read()<0)return false;}catch(IOException e){return false;}
  }
  return true;
 }
 static File resolve(Context context)throws IOException {
  File external=external(context),legacy=new File(context.getFilesDir(),"War3");
  if(ready(external))return external;
  if(ready(legacy))return legacy;
  String location=external==null?legacy.getAbsolutePath():external.getAbsolutePath();
  throw new IOException("未找到完整可读的游戏素材。请部署四个 MPQ 到："+location+"。旧私有目录仍保留，可继续使用。");
 }
}
