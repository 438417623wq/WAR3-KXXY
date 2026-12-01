package com.etheller.warsmash.portable;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;
import java.util.*;
/** Share the same font face/glyph cache across retained menu and battle UI. GL-thread only. */
public final class MobileFontPool {
 private static final Map<String,Entry> entries=new HashMap<>();
 private static final class Entry {final FontGeneratorHolder holder;int refs=1;Entry(FontGeneratorHolder holder){this.holder=holder;}}
 public static FontGeneratorHolder acquire(FileHandle source){
  FileHandle file=MobileFiles.font(source);String key=file.path();Entry entry=entries.get(key);
  if(entry==null){entry=new Entry(new FontGeneratorHolder(new FreeTypeFontGenerator(file)));entries.put(key,entry);}else entry.refs++;
  return entry.holder;
 }
 public static void release(FontGeneratorHolder holder){
  Iterator<Map.Entry<String,Entry>> it=entries.entrySet().iterator();while(it.hasNext()){Entry e=it.next().getValue();if(e.holder==holder){if(--e.refs==0){it.remove();holder.dispose();}return;}}
  throw new IllegalStateException("Font released without ownership");
 }
}
