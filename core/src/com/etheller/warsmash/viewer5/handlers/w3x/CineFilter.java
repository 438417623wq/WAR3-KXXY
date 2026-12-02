package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.*;

/** Cinematic filter advances on simulation time; modal pause freezes the fade. */
public final class CineFilter {
    private String texturePath="", loadedPath;
    private CTexMapFlags flags=CTexMapFlags.NONE;
    private CBlendMode blendMode=CBlendMode.BLEND;
    private final float[] startUV={0,0,1,1}, endUV={0,0,1,1};
    private final float[] startColor={1,1,1,0}, endColor={1,1,1,0};
    private float duration;
    private int startTick;
    private boolean displaying;
    private Texture texture, solid;
    private final Matrix4 projection=new Matrix4();
    public void setTexture(String path){texturePath=path==null?"":path;}
    public void setFlags(CTexMapFlags flags){this.flags=flags==null?CTexMapFlags.NONE:flags;}
    public void setBlendMode(CBlendMode mode){blendMode=mode==null?CBlendMode.BLEND:mode;}
    public void setStartUV(float a,float b,float c,float d){set(startUV,a,b,c,d);}
    public void setEndUV(float a,float b,float c,float d){set(endUV,a,b,c,d);}
    public void setStartColor(int r,int g,int b,int a){set(startColor,color(r),color(g),color(b),color(a));}
    public void setEndColor(int r,int g,int b,int a){set(endColor,color(r),color(g),color(b),color(a));}
    public void setDuration(float seconds){duration=Float.isFinite(seconds)?Math.max(0,seconds):0;}
    public void display(boolean value,int tick){displaying=value;if(value)startTick=tick;}
    public boolean isDisplaying(){return displaying;}
    public float progress(int tick){return duration<=0?1f:Math.min(1f,Math.max(0f,(tick-startTick)*WarsmashConstants.SIMULATION_STEP_TIME/duration));}
    public float[] colorAt(int tick){return interpolate(startColor,endColor,progress(tick));}
    private static float color(int c){return Math.max(0,Math.min(255,c))/255f;}
    private static void set(float[] out,float a,float b,float c,float d){out[0]=a;out[1]=b;out[2]=c;out[3]=d;}
    private static float[] interpolate(float[] a,float[] b,float t){float[] result=new float[4];for(int i=0;i<4;i++)result[i]=a[i]+(b[i]-a[i])*t;return result;}
    public void render(SpriteBatch batch,DataSource source,int tick) {
        if(!displaying)return;
        if(!texturePath.equals(loadedPath)) {
            if(texture!=null){texture.dispose();texture=null;}
            loadedPath=texturePath;
            if(!texturePath.isEmpty()) {
                try{texture=ImageUtils.getAnyExtensionTexture(source,texturePath);}
                catch(RuntimeException failure){System.err.println("[War3Missing] cineFilter texture="+texturePath+" cause="+failure);}
                if(texture==null)System.err.println("[War3Missing] cineFilter texture="+texturePath+"; using requested solid color");
            }
        }
        if(solid==null){Pixmap pixel=new Pixmap(1,1,Pixmap.Format.RGBA8888);try{pixel.setColor(Color.WHITE);pixel.fill();solid=new Texture(pixel);}finally{pixel.dispose();}}
        Texture image=texture==null?solid:texture;
        boolean wrapU=flags==CTexMapFlags.WRAP_U||flags==CTexMapFlags.WRAP_UV;
        boolean wrapV=flags==CTexMapFlags.WRAP_V||flags==CTexMapFlags.WRAP_UV;
        image.setWrap(wrapU?Texture.TextureWrap.Repeat:Texture.TextureWrap.ClampToEdge,wrapV?Texture.TextureWrap.Repeat:Texture.TextureWrap.ClampToEdge);
        Gdx.gl.glViewport(0,0,Gdx.graphics.getBackBufferWidth(),Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        projection.setToOrtho2D(0,0,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());
        batch.setProjectionMatrix(projection);
        int src=GL20.GL_SRC_ALPHA,dst=GL20.GL_ONE_MINUS_SRC_ALPHA;
        if(blendMode==CBlendMode.ADDITIVE){src=GL20.GL_SRC_ALPHA;dst=GL20.GL_ONE;}
        else if(blendMode==CBlendMode.MODULATE){src=GL20.GL_ZERO;dst=GL20.GL_SRC_COLOR;}
        else if(blendMode==CBlendMode.MODULATE_2X){src=GL20.GL_DST_COLOR;dst=GL20.GL_SRC_COLOR;}
        else if(blendMode==CBlendMode.NONE){src=GL20.GL_ONE;dst=GL20.GL_ZERO;}
        float[] color=colorAt(tick),uv=interpolate(startUV,endUV,progress(tick));
        batch.enableBlending();batch.setBlendFunction(src,dst);batch.setColor(color[0],color[1],color[2],color[3]);
        batch.begin();batch.draw(image,0,0,Gdx.graphics.getWidth(),Gdx.graphics.getHeight(),uv[0],uv[1],uv[2],uv[3]);batch.end();
        batch.setColor(Color.WHITE);batch.setBlendFunction(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
    }
    public void dispose(){if(texture!=null)texture.dispose();if(solid!=null)solid.dispose();texture=null;solid=null;}
}
