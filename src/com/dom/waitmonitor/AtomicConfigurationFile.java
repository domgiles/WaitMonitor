package com.dom.waitmonitor;

import java.io.OutputStream;
import java.nio.file.*;
import java.nio.file.attribute.PosixFileAttributeView;

/** Stage in the destination directory and replace only after a successful, closed write. */
final class AtomicConfigurationFile {
    interface Content { void write(OutputStream output) throws Exception; }
    private AtomicConfigurationFile() { }

    static void write(Path destination, Content content) throws Exception {
        Path target=destination.toAbsolutePath();
        if (Files.isSymbolicLink(target)) throw new java.io.IOException("Refusing to replace a symbolic-link configuration file");
        Path temporary=Files.createTempFile(target.getParent(),".waitmonitor-", ".xml");
        try {
            if (Files.exists(target) && Files.getFileAttributeView(target,PosixFileAttributeView.class)!=null) {
                Files.setPosixFilePermissions(temporary,Files.getPosixFilePermissions(target));
            }
            try (OutputStream output=Files.newOutputStream(temporary)) { content.write(output); }
            Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }
}
