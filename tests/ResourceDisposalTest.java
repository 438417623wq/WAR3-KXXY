import java.io.*;
import com.etheller.warsmash.viewer5.*;

public final class ResourceDisposalTest {
 static final class Owned extends Resource {
  int releases,loads;
  Owned(){super(null,"test",null,"fixture");}
  protected void load(InputStream input,Object options){loads++;}
  protected void lateLoad(){}
  protected void error(Exception error){throw new AssertionError(error);}
  protected void disposeResource(){releases++;}
 }
 static final class Handle implements com.badlogic.gdx.utils.Disposable {int disposed;public void dispose(){disposed++;}}
 public static void main(String[] args){
  Owned owned=new Owned();owned.loadData(null,null);check(owned.ok&&owned.loads==1,"Loaded fixture");owned.dispose();owned.dispose();check(owned.releases==1&&!owned.ok&&owned.isDisposed(),"Dispose exactly once");
  boolean rejected=false;try{owned.loadData(null,null);}catch(IllegalStateException expected){rejected=true;}check(rejected,"Disposed resource cannot reload");
  Handle handle=new Handle();GenericResource generic=new GenericResource(null,null,null,"sound",input->handle);generic.loadData(null,null);generic.dispose();generic.dispose();check(handle.disposed==1&&generic.data==null,"Generic payload releases once and clears reference");
  GenericResource parsed=new GenericResource(null,null,null,"table",input->"immutable parsed data");parsed.loadData(null,null);parsed.dispose();check(parsed.data==null,"Non-disposable parsed data clears");
  System.out.println("PASS: resource exactly-once disposal, use-after-dispose rejection, generic payload ownership");
 }
 static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
