package com.etheller.warsmash.portable;
/** Compatibility wrapper: shader arithmetic and interfaces live in shared source. */
public final class GLESShader {
 private GLESShader() {}
 public static String convert(String src,boolean fragment){return com.etheller.warsmash.viewer5.gl.ShaderDialect.source(src,true);}
}
