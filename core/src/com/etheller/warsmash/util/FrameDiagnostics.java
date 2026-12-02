package com.etheller.warsmash.util;

import java.nio.*;
import java.util.*;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.profiling.GLProfiler;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Optional per-frame evidence. A disabled instance never installs a GL interceptor. */
public final class FrameDiagnostics {
    private final SortedSet<Integer> ticks = new TreeSet<>();
    private final StringBuilder states = new StringBuilder();
    private GLProfiler profiler;
    private int target = -1;
    private int frameTick;
    public FrameDiagnostics() {
        String value = System.getProperty("warsmash.diag.frameTicks", "");
        for (String piece : value.split(",")) if (!piece.trim().isEmpty()) ticks.add(Integer.parseInt(piece.trim()));
    }
    private static FrameDiagnostics active;
    public static void scene(String stage, com.etheller.warsmash.viewer5.Scene scene) {
        if(active!=null && active.target>=0) active.mark(stage+" scene="+System.identityHashCode(scene)+" show="+scene.show+" alpha="+scene.alpha+" rect="+scene.camera.rect);
    }
    public void begin(int tick) {
        if (ticks.isEmpty()) return;
        active=this;
        if (profiler == null) {
            profiler = new GLProfiler(Gdx.graphics);
            profiler.setListener(RenderDiagnostics::glError);
            profiler.enable();
        }
        profiler.reset(); states.setLength(0); frameTick=tick;
        target = tick >= ticks.first() ? ticks.first() : -1;
        if(target >= 0) mark("frameBegin");
    }
    public void mark(String pass) {
        if(target < 0) return;
        states.append("pass=").append(pass).append(" tick=").append(frameTick)
            .append(" drawCalls=").append(profiler.getDrawCalls()).append(" glCalls=").append(profiler.getCalls())
            .append(" shaderSwitches=").append(profiler.getShaderSwitches()).append(" textureBindings=").append(profiler.getTextureBindings())
            .append(" centerRGBA=").append(centerPixel())
            .append(" window=").append(windowState())
            .append(" program=").append(integer(GL20.GL_CURRENT_PROGRAM))
            .append(" viewport=").append(integers(GL20.GL_VIEWPORT,4))
            .append(" scissor=").append(Gdx.gl.glIsEnabled(GL20.GL_SCISSOR_TEST))
            .append(" scissorBox=").append(integers(GL20.GL_SCISSOR_BOX,4))
            .append(" blend=").append(Gdx.gl.glIsEnabled(GL20.GL_BLEND))
            .append(" depth=").append(Gdx.gl.glIsEnabled(GL20.GL_DEPTH_TEST))
            .append(" cull=").append(Gdx.gl.glIsEnabled(GL20.GL_CULL_FACE))
            .append(" fbo=").append(integer(GL20.GL_FRAMEBUFFER_BINDING))
            .append(" clearColor=").append(floats(GL20.GL_COLOR_CLEAR_VALUE,4))
            .append(" screen=").append(Gdx.graphics.getWidth()).append('x').append(Gdx.graphics.getHeight())
            .append(" backBuffer=").append(Gdx.graphics.getBackBufferWidth()).append('x').append(Gdx.graphics.getBackBufferHeight())
            .append('\n');
    }
    public void end(War3MapViewer viewer) {
        if(target < 0) return;
        mark("frameEnd");
        FileHandle directory=Gdx.files.local("diag/frames"); directory.mkdirs();
        String name="tick-"+target+"-actual-"+viewer.simulation.getGameTurnTick();
        if(directory.child(name+".log").exists()) name+="-"+System.nanoTime();
        Pixmap image=com.badlogic.gdx.utils.ScreenUtils.getFrameBufferPixmap(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        try {
            int min=255,max=0;
            for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++) {
                int rgba=image.getPixel(x,y);
                int r=rgba>>>24,g=(rgba>>>16)&255,b=(rgba>>>8)&255;
                min=Math.min(min,Math.min(r,Math.min(g,b)));max=Math.max(max,Math.max(r,Math.max(g,b)));
            }
            states.append("RGB_EXTREMA min=").append(min).append(" max=").append(max).append('\n');
            states.append(RuntimeStateProbe.describe()).append('\n');
            if(viewer.worldScene.camera!=null) {
                states.append("cameraMVP=").append(Arrays.toString(viewer.worldScene.camera.viewProjectionMatrix.val)).append('\n');
            }
            PixmapIO.writePNG(directory.child(name+".png"),image,-1,true);
            directory.child(name+".log").writeString(states.toString(),false,"UTF-8");
            Gdx.app.log("War3Frame","SAVED "+name+" draws="+profiler.getDrawCalls()+" rgb="+min+","+max);
        }
        finally {image.dispose();}
        ticks.remove(target);target=-1;
    }
    private static String windowState() {
        if(Gdx.app.getType()!=com.badlogic.gdx.Application.ApplicationType.Desktop)return "mobile";
        try {
            Class<?> display=Class.forName("org.lwjgl.opengl.Display");
            return "visible="+display.getMethod("isVisible").invoke(null)+",active="+display.getMethod("isActive").invoke(null)+",dirty="+display.getMethod("isDirty").invoke(null);
        }catch(ReflectiveOperationException failure){return "unavailable:"+failure.getClass().getSimpleName();}
    }
    private static String centerPixel() {
        ByteBuffer value=com.badlogic.gdx.utils.BufferUtils.newByteBuffer(4);
        Gdx.gl.glReadPixels(Gdx.graphics.getBackBufferWidth()/2,Gdx.graphics.getBackBufferHeight()/2,1,1,GL20.GL_RGBA,GL20.GL_UNSIGNED_BYTE,value);
        return (value.get(0)&255)+","+(value.get(1)&255)+","+(value.get(2)&255)+","+(value.get(3)&255);
    }
    private static int integer(int key) {
        IntBuffer values=com.badlogic.gdx.utils.BufferUtils.newIntBuffer(16);Gdx.gl.glGetIntegerv(key,values);return values.get(0);
    }
    private static String integers(int key,int count) {
        IntBuffer values=com.badlogic.gdx.utils.BufferUtils.newIntBuffer(Math.max(16,count));Gdx.gl.glGetIntegerv(key,values);
        int[] array=new int[count];values.get(array);return Arrays.toString(array);
    }
    private static String floats(int key,int count) {
        FloatBuffer values=com.badlogic.gdx.utils.BufferUtils.newFloatBuffer(Math.max(16,count));Gdx.gl.glGetFloatv(key,values);
        float[] array=new float[count];values.get(array);return Arrays.toString(array);
    }
    public void dispose(){if(profiler!=null)profiler.disable();if(active==this)active=null;}
}
