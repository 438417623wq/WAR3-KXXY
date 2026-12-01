package com.etheller.warsmash.viewer5.gl;

/** Shared shader bodies are modern GLSL. Only the target preamble is selected here. */
public final class ShaderDialect {
    private ShaderDialect() {}
    public static String source(String body, boolean gles) {
        StringBuilder clean=new StringBuilder(body.length()+256);
        for(String line:body.split("\n",-1)) {
            if(!line.trim().startsWith("#version"))clean.append(line).append('\n');
        }
        String preamble=gles ? "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\nprecision highp samplerCube;\nprecision highp sampler2DArray;\nprecision highp sampler2DShadow;\nprecision highp usampler2D;\n" : "#version 330 core\n";
        return preamble+clean;
    }
}
