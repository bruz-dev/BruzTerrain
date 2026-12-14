package dev.bruz.terrain.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.Set;
import java.nio.file.attribute.PosixFilePermission;

/** Private, persistent world-local seed. Never included in a generator codec or network payload. */
public final class GeologySeedFile {
    private GeologySeedFile(){}
    public static long load(Path world) throws IOException {
        Path folder=world.resolve("bruzterrain-private"), file=folder.resolve("geology.seed"), marker=folder.resolve("initialized");
        Files.createDirectories(folder);
        if(!Files.exists(file)){
            if(Files.exists(marker))throw new IOException("Private geology seed is missing; restore the world backup.");
            Path tmp=Files.createTempFile(folder,"geology-",".tmp");
            try{
                if(Files.getFileStore(folder).supportsFileAttributeView("posix"))
                    Files.setPosixFilePermissions(tmp,Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_WRITE));
                ByteBuffer bytes=ByteBuffer.allocate(8).putLong(new SecureRandom().nextLong()).flip();
                try(FileChannel channel=FileChannel.open(tmp,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING)){
                    while(bytes.hasRemaining())channel.write(bytes);
                    channel.force(true);
                }
                try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE);}
                catch(AtomicMoveNotSupportedException e){Files.move(tmp,file);}
            }finally{Files.deleteIfExists(tmp);}
        }
        byte[] bytes=Files.readAllBytes(file);
        if(bytes.length!=8)throw new IOException("Private geology seed is corrupt; restore the world backup.");
        if(!Files.exists(marker))Files.writeString(marker,"Keep geology.seed with this world. Never distribute it.\n",StandardOpenOption.CREATE_NEW);
        return ByteBuffer.wrap(bytes).getLong();
    }
}
