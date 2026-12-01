package com.etheller.warsmash.portable;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.nio.*;

/** Decode classic Warcraft III BLP1 mip zero and uncompressed/RLE TGA without AWT. */
public final class ImageIO {
    public static BufferedImage read(InputStream in) throws IOException { return read(in,null); }
    public static BufferedImage read(InputStream in,ClassicBlp.ExternalMip external) throws IOException {
        if(in==null)throw new IOException("Missing image stream");
        ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] chunk=new byte[16384]; int n;
        while((n=in.read(chunk))!=-1){out.write(chunk,0,n);if(out.size()>134217728)throw new IOException("Image too large");}
        byte[] d=out.toByteArray();
        if(d.length>=4&&d[0]=='B'&&d[1]=='L'&&d[2]=='P'&&(d[3]=='1'||d[3]=='0')) return ClassicBlp.decode(d,0,external);
        Bitmap bitmap=BitmapFactory.decodeByteArray(d,0,d.length);
        if(bitmap!=null){ BufferedImage img=new BufferedImage(bitmap.getWidth(),bitmap.getHeight(),2);
            int[] p=new int[img.getWidth()*img.getHeight()];bitmap.getPixels(p,0,img.getWidth(),0,0,img.getWidth(),img.getHeight());
            img.setRGB(0,0,img.getWidth(),img.getHeight(),p,0,img.getWidth());bitmap.recycle();return img;}
        return tga(d);
    }
    public static BufferedImage tga(byte[] d)throws IOException {
        if(d.length<18)throw new IOException("Unknown image format");
        int type=d[2]&255,w=(d[12]&255)|((d[13]&255)<<8),h=(d[14]&255)|((d[15]&255)<<8),bits=d[16]&255;
        if(d[1]!=0||(type!=2&&type!=3&&type!=10&&type!=11)||(bits!=8&&bits!=24&&bits!=32))throw new IOException("Unsupported TGA type/depth: "+type+"/"+bits);
        BufferedImage img=new BufferedImage(w,h,2);int pos=18+(d[0]&255),i=0,total=w*h,bytes=bits/8;boolean rle=type>=10,top=(d[17]&32)!=0,right=(d[17]&16)!=0;
        while(i<total){int run=1;boolean repeat=false;if(rle){if(pos>=d.length)throw new IOException("Truncated TGA packet");int packet=d[pos++]&255;run=(packet&127)+1;repeat=(packet&128)!=0;}
            if(run>total-i)throw new IOException("TGA packet overflow");int color=0;
            for(int j=0;j<run;j++){if(!repeat||j==0){if(pos+bytes>d.length)throw new IOException("Truncated TGA pixels");int blue=d[pos++]&255,green=blue,red=blue,a=255;if(bytes>=3){green=d[pos++]&255;red=d[pos++]&255;}if(bytes==4)a=d[pos++]&255;color=(a<<24)|(red<<16)|(green<<8)|blue;}
                int x=i%w,y=i/w;img.setRGB(right?w-1-x:x,top?y:h-1-y,color);i++;}}
        return img;
    }
}
