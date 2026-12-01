package com.etheller.warsmash.portable;
import android.graphics.Bitmap;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;

/** Explicit path filter only; disabled in ordinary launches. */
public final class TextureDiagnostics {
 private static final Set<String> dumped=new HashSet<>();
 public static void dump(String path,BufferedImage image){
  String filter=System.getProperty("warsmash.diag.texture","");
  if(filter.isEmpty()||!path.toLowerCase(java.util.Locale.ROOT).contains(filter.toLowerCase(java.util.Locale.ROOT))||dumped.contains(path))return;
  Bitmap bitmap=null;
  try {
   FileHandle file=Gdx.files.local("diag/textures/"+Integer.toHexString(path.hashCode())+".png");file.parent().mkdirs();
   bitmap=Bitmap.createBitmap(image.getWidth(),image.getHeight(),Bitmap.Config.ARGB_8888);
   bitmap.setPixels(image.getRGB(0,0,image.getWidth(),image.getHeight(),null,0,image.getWidth()),0,image.getWidth(),0,0,image.getWidth(),image.getHeight());
   try(OutputStream output=file.write(false)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))throw new java.io.IOException("PNG encoder failed");}
   try(OutputStream raw=file.sibling(file.nameWithoutExtension()+".rgba").write(false)){
    byte[] row=new byte[image.getWidth()*4];
    for(int y=0;y<image.getHeight();y++){for(int x=0;x<image.getWidth();x++){int v=image.getRGB(x,y),p=x*4;row[p]=(byte)(v>>>16);row[p+1]=(byte)(v>>>8);row[p+2]=(byte)v;row[p+3]=(byte)(v>>>24);}raw.write(row);}
   }
   file.sibling(file.nameWithoutExtension()+".txt").writeString(path,false,"UTF-8");dumped.add(path);
  }catch(Exception e){Gdx.app.error("War3Diag","Texture dump failed: "+path,e);}finally{if(bitmap!=null)bitmap.recycle();}
 }
}
