package dev.modkit.slots.control;

import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

// Only reads bounded slices. No pathname, loading resources, class loader or extraction.
final class Index {
    static final long MAX=512L<<20;
    final FileDescriptor fd;
    final long size;
    ManifestInfo info;
    int dex,engine,abis,resources,count;
    static void require(boolean b) throws IOException { if(!b) throw new IOException(); }
    Index(FileDescriptor fd) throws Exception {
        this.fd=fd;
        StructStat stat=Os.fstat(fd);
        size=stat.st_size;
        require(OsConstants.S_ISREG(stat.st_mode) && size>=22 && size<=MAX);
    }
    ByteBuffer read(long start,int length) throws Exception {
        require(start>=0 && length>=0 && length<=8*1024*1024 && start<=size-length);
        byte[] b=new byte[length];
        for(int p=0;p<length;) {
            int n=Os.pread(fd,b,p,length-p,start+p);
            require(n>0); p+=n;
        }
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
    }
    static int u16(ByteBuffer b,int i){ return b.getShort(i)&65535; }
    static long u32(ByteBuffer b,int i){ return b.getInt(i)&0xffffffffL; }
    void scan() throws Exception {
        require(read(0,4).getInt()==0x04034b50);
        int n=(int)Math.min(size,65557);
        ByteBuffer tail=read(size-n,n);
        int e=n-22;
        while(e>=0 && (tail.getInt(e)!=0x06054b50 || e+22+u16(tail,e+20)!=n)) e--;
        require(e>=0 && tail.getInt(e+4)==0);
        count=u16(tail,e+8);
        long start=u32(tail,e+16), bytes=u32(tail,e+12);
        require(count>0 && count<=30000 && count==u16(tail,e+10) && bytes<=8L<<20 && start+bytes==size-n+e);
        ByteBuffer dir=read(start,(int)bytes);
        int p=0;
        boolean manifest=false;
        long expanded=0;
        Set<String> seen=new HashSet<>();
        TreeMap<Long,Long> ranges=new TreeMap<>();
        for(int i=0;i<count;i++){
            require(p+46<=bytes && dir.getInt(p)==0x02014b50 && (u16(dir,p+8)&1)==0 && u16(dir,p+34)==0);
            int len=u16(dir,p+28),extra=u16(dir,p+30),comment=u16(dir,p+32);
            int next=p+46+len+extra+comment;
            long offset=u32(dir,p+42),packed=u32(dir,p+20),raw=u32(dir,p+24);
            expanded+=raw;
            require(next<=bytes && len>0 && len<=1024 && extra<=4096 && comment<=1024 &&
                offset+30+packed<=start && expanded<=(2L<<30));
            String name=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(dir.array(),p+46,len)).toString();
            require(seen.add(name) && !name.startsWith("/") && !name.contains("\\") &&
                !name.contains("\0") && !("/"+name+"/").contains("/../"));
            {
                require(raw<=512L<<20 && packed<=512L<<20);
                ByteBuffer h=read(offset,30);
                int method=u16(dir,p+10);
                require(h.getInt(0)==0x04034b50 && u16(h,26)==len && u16(h,8)==method && u16(h,6)==u16(dir,p+8) && (method==0 || method==8));
                long data=offset+30+len+u16(h,28);
                require(data+packed<=start && Arrays.equals(name.getBytes(StandardCharsets.UTF_8),read(offset+30,len).array()));
                if((u16(h,6)&8)==0)require(u32(h,14)==u32(dir,p+16) && u32(h,18)==packed && u32(h,22)==raw);
                if(method==0)require(raw==packed);
                Long left=ranges.floorKey(offset),right=ranges.ceilingKey(offset);
                require((left==null || ranges.get(left)<=offset) && (right==null || data+packed<=right));
                ranges.put(offset,data+packed);
                if(name.equals("AndroidManifest.xml")){
                require(raw>=8 && raw<=2097152 && packed>0 && packed<=2097152);
                byte[] compressed=read(data,(int)packed).array(), xml;
                if(method==0) { require(raw==packed); xml=compressed; }
                else {
                    require(method==8);
                    Inflater z=new Inflater(true);
                    try {
                        z.setInput(compressed);
                        xml=new byte[(int)raw];
                        int used=0;
                        while(!z.finished() && used<raw){
                            int got=z.inflate(xml,used,xml.length-used);
                            require(got>0); used+=got;
                        }
                        require(used==raw && z.finished() && z.getRemaining()==0);
                    } finally {z.end();}
                }
                CRC32 crc=new CRC32(); crc.update(xml);
                ByteBuffer x=ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN);
                require(crc.getValue()==u32(dir,p+16) && x.getInt()==0x00080003 && x.getInt()==raw);
                info=new ManifestInfo(xml);
                manifest=true;
                }
            }
            if(name.endsWith(".dex")) dex++;
            if(name.startsWith("lib/") && name.endsWith(".so")){
                if(name.endsWith("/libunity.so")) engine|=1;
                if(name.endsWith("/libUnreal.so") || name.endsWith("/libUE4.so")) engine|=2;
                String abi=name.split("/",3)[1];
                abis|=abi.equals("arm64-v8a")?1:abi.equals("armeabi-v7a")?2:abi.equals("x86")?4:abi.equals("x86_64")?8:16;
            }
            if(name.startsWith("assets/")) resources|=1;
            if(name.startsWith("res/")) resources|=2;
            if(name.equals("resources.arsc")) resources|=4;
            p=next;
        }
        require(manifest && p==bytes);
    }
}
