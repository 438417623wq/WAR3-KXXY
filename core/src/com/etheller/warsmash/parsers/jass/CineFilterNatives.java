package com.etheller.warsmash.parsers.jass;

import java.util.List;
import com.etheller.interpreter.ast.function.JassNativeManager;
import com.etheller.interpreter.ast.value.*;
import com.etheller.interpreter.ast.value.visitor.*;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.CineFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.*;

public final class CineFilterNatives {
    private CineFilterNatives() { }
    public static void register(JassNativeManager natives,War3MapViewer viewer) {
        CineFilter filter=viewer.getCineFilter();
        natives.createNative("SetCineFilterTexture",(a,g,t)->{filter.setTexture(a.get(0).visit(StringJassValueVisitor.getInstance()));return null;});
        natives.createNative("SetCineFilterTexMapFlags",(a,g,t)->{filter.setFlags(a.get(0).visit(ObjectJassValueVisitor.<CTexMapFlags>getInstance()));return null;});
        natives.createNative("SetCineFilterBlendMode",(a,g,t)->{filter.setBlendMode(a.get(0).visit(ObjectJassValueVisitor.<CBlendMode>getInstance()));return null;});
        natives.createNative("SetCineFilterStartUV",(a,g,t)->{filter.setStartUV(real(a,0),real(a,1),real(a,2),real(a,3));return null;});
        natives.createNative("SetCineFilterEndUV",(a,g,t)->{filter.setEndUV(real(a,0),real(a,1),real(a,2),real(a,3));return null;});
        natives.createNative("SetCineFilterStartColor",(a,g,t)->{filter.setStartColor(integer(a,0),integer(a,1),integer(a,2),integer(a,3));return null;});
        natives.createNative("SetCineFilterEndColor",(a,g,t)->{filter.setEndColor(integer(a,0),integer(a,1),integer(a,2),integer(a,3));return null;});
        natives.createNative("SetCineFilterDuration",(a,g,t)->{filter.setDuration(real(a,0));return null;});
        natives.createNative("DisplayCineFilter",(a,g,t)->{filter.display(a.get(0).visit(BooleanJassValueVisitor.getInstance()),viewer.simulation.getGameTurnTick());return null;});
        natives.createNative("IsCineFilterDisplayed",(a,g,t)->BooleanJassValue.of(filter.isDisplaying()));
    }
    private static float real(List<JassValue> values,int i){return values.get(i).visit(RealJassValueVisitor.getInstance()).floatValue();}
    private static int integer(List<JassValue> values,int i){return values.get(i).visit(IntegerJassValueVisitor.getInstance());}
}
