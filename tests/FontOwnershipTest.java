import java.lang.reflect.*;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.graphics.g2d.freetype.*;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.*;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;

public final class FontOwnershipTest {
 static class FakeFont extends BitmapFont {
  int releases;
  FakeFont(){super(new BitmapFontData(),new TextureRegion(),false);}
  @Override public void dispose(){releases++;}
 }
 public static void main(String[] args)throws Exception {
  FreeTypeFontGenerator generator=new FreeTypeFontGenerator(new FileHandle(args[0]));
  FontGeneratorHolder holder=new FontGeneratorHolder(generator);Field cache=FontGeneratorHolder.class.getDeclaredField("sizeToFont");cache.setAccessible(true);
  @SuppressWarnings("unchecked") IntMap<BitmapFont> fonts=(IntMap<BitmapFont>)cache.get(holder);
  FakeFont first=new FakeFont(),second=new FakeFont();fonts.put(20,first);fonts.put(21,first);fonts.put(32,second);
  holder.dispose();holder.dispose();
  if(first.releases!=1||second.releases!=1||fonts.size!=0)throw new AssertionError("Font atlas lifetime/dedup");
  boolean rejected=false;try{holder.generateFont(new FreeTypeFontGenerator.FreeTypeFontParameter());}catch(IllegalStateException e){rejected=true;}
  if(!rejected)throw new AssertionError("Disposed face accepted generation");
  System.out.println("PASS: actual native font face cleanup, deduplicated cached atlas ownership, cache clear, repeated dispose and reuse rejection");
 }
}
