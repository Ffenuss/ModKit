package dev.modkit.waveshost;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

/** Fixed 16 MiB FAT16 superfloppy. No caller-supplied paths inside the volume. */
final class Media {
    static final String[] SHA={"fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e",
        "062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab"};
    static final String[] NAMES={"MANAGER APK","WAVES   APK"};
    static ByteBuffer le(int size){return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);}
    static byte[] ascii(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static void build(File target,File... pair)throws Exception{
        if(pair.length!=2)throw new IllegalArgumentException();
        File tmp=File.createTempFile("media",".tmp",target.getParentFile());
        try {
            try(RandomAccessFile out=new RandomAccessFile(tmp,"rw")){
                out.setLength(16777216);
                ByteBuffer b=le(512),fat=le(64*512),root=le(32*512);
                b.put((byte)0xeb).put((byte)0x3c).put((byte)0x90).put(ascii("MODKIT  "));
                b.putShort((short)512).put((byte)2).putShort((short)1).put((byte)2);
                b.putShort((short)512).putShort((short)32768).put((byte)0xf8).putShort((short)64);
                b.putShort((short)32).putShort((short)64).putInt(0).putInt(0);
                b.put((byte)0x80).put((byte)0).put((byte)0x29).putInt(0x4d4b0001);
                b.put(ascii("WAVES      FAT16   ")); b.putShort(510,(short)0xaa55);
                out.write(b.array());
                fat.putShort((short)0xfff8).putShort((short)0xffff);
                root.put(ascii("WAVES      ")).put((byte)8);
                root.position(32);root.put(ascii("APKS       ")).put((byte)16);
                root.putShort(56,(short)0x5821);root.putShort(58,(short)2);
                ByteBuffer entries=le(1024);
                entries.put(ascii(".          ")).put((byte)16);
                entries.putShort(24,(short)0x5821);entries.putShort(26,(short)2);
                entries.position(32);entries.put(ascii("..         ")).put((byte)16);
                entries.putShort(56,(short)0x5821);
                fat.putShort((short)0xffff);
                int cluster=3;
                for(int i=0;i<2;i++){
                    long length=pair[i].length();
                    if(length<=0||length>4194304)throw new IOException("size");
                    int count=((int)length+1023)/1024;
                    int pos=32*(i+2);
                    entries.position(pos);entries.put(ascii(NAMES[i])).put((byte)0x21);
                    entries.putShort(pos+24,(short)0x5821).putShort(pos+26,(short)cluster).putInt(pos+28,(int)length);
                    out.seek(161L*512+(cluster-2)*1024L);
                    MessageDigest md=MessageDigest.getInstance("SHA-256");
                    try(InputStream in=new FileInputStream(pair[i])){
                        byte[] buf=new byte[16384];
                        while(length>0){
                            int n=in.read(buf,0,(int)Math.min(length,buf.length));
                            if(n<=0||Thread.currentThread().isInterrupted())throw new EOFException();
                            md.update(buf,0,n);out.write(buf,0,n);length-=n;
                        }
                        if(in.read()!=-1)throw new IOException("trailing bytes");
                    }
                    StringBuilder hash=new StringBuilder();
                    for(byte v:md.digest())hash.append(String.format("%02x",v&255));
                    if(!SHA[i].equals(hash.toString()))throw new SecurityException("digest");
                    for(int k=0;k<count;k++,cluster++)fat.putShort((short)(k==count-1?65535:cluster+1));
                }
                out.seek(512);out.write(fat.array());out.write(fat.array());out.write(root.array());out.write(entries.array());
                out.getFD().sync();
            }
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
}
