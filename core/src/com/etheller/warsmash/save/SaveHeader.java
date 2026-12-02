package com.etheller.warsmash.save;

/** Small, uncompressed catalog record. Listing saves never inflates the snapshot. */
public final class SaveHeader {
    public int formatVersion=1;
    public String engineVersion="0.3.0-dev";
    public String mapPath="",mapSha256="",playerName="";
    /** Human readable metadata for the load/save catalogs. Older saves leave these empty. */
    public String mapName="",gameMode="",playerRace="";
    public int localPlayerIndex=-1;
    public long savedAtEpochMillis;
    public int gameTick,units,items,destructables,quests;
    public float gameSeconds;
    public boolean jassGlobalsRestored;
    public String warning="";
}
