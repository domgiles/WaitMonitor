package com.dom.waitmonitor.dbmonitor;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import java.util.zip.*;

/** Private, bounded extraction of an Oracle auto-login wallet, owned by one monitor. */
public final class WalletCredentials implements AutoCloseable {
    private final Path directory;
    private boolean closed;
    private Thread shutdownHook;
    private WalletCredentials(Path directory) { this.directory=directory; }
    public static WalletCredentials open(Path archive) throws IOException {
        return open(archive,Paths.get(System.getProperty("java.io.tmpdir")));
    }
    public static WalletCredentials open(Path archive, Path temporaryParent) throws IOException {
        Path directory=Files.createTempDirectory(temporaryParent,"waitmonitor-wallet-");
        WalletCredentials wallet=new WalletCredentials(directory);
        try {
            Set<Path> entries=new HashSet<>();
            long total=0;
            int count=0;
            try (ZipInputStream input=new ZipInputStream(Files.newInputStream(archive))) {
                ZipEntry entry;
                byte[] buffer=new byte[8192];
                while ((entry=input.getNextEntry())!=null) {
                    String name=entry.getName();
                    Path target=directory.resolve(name).normalize();
                    if (++count>64 || name.contains("\\") || name.matches("^[A-Za-z]:.*") || !target.startsWith(directory) || target.equals(directory)
                            || Paths.get(name).isAbsolute()) throw new IOException("Unsafe wallet archive entry");
                    if (!entries.add(target)) throw new IOException("Duplicate wallet archive entry");
                    // Only copy files consumed by the auto-login connection; do not auto-load ojdbc.properties.
                    boolean needed=!entry.isDirectory() && (name.equals("cwallet.sso") || name.equals("tnsnames.ora"));
                    long size=0;
                    OutputStream output=needed ? Files.newOutputStream(target,StandardOpenOption.CREATE_NEW) : null;
                    try {
                        if (needed && Files.getFileAttributeView(target,PosixFileAttributeView.class)!=null)
                            Files.setPosixFilePermissions(target,PosixFilePermissions.fromString("rw-------"));
                        int read;
                        while ((read=input.read(buffer))!=-1) {
                            size+=read; total+=read;
                            if(size>8*1024*1024 || total>32*1024*1024) throw new IOException("Wallet archive exceeds extraction limits");
                            if(output!=null) output.write(buffer,0,read);
                        }
                    } finally { if(output!=null) output.close(); }
                }
            }
            if(!Files.isRegularFile(directory.resolve("cwallet.sso")) || !Files.isRegularFile(directory.resolve("tnsnames.ora")))
                throw new IOException("Wallet ZIP must contain cwallet.sso and tnsnames.ora at its root");
            wallet.shutdownHook=new Thread(()-> {
                try { wallet.close(); }
                catch(IOException e) { com.dom.waitmonitor.ErrorReporter.report(java.util.logging.Logger.getLogger(WalletCredentials.class.getName()),java.util.logging.Level.WARNING,"Unable to clean wallet at JVM shutdown",e); }
            },"waitmonitor-wallet-cleanup");
            Runtime.getRuntime().addShutdownHook(wallet.shutdownHook);
            return wallet;
        } catch (IOException | RuntimeException e) {
            try { wallet.close(); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }
    public synchronized Properties connectionProperties() {
        if(closed) throw new IllegalStateException("Wallet is closed");
        Properties result=new Properties();
        result.setProperty("oracle.net.tns_admin",directory.toAbsolutePath().toString());
        result.setProperty("oracle.net.wallet_location",directory.toAbsolutePath().toString());
        result.setProperty("oracle.net.ssl_server_dn_match","true");
        return result;
    }
    @Override public synchronized void close() throws IOException {
        if(closed) return;
        Files.walkFileTree(directory,new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attributes) throws IOException { Files.delete(file); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path dir,IOException error) throws IOException {
                if(error!=null) throw error;
                Files.delete(dir); return FileVisitResult.CONTINUE;
            }
        });
        closed=true;
        if(shutdownHook!=null && Thread.currentThread()!=shutdownHook) {
            try { Runtime.getRuntime().removeShutdownHook(shutdownHook); }
            catch(IllegalStateException ignored) { /* JVM shutdown already in progress. */ }
        }
    }
}
