package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Diagnostic evidence must never mask the original renderer failure. */
public final class RenderDiagnostics {
    private static String activeShader = "none";
    private static int errors;
    private RenderDiagnostics() {}
    private static final java.util.Map<com.badlogic.gdx.graphics.glutils.ShaderProgram,String> shaderNames = new java.util.WeakHashMap<>();
    public static void bind(com.badlogic.gdx.graphics.glutils.ShaderProgram program) {
        activeShader = program == null ? "none" : shaderNames.getOrDefault(program,"unregistered");
    }
    public static String getActiveShader() { return activeShader; }
    public static int getErrorCount() { return errors; }
    public static void glError(int error) {
        errors++;
        if (errors <= 40 || errors % 1000 == 0) {
            Gdx.app.error("War3GL", "error=" + error + " shader=" + activeShader + " count=" + errors,
                    new RuntimeException("GL call stack"));
        }
    }
    public static void shader(String beforeVertex, String beforeFragment, String vertex, String fragment,
            com.badlogic.gdx.graphics.glutils.ShaderProgram program, String infoLog, boolean compiled) {
        try {
            String shaderHash = digest(vertex + "\n" + fragment);
            shaderNames.put(program,shaderHash);
            if (compiled && !Boolean.getBoolean("warsmash.diag.shaders")) return;
            FileHandle dir = Gdx.files.local("diag/shaders/" + shaderHash);
            dir.mkdirs();
            dir.child("before.vert").writeString(beforeVertex, false, "UTF-8");
            dir.child("before.frag").writeString(beforeFragment, false, "UTF-8");
            dir.child("after.vert").writeString(vertex, false, "UTF-8");
            dir.child("after.frag").writeString(fragment, false, "UTF-8");
            dir.child("compile.log").writeString("compiled=" + compiled + "\n" + infoLog, false, "UTF-8");
        } catch (Exception e) { Gdx.app.error("War3Diag", "Cannot save shader evidence", e); }
    }
    private static String digest(String value) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result=new StringBuilder();
        for(int i=0;i<12;i++)result.append(String.format(java.util.Locale.ROOT,"%02x",bytes[i]&255));
        return result.toString();
    }
}
