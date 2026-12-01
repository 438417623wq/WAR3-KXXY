package com.etheller.warsmash.datasources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Case-insensitive Warcraft resource names over a case-sensitive host filesystem. */
public class FolderDataSource implements DataSource {
    private final Path folderPath;
    private final Path realRoot;
    private final Set<String> listfile = new LinkedHashSet<>();
    private final Map<String,Path> paths = new HashMap<>();

    public FolderDataSource(final Path root) {
        this.folderPath=root.toAbsolutePath().normalize();
        try {
            this.realRoot=this.folderPath.toRealPath();
            // Files.walk owns directory handles and MUST be closed.
            try(Stream<Path> entries=Files.walk(this.folderPath)) {
                entries.sorted().forEach(path->{
                    String relative=this.folderPath.relativize(path).toString();
                    String key=key(relative);
                    Path previous=this.paths.putIfAbsent(key,path);
                    if(previous!=null&&!previous.equals(path))throw new IllegalStateException("Ambiguous case-insensitive resource: "+relative);
                    if(Files.isRegularFile(path))this.listfile.add(relative);
                });
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static String key(String name) {
        return name.replace('\\','/').toLowerCase(Locale.ROOT);
    }
    private Path resolve(String name)throws IOException {
        if(name==null||name.indexOf('\0')>=0||name.indexOf(':')>=0)return null;
        String normalized=name.replace('\\','/');
        Path relative=Paths.get(normalized);
        if(relative.isAbsolute())return null;
        relative=relative.normalize();
        if(relative.startsWith(".."))return null;
        Path exact=this.folderPath.resolve(relative).normalize();
        if(!exact.startsWith(this.folderPath))return null;
        Path found=this.paths.get(key(relative.toString()));
        if(found==null&&Files.exists(exact))found=exact;
        if(found==null||!Files.exists(found))return null;
        // A link in the resource folder may not expose files outside the root.
        if(!found.toRealPath().startsWith(this.realRoot))return null;
        return found;
    }
    @Override public InputStream getResourceAsStream(String name)throws IOException {
        Path path=resolve(name);return path!=null&&Files.isRegularFile(path)?Files.newInputStream(path):null;
    }
    @Override public File getFile(String name)throws IOException {
        Path path=resolve(name);return path!=null&&Files.isRegularFile(path)?path.toFile():null;
    }
    @Override public File getDirectory(String name)throws IOException {
        Path path=resolve(name);return path!=null&&Files.isDirectory(path)?path.toFile():null;
    }
    @Override public ByteBuffer read(String name)throws IOException {
        Path path=resolve(name);return path!=null&&Files.isRegularFile(path)?ByteBuffer.wrap(Files.readAllBytes(path)):null;
    }
    @Override public boolean has(String name) {
        try{Path path=resolve(name);return path!=null&&Files.isRegularFile(path);}catch(IOException e){throw new UncheckedIOException(e);}
    }
    @Override public Collection<String> getListfile(){return Collections.unmodifiableSet(this.listfile);}
    @Override public void close() {}
}
