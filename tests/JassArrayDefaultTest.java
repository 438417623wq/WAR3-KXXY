import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
public final class JassArrayDefaultTest {
 public static void main(String[] args){
  HandleJassType unit=new HandleJassType(null,"unit");ArrayJassValue handles=new ArrayJassValue(new ArrayJassType(unit));
  for(int index:new int[]{0,1,8191}){JassValue value=handles.get(index);if(value==null||value.visit(JassTypeGettingValueVisitor.getInstance())!=unit||value.visit(ObjectJassValueVisitor.getInstance())!=null)throw new AssertionError("Typed default handle "+index);}
  ArrayJassValue integers=new ArrayJassValue(new ArrayJassType(JassType.INTEGER));if(integers.get(0)!=IntegerJassValue.ZERO)throw new AssertionError("Integer default changed");
  ArrayJassValue booleans=new ArrayJassValue(new ArrayJassType(JassType.BOOLEAN));if(booleans.get(0)!=BooleanJassValue.FALSE)throw new AssertionError("Boolean default changed");
  handles.set(null,4,null);if(handles.get(4)==null)throw new AssertionError("Explicit null assignment");
  System.out.println("PASS: nullable arrays use typed-null defaults, primitive zero/false unchanged, explicit null remains typed");
 }
}
