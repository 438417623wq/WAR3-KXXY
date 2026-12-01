package com.etheller.warsmash.portable;
public final class Desktop {
 public enum Action { BROWSE }
 public static boolean isDesktopSupported(){return true;}
 public static Desktop getDesktop(){return new Desktop();}
 public boolean isSupported(Action action){return action==Action.BROWSE;}
 public void browse(java.net.URI uri) throws java.io.IOException {com.badlogic.gdx.Gdx.net.openURI(uri.toString());}
}
