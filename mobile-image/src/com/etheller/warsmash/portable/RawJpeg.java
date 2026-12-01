package com.etheller.warsmash.portable;

import java.io.IOException;
import java.util.Arrays;

/** Baseline sequential JPEG component decoder. Deliberately performs NO colour conversion.
 * BLP stores B,G,R,A as four JPEG components; treating it as CMYK destroys alpha.
 */
public final class RawJpeg {
    private static final int[] ZIG = {0,1,8,16,9,2,3,10,17,24,32,25,18,11,4,5,12,19,26,33,40,48,41,34,27,20,13,6,7,14,21,28,35,42,49,56,57,50,43,36,29,22,15,23,30,37,44,51,58,59,52,45,38,31,39,46,53,60,61,54,47,55,62,63};
    private static final double[][] BASIS = new double[8][8];
    static { for(int x=0;x<8;x++) for(int u=0;u<8;u++) BASIS[x][u]=0.5*(u==0?1/Math.sqrt(2):1)*Math.cos((2*x+1)*u*Math.PI/16); }
    public static final class Frame {
        public final int width,height;
        private final Component[] components;
        private final int maxH,maxV;
        Frame(int w,int h,Component[] c,int mh,int mv){width=w;height=h;components=c;maxH=mh;maxV=mv;}
        public int componentCount(){return components.length;}
        public int sample(int c,int x,int y){
            if(c<0||c>=components.length||x<0||x>=width||y<0||y>=height)throw new IndexOutOfBoundsException();
            Component p=components[c];return p.pixels[(y*p.v/maxV)*p.stride+x*p.h/maxH]&255;
        }
    }
    private static final class Component {
        int id,h,v,quant,dc,ac,predictor,stride,rows,blocksX,blocksY;
        boolean decoded;
        byte[] pixels;
    }
    private static final class Huffman {
        final int[] min=new int[17],max=new int[17],offset=new int[17]; final int[] values;
        Huffman(int[] counts,int[] symbols)throws IOException{
            values=symbols;Arrays.fill(max,-1);int code=0,index=0;
            for(int len=1;len<=16;len++) {int n=counts[len];if(code+n>(1<<len))throw new IOException("Oversubscribed JPEG Huffman table");min[len]=code;max[len]=n==0?-1:code+n-1;offset[len]=index-code;index+=n;code=(code+n)<<1;}
        }
        int decode(Bits bits)throws IOException {int code=0;for(int len=1;len<=16;len++){code=(code<<1)|bits.read(1);if(max[len]>=0&&code>=min[len]&&code<=max[len])return values[offset[len]+code];}throw new IOException("Invalid JPEG Huffman symbol");}
    }
    private static final class Bits {
        final byte[] bytes;int pos,value,left;
        Bits(byte[] bytes,int pos){this.bytes=bytes;this.pos=pos;}
        int read(int n)throws IOException {int result=0;for(int i=0;i<n;i++){if(left==0){if(pos>=bytes.length)throw new IOException("Truncated JPEG entropy");value=bytes[pos++]&255;if(value==255){if(pos>=bytes.length||bytes[pos++]!=0)throw new IOException("Unexpected marker in JPEG entropy");}left=8;}result=(result<<1)|((value>>--left)&1);}return result;}
        void restart(int expected)throws IOException {left=0;if(pos>=bytes.length||(bytes[pos++]&255)!=255)throw new IOException("Missing JPEG restart marker");while(pos<bytes.length&&(bytes[pos]&255)==255)pos++;if(pos>=bytes.length||(bytes[pos++]&255)!=(0xd0+expected))throw new IOException("Wrong JPEG restart marker");}
    }
    private final byte[] data;
    private int pos,width,height,maxH,maxV,mcusX,mcusY,restartInterval;
    private Component[] components;
    private final int[][] quant=new int[4][];
    private final Huffman[][] tables=new Huffman[2][4];
    private RawJpeg(byte[] data){this.data=data;}
    public static Frame decode(byte[] data)throws IOException{return new RawJpeg(data).parse();}
    private int u8()throws IOException {if(pos>=data.length)throw new IOException("Truncated JPEG header");return data[pos++]&255;}
    private int u16()throws IOException{return (u8()<<8)|u8();}
    private Frame parse()throws IOException {
        if(u16()!=0xffd8)throw new IOException("Missing JPEG SOI");boolean scan=false;
        while(pos<data.length){if(u8()!=255)throw new IOException("Expected JPEG marker");int marker;do{marker=u8();}while(marker==255);
            if(marker==0xd9){if(!scan)throw new IOException("JPEG contains no scan");for(Component c:components)if(!c.decoded)throw new IOException("Missing JPEG component scan");return new Frame(width,height,components,maxH,maxV);}
            if(marker==0xd8||marker==1)continue;
            int length=u16();long endLong=(long)pos+length-2;if(length<2||endLong>data.length)throw new IOException("Invalid JPEG segment length");int end=(int)endLong;
            switch(marker){
                case 0xdb:while(pos<end){int spec=u8(),id=spec&15,precision=spec>>>4;if(id>=4||precision>1)throw new IOException("Unsupported quantization table");int[] q=new int[64];for(int i=0;i<64;i++)q[ZIG[i]]=precision==0?u8():u16();quant[id]=q;}break;
                case 0xc4:while(pos<end){int spec=u8(),type=spec>>>4,id=spec&15;if(type>1||id>=4)throw new IOException("Invalid Huffman table id");int[] counts=new int[17];int total=0;for(int i=1;i<=16;i++)total+=counts[i]=u8();if(total>256)throw new IOException("Too many Huffman symbols");int[] values=new int[total];for(int i=0;i<total;i++)values[i]=u8();tables[type][id]=new Huffman(counts,values);}break;
                case 0xc0:frame();break;
                case 0xdd:if(length!=4)throw new IOException("Invalid DRI");restartInterval=u16();break;
                case 0xda:if(components==null)throw new IOException("Scan before frame");scan(end);scan=true;continue;
                case 0xc1:case 0xc2:case 0xc3:case 0xc5:case 0xc6:case 0xc7:case 0xc9:case 0xca:case 0xcb:case 0xcd:case 0xce:case 0xcf:throw new IOException("Only 8-bit baseline JPEG is supported; marker "+Integer.toHexString(marker));
                default:break;
            }
            if(pos>end)throw new IOException("JPEG segment overrun");pos=end;
        }
        throw new IOException("Missing JPEG EOI");
    }
    private void frame()throws IOException {
        if(components!=null)throw new IOException("Multiple JPEG frames");if(u8()!=8)throw new IOException("Only 8-bit JPEG samples supported");height=u16();width=u16();int count=u8();
        if(count<1||count>4||width==0||height==0||(long)width*height*count>134217728L)throw new IOException("Invalid JPEG dimensions/components");
        components=new Component[count];int blocks=0;
        for(int i=0;i<count;i++){Component c=new Component();c.id=u8();int sampling=u8();c.h=sampling>>>4;c.v=sampling&15;c.quant=u8();if(c.h<1||c.h>4||c.v<1||c.v>4||c.quant>=4)throw new IOException("Invalid JPEG sampling");for(int j=0;j<i;j++)if(components[j].id==c.id)throw new IOException("Duplicate JPEG component");maxH=Math.max(maxH,c.h);maxV=Math.max(maxV,c.v);blocks+=c.h*c.v;components[i]=c;}
        if(blocks>10)throw new IOException("Too many blocks per JPEG MCU");mcusX=(width+maxH*8-1)/(maxH*8);mcusY=(height+maxV*8-1)/(maxV*8);
        for(Component c:components){c.stride=mcusX*c.h*8;c.rows=mcusY*c.v*8;c.blocksX=(width*c.h+maxH*8-1)/(maxH*8);c.blocksY=(height*c.v+maxV*8-1)/(maxV*8);c.pixels=new byte[c.stride*c.rows];}
    }
    private void scan(int end)throws IOException {
        int count=u8();if(count<1||count>components.length)throw new IOException("Invalid JPEG scan components");Component[] selected=new Component[count];
        for(int i=0;i<count;i++){int id=u8(),table=u8();Component chosen=null;for(Component c:components)if(c.id==id)chosen=c;if(chosen==null||chosen.decoded)throw new IOException("Unknown/duplicate scan component");for(int j=0;j<i;j++)if(selected[j]==chosen)throw new IOException("Duplicate scan component");chosen.dc=table>>>4;chosen.ac=table&15;if(chosen.dc>=4||chosen.ac>=4||tables[0][chosen.dc]==null||tables[1][chosen.ac]==null||quant[chosen.quant]==null)throw new IOException("Undefined JPEG coding table");chosen.predictor=0;selected[i]=chosen;}
        if(u8()!=0||u8()!=63||u8()!=0||pos!=end)throw new IOException("Invalid baseline scan spectral selection");
        Bits bits=new Bits(data,pos);int columns=count==1?selected[0].blocksX:mcusX,rows=count==1?selected[0].blocksY:mcusY;int mcu=0,restart=0;int[] coeff=new int[64];double[] tmp=new double[64];
        for(int my=0;my<rows;my++)for(int mx=0;mx<columns;mx++){
            if(restartInterval>0&&mcu>0&&mcu%restartInterval==0){bits.restart(restart);restart=(restart+1)&7;for(Component c:selected)c.predictor=0;}
            for(Component c:selected){int bh=count==1?1:c.h,bv=count==1?1:c.v;for(int by=0;by<bv;by++)for(int bx=0;bx<bh;bx++){Arrays.fill(coeff,0);int size=tables[0][c.dc].decode(bits);if(size>11)throw new IOException("Invalid DC category");c.predictor+=extend(bits.read(size),size);coeff[0]=c.predictor*quant[c.quant][0];
                for(int k=1;k<64;){int symbol=tables[1][c.ac].decode(bits),run=symbol>>>4,n=symbol&15;if(n==0){if(run==0)break;if(run!=15)throw new IOException("Invalid AC zero run");k+=16;if(k>64)throw new IOException("AC run overflow");continue;}if(n>10)throw new IOException("Invalid AC category");k+=run;if(k>=64)throw new IOException("AC run overflow");int natural=ZIG[k++];coeff[natural]=extend(bits.read(n),n)*quant[c.quant][natural];}
                idct(coeff,tmp,c,mx*bh+bx,my*bv+by);
            }}mcu++;
        }
        pos=bits.pos;for(Component c:selected)c.decoded=true;
    }
    private static int extend(int bits,int count){return count==0?0:bits<(1<<(count-1))?bits-((1<<count)-1):bits;}
    private static void idct(int[] input,double[] temp,Component c,int bx,int by){
        boolean dcOnly=true;for(int i=1;i<64;i++)if(input[i]!=0){dcOnly=false;break;}
        int origin=by*8*c.stride+bx*8;
        if(dcOnly){byte value=(byte)clamp((int)Math.floor(input[0]/8.0+128.5));for(int y=0;y<8;y++)Arrays.fill(c.pixels,origin+y*c.stride,origin+y*c.stride+8,value);return;}
        for(int v=0;v<8;v++)for(int x=0;x<8;x++){double value=0;for(int u=0;u<8;u++)value+=BASIS[x][u]*input[v*8+u];temp[v*8+x]=value;}
        for(int y=0;y<8;y++)for(int x=0;x<8;x++){double value=0;for(int v=0;v<8;v++)value+=BASIS[y][v]*temp[v*8+x];c.pixels[origin+y*c.stride+x]=(byte)clamp((int)Math.floor(value+128.5));}
    }
    private static int clamp(int n){return Math.max(0,Math.min(255,n));}
}
