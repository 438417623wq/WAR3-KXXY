package com.etheller.warsmash.portable;
/** Castagnoli CRC used by the engine map transfer, available on Android 26+. */
public final class CRC32C implements java.util.zip.Checksum {
 private static final int[] TABLE=new int[256];
 static {for(int i=0;i<256;i++){int c=i;for(int j=0;j<8;j++)c=(c>>>1)^((c&1)!=0?0x82f63b78:0);TABLE[i]=c;}}
 private int crc=-1;
 public void update(int b){crc=(crc>>>8)^TABLE[(crc^b)&255];}
 public void update(byte[] b,int off,int len){if(off<0||len<0||off>b.length-len)throw new IndexOutOfBoundsException();for(int i=off;i<off+len;i++)update(b[i]);}
 public void update(byte[] b){update(b,0,b.length);}
 public void update(java.nio.ByteBuffer b){while(b.hasRemaining())update(b.get());}
 public long getValue(){return (~crc)&0xffffffffL;}
 public void reset(){crc=-1;}
}
