package com.etheller.warsmash.save;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.zip.*;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonWriter;

/** WSM1 v1: fixed prefix, bounded uncompressed catalog header, GZIP UTF-8 JSON snapshot. */
public final class SaveGameManager {
    public static final int FORMAT_VERSION=1;
    /** Reserved name used by F6 / "quick save"; overwritten without an overwrite prompt. */
    public static final String QUICK_SAVE_NAME="QuickSave";
    private static final int MAGIC=0x57534d31;
    private static final int MAX_HEADER=64*1024, MAX_SNAPSHOT=64*1024*1024;
    private final Path directory;
    public SaveGameManager(FileHandle directory){this(directory.file().toPath());}
    public SaveGameManager(Path directory){this.directory=directory.toAbsolutePath().normalize();}
    public String getQuickSaveName(){return QUICK_SAVE_NAME;}
    public Path getDirectory(){return this.directory;}
    /** One catalog per player profile so different profiles never see each other's games. */
    public static SaveGameManager forProfile(FileHandle root,String profileName) {
        return new SaveGameManager(root.child(profileSegment(profileName)));
    }
    private static String profileSegment(String profileName) {
        if(profileName==null||profileName.trim().isEmpty())return "Default";
        String value=Normalizer.normalize(profileName.trim(),Normalizer.Form.NFC).replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]","_");
        if(value.length()>40)value=value.substring(0,40);
        return value.isEmpty()?"Default":value;
    }
    public static final class Entry {
        public String name;
        public SaveHeader header;
        public String error;
    }
    private static Json json(){Json json=new Json();json.setTypeName(null);json.setUsePrototypes(false);json.setOutputType(JsonWriter.OutputType.json);return json;}
    public static String sanitizeName(String name) {
        if(name==null)throw new IllegalArgumentException("请输入存档名称");
        String value=Normalizer.normalize(name.trim(),Normalizer.Form.NFC);
        if(value.isEmpty()||value.length()>64||value.endsWith(".")||value.endsWith(" ")
                ||value.matches(".*[<>:\"/\\\\|?*\\p{Cntrl}].*")||value.equals(".")||value.equals("..")
                ||value.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?"))
            throw new IllegalArgumentException("名称须为 1–64 个字符，不能包含路径或非法文件名字符");
        return value;
    }
    private Path path(String name){Path result=directory.resolve(sanitizeName(name)+".wsm").normalize();if(!result.getParent().equals(directory))throw new IllegalArgumentException("无效存档路径");return result;}
    public boolean exists(String name){return Files.isRegularFile(path(name));}
    public synchronized long save(String name,SaveSnapshot snapshot)throws IOException {
        Path target=path(name),temporary=target.resolveSibling(target.getFileName()+".tmp");
        Files.createDirectories(directory);
        snapshot.header.formatVersion=FORMAT_VERSION;
        snapshot.header.savedAtEpochMillis=System.currentTimeMillis();
        snapshot.header.units=snapshot.units.size();snapshot.header.items=snapshot.items.size();
        snapshot.header.destructables=snapshot.destructables.size();snapshot.header.quests=snapshot.quests.size();
        byte[] payload=json().toJson(snapshot).getBytes(StandardCharsets.UTF_8);
        byte[] header=json().toJson(snapshot.header).getBytes(StandardCharsets.UTF_8);
        if(payload.length>MAX_SNAPSHOT||header.length>MAX_HEADER)throw new IOException("存档数据超出格式大小限制");
        CRC32 crc=new CRC32();crc.update(payload);
        // fsync the complete temporary file before the atomic replacement. Failure leaves the old save intact.
        try(FileOutputStream file=new FileOutputStream(temporary.toFile())) {
            DataOutputStream out=new DataOutputStream(file);
            out.writeInt(MAGIC);out.writeShort(FORMAT_VERSION);out.writeInt(payload.length);out.writeInt((int)crc.getValue());
            out.writeInt(header.length);out.write(header);out.flush();
            try(GZIPOutputStream gzip=new GZIPOutputStream(file)) {
                gzip.write(payload);gzip.finish();gzip.flush();file.getFD().sync();
            }
        }
        // Atomic replacement keeps the previous save intact on power loss. Some Windows/Android
        // file systems reject ATOMIC_MOVE across directories; fall back to a plain replace there
        // and only after the temp file has been fully fsynced above.
        try {
            Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }catch(java.nio.file.AtomicMoveNotSupportedException notAtomic) {
            try{Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);}
            finally{Files.deleteIfExists(temporary);}
        }catch(IOException failure) {
            Files.deleteIfExists(temporary);
            throw failure;
        }
        return Files.size(target);
    }
    /** Deletes one save. Missing files are not an error so a stale catalog entry cannot block the UI. */
    public synchronized boolean delete(String name)throws IOException {
        return Files.deleteIfExists(path(name));
    }
    private static final class Prefix {int length;long crc;SaveHeader header;}
    private Prefix prefix(DataInputStream in)throws IOException {
        if(in.readInt()!=MAGIC)throw new IOException("不是 WSM1 存档");
        int version=in.readUnsignedShort();
        if(version!=FORMAT_VERSION)throw new IOException("不支持的存档版本: "+version);
        Prefix prefix=new Prefix();prefix.length=in.readInt();prefix.crc=Integer.toUnsignedLong(in.readInt());
        int headerLength=in.readInt();
        if(prefix.length<0||prefix.length>MAX_SNAPSHOT||headerLength<=0||headerLength>MAX_HEADER)throw new IOException("存档长度无效");
        byte[] header=new byte[headerLength];in.readFully(header);
        try {prefix.header=json().fromJson(SaveHeader.class,new String(header,StandardCharsets.UTF_8));}
        catch(RuntimeException error){throw new IOException("存档目录信息损坏",error);}
        validateHeader(prefix.header);
        return prefix;
    }
    private static void validateHeader(SaveHeader header)throws IOException {
        if(header==null||header.formatVersion!=FORMAT_VERSION||header.mapPath==null||header.mapPath.isEmpty()
                ||header.mapSha256==null||!header.mapSha256.matches("[0-9a-fA-F]{64}")
                ||header.units<0||header.items<0||header.destructables<0||header.quests<0)
            throw new IOException("存档目录信息无效");
    }
    public SaveHeader readHeader(String name)throws IOException {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(path(name))))){return prefix(in).header;}
    }
    public SaveSnapshot load(String name)throws IOException {
        Path source=path(name);
        if(Files.size(source)>MAX_SNAPSHOT+MAX_HEADER+1024*1024)throw new IOException("存档文件过大");
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(source)))) {
            Prefix prefix=prefix(in);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(Math.min(prefix.length,1024*1024));
            CRC32 crc=new CRC32();
            try(GZIPInputStream gzip=new GZIPInputStream(in)) {
                byte[] block=new byte[16384];int count;
                while((count=gzip.read(block))!=-1) {
                    if((long)bytes.size()+count>prefix.length)throw new IOException("存档解压长度超限");
                    bytes.write(block,0,count);crc.update(block,0,count);
                }
            }
            if(bytes.size()!=prefix.length||crc.getValue()!=prefix.crc)throw new IOException("存档校验失败（长度或 CRC32 不一致）");
            SaveSnapshot snapshot;
            try{snapshot=json().fromJson(SaveSnapshot.class,new String(bytes.toByteArray(),StandardCharsets.UTF_8));}
            catch(RuntimeException error){throw new IOException("存档内容损坏",error);}
            if(snapshot==null||snapshot.header==null||snapshot.units==null||snapshot.items==null||snapshot.quests==null||snapshot.destructables==null
                    ||!json().toJson(prefix.header).equals(json().toJson(snapshot.header))
                    ||snapshot.units.size()!=prefix.header.units||snapshot.items.size()!=prefix.header.items
                    ||snapshot.quests.size()!=prefix.header.quests||snapshot.destructables.size()!=prefix.header.destructables)
                throw new IOException("存档目录与快照不一致");
            return snapshot;
        }
    }
    public List<Entry> list()throws IOException {
        if(!Files.isDirectory(directory))return Collections.emptyList();
        List<Entry> entries=new ArrayList<>();
        try(DirectoryStream<Path> stream=Files.newDirectoryStream(directory,"*.wsm")) {
            for(Path file:stream) {
                String leaf=file.getFileName().toString();Entry entry=new Entry();entry.name=leaf.substring(0,leaf.length()-4);
                try{entry.header=readHeader(entry.name);}
                catch(IOException|IllegalArgumentException failure){entry.error="存档不可读取: "+failure.getMessage();}
                entries.add(entry);
            }
        }
        entries.sort((a,b)->Long.compare(b.header==null?Long.MIN_VALUE:b.header.savedAtEpochMillis,a.header==null?Long.MIN_VALUE:a.header.savedAtEpochMillis));
        return entries;
    }
}
