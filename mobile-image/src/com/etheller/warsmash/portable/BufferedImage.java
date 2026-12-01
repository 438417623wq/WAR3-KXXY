package com.etheller.warsmash.portable;

public final class BufferedImage {
    public static final int TYPE_INT_ARGB=2, TYPE_INT_RGB=1;
    private final int width, height;
    private final int[] pixels;
    public BufferedImage(int width,int height,int type) {
        if(width<=0||height<=0||(long)width*height>67108864L) throw new IllegalArgumentException("Image dimensions: "+width+"x"+height);
        this.width=width; this.height=height; pixels=new int[width*height];
    }
    public int getWidth(){return width;} public int getHeight(){return height;}
    public int getRGB(int x,int y){return pixels[index(x,y)];}
    public void setRGB(int x,int y,int argb){pixels[index(x,y)]=argb;}
    private int index(int x,int y){if(x<0||y<0||x>=width||y>=height) throw new IndexOutOfBoundsException(); return y*width+x;}
    public int[] getRGB(int x,int y,int w,int h,int[] data,int offset,int stride){
        if(data==null)data=new int[offset+h*stride];
        for(int row=0;row<h;row++)for(int col=0;col<w;col++) data[offset+row*stride+col]=getRGB(x+col,y+row);
        return data;
    }
    public void setRGB(int x,int y,int w,int h,int[] data,int offset,int stride){
        for(int row=0;row<h;row++)for(int col=0;col<w;col++)setRGB(x+col,y+row,data[offset+row*stride+col]);
    }
    public BufferedImage getSubimage(int x,int y,int w,int h){BufferedImage out=new BufferedImage(w,h,TYPE_INT_ARGB);out.setRGB(0,0,w,h,getRGB(x,y,w,h,null,0,w),0,w);return out;}
}
