package com.etheller.warsmash.viewer5.handlers.tga;
import java.io.*;
import com.etheller.warsmash.portable.BufferedImage;
import com.etheller.warsmash.portable.ImageIO;
public final class TgaFile {
 public static BufferedImage readTGA(String name, InputStream in) throws IOException {return ImageIO.read(in);}
}
