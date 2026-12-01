package com.etheller.warsmash.datasources;
import java.io.IOException;
/** Shared JNI declarations; read-only MPQ operations, explicit handle lifetimes. */
public final class StormNative {
 static {System.loadLibrary("war3mpq");}
 private StormNative() {}
 public static native String version();
 public static native long openArchive(String path)throws IOException;
 public static native long openFile(long archive,String path)throws IOException;
 public static native long fileSize(long file)throws IOException;
 public static native int read(long file,byte[] data,int offset,int length)throws IOException;
 public static native void closeFile(long file);
 public static native void closeArchive(long archive);
}
