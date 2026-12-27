package dev.modkit.slots.control;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

final class Archive {
    static final long MAX = 512L << 20;
    static final String LIMIT = "Размер превышает 512 МиБ";
    static final String BAD = "Повреждённый или неподдерживаемый APK";
    static final class Invalid extends IOException {
        Invalid(String reason) { super(reason); }
    }
    final Set<String> abi = new TreeSet<>(), resources = new TreeSet<>();
    String sha, engine;
    long size;

    static void check(boolean ok) throws Invalid {
        if (!ok) throw new Invalid(BAD);
    }
    static void active() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }
    static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b:bytes) s.append(String.format(Locale.ROOT,"%02x",b&255));
        return s.toString();
    }

    static Archive read(InputStream source, long length, File file) throws Exception {
        if (length > MAX) throw new Invalid(LIMIT);
        Archive a = new Archive();
        byte[] buf = new byte[65536];
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (OutputStream out = new FileOutputStream(file)) {
            while (true) {
                active();
                int n = source.read(buf);
                if (n < 0) break;
                check(n > 0);
                a.size += n;
                if (a.size > MAX) throw new Invalid(LIMIT);
                digest.update(buf,0,n);
                out.write(buf,0,n);
            }
        }
        check(length < 0 || a.size == length);
        a.sha = hex(digest.digest());
        a.inspect(file,buf);
        return a;
    }

    static int u16(RandomAccessFile f) throws IOException {
        return Short.toUnsignedInt(Short.reverseBytes(f.readShort()));
    }
    static long u32(RandomAccessFile f) throws IOException {
        return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));
    }

    // Bound the directory before ZipFile allocates its index. Standard single-disk ZIP only.
    private int directory(File file) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file,"r")) {
            check(size >= 22 && u32(f)==0x04034b50);
            int tail = (int)Math.min(size,65557);
            byte[] b = new byte[tail];
            f.seek(size-tail);
            f.readFully(b);
            for (int i=tail-22;i>=0;i--) {
                if (b[i]!=80 || b[i+1]!=75 || b[i+2]!=5 || b[i+3]!=6) continue;
                if (i+22+(b[i+20]&255)+256*(b[i+21]&255)!=tail) continue;
                long end = size-tail+i;
                f.seek(end+4);
                check(u32(f)==0);
                int count=u16(f);
                check(count>0 && count<=30000 && count==u16(f));
                long bytes=u32(f), start=u32(f);
                check(bytes<=8L*1024*1024 && start+bytes==end);
                f.seek(start);
                for (int k=0;k<count;k++) {
                    active();
                    check(u32(f)==0x02014b50);
                    f.skipBytes(24);
                    int name=u16(f), extra=u16(f), comment=u16(f);
                    check(name>0 && name<=1024 && extra<=4096 && comment<=1024);
                    f.skipBytes(8);
                    check(u32(f)<start);
                    f.seek(f.getFilePointer()+name+extra+comment);
                }
                check(f.getFilePointer()==end);
                return count;
            }
            throw new Invalid(BAD);
        }
    }

    private void inspect(File file, byte[] buf) throws IOException {
        int count=directory(file);
        boolean unity=false, data=false, unreal=false;
        try (ZipFile z = new ZipFile(file)) {
            check(z.size()==count);
            Set<String> seen = new HashSet<>();
            Enumeration<? extends ZipEntry> entries=z.entries();
            long total=0;
            while (entries.hasMoreElements()) {
                active();
                ZipEntry e=entries.nextElement();
                String n=e.getName();
                check(!n.startsWith("/") && !n.contains("\\") && !("/"+n+"/").contains("/../")
                    && seen.add(n) && e.getSize()>=0 && e.getCompressedSize()>=0 && e.getCompressedSize()<=size);
                total+=e.getSize();
                check(total<=2L*1024*1024*1024);
                if (n.equals("resources.arsc")) { check(e.getSize()<=32L<<20); resources.add("таблица ресурсов"); }
                if (n.startsWith("assets/")) resources.add("assets");
                if (n.startsWith("res/")) {
                    resources.add("res");
                    for (String kind:new String[]{"layout","drawable","raw","xml","mipmap","font","anim"})
                        if (n.startsWith("res/"+kind+"/") || n.startsWith("res/"+kind+"-")) resources.add(kind);
                }
                if (n.matches("lib/[A-Za-z0-9_-]{1,32}/[^/]+[.]so")) {
                    String arch=n.split("/")[1];
                    if (Arrays.asList("arm64-v8a","armeabi-v7a","armeabi","x86","x86_64","riscv64","mips","mips64").contains(arch)) abi.add(arch);
                    else abi.add("другая");
                    unity |= n.endsWith("/libunity.so");
                    unreal |= n.endsWith("/libUnreal.so") || n.endsWith("/libUE4.so");
                }
                data |= n.startsWith("assets/bin/Data/");
            }
            ZipEntry m=z.getEntry("AndroidManifest.xml");
            check(m!=null && m.getSize()>0 && m.getSize()<=2L<<20);
            CRC32 crc = new CRC32();
            int bytes=0;
            try (InputStream in=z.getInputStream(m)) {
                for (int n;(n=in.read(buf))!=-1;) {
                    active();
                    bytes+=n;
                    check(n>0 && bytes<=m.getSize());
                    crc.update(buf,0,n);
                }
            }
            check(bytes==m.getSize() && crc.getValue()==m.getCrc());
        }
        engine=unity && unreal ? "не определён · противоречивые признаки"
            : unity ? (data ? "Unity · высокая уверенность (libunity.so и assets/bin/Data)" : "Unity · средняя уверенность (libunity.so)")
            : unreal ? "Unreal · средняя уверенность (libUE4.so или libUnreal.so)"
            : "не определён · нет известных признаков";
    }
}
