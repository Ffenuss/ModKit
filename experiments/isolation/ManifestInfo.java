package dev.modkit.slots.control;

import java.io.IOException;
import java.nio.*;
import java.nio.charset.*;
import static dev.modkit.slots.control.Index.require;

// Restricted binary XML reader. No resource resolution or recursive descent.
final class ManifestInfo {
    final ByteBuffer b;
    int pool=-1,strings,start,limit,map=-1,ids;
    String pkg,version="?";
    long code;
    boolean minor,major,named;
    ManifestInfo(byte[] xml) throws Exception {
        b=ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN);
        require(b.getInt(0)==0x00080003 && i(4)==xml.length);
        int p=8,depth=0,ns=0,chunks=0;
        int[] names=new int[64],spaces=new int[64],prefix=new int[64],uri=new int[64];
        boolean root=false,closed=false;
        while(p<xml.length){
            require(++chunks<=32768 && xml.length-p>=8);
            int type=u(p),h=u(p+2),n=i(p+4);
            require(h>=8 && h<=n && n<=xml.length-p && (n&3)==0);
            if(type==1){
                require(p==8 && h==28 && n>=28);
                pool=p;strings=i(p+8);
                require(strings>0 && strings<=65536 && i(p+12)==0 && i(p+24)==0);
                int off=i(p+20);
                require(off>=h+4*strings && off<n);
                start=p+off;limit=p+n;
                for(int k=0;k<strings;k++)require(i(pool+28+4*k)<limit-start);
            }else if(type==0x180){
                require(pool>=0 && map<0 && !root && ns==0 && h==8);
                map=p+8;ids=(n-8)/4;require(ids<=strings);
            }else{
                require(pool>=0 && h==16 && n>=24);
                int x=p+16,a=b.getInt(x),name=i(x+4);
                ref(a);require(name<strings);
                if(type==0x100){
                    require(ns<64 && !closed);
                    prefix[ns]=a;uri[ns++]=name;
                }else if(type==0x101){
                    require(ns>0 && prefix[ns-1]==a && uri[ns-1]==name);ns--;
                }else if(type==0x102){
                    require(!closed && n>=36 && depth<64 && u(x+8)==20 && u(x+10)==20);
                    int count=u(x+12);
                    require(count<=256 && n==36+20*count);
                    if(depth==0){require(!root && a==-1 && "manifest".equals(str(name)));root=true;}
                    names[depth]=name; spaces[depth++]=a;
                    for(int j=0;j<count;j++){
                        int t=x+20+20*j;
                        ref(b.getInt(t));require(i(t+4)<strings);ref(b.getInt(t+8));
                        require(u(t+12)==8 && b.get(t+14)==0);
                        if((b.get(t+15)&255)==3)require(i(t+16)<strings);
                        if(depth==1)attribute(t);
                    }
                }else if(type==0x103){
                    require(depth>0 && names[depth-1]==name && spaces[depth-1]==a);
                    if(--depth==0)closed=true;
                }else require(type==0x104 && depth>0 && n>=28);
            }
            p+=n;
        }
        require(closed && ns==0 && pkg!=null);
    }
    int u(int p){return b.getShort(p)&65535;}
    int i(int p)throws IOException{int v=b.getInt(p);require(v>=0);return v;}
    void ref(int v)throws IOException{require(v>=-1 && v<strings);}
    int length(ByteBuffer s){int v=s.get()&255;return v<128?v:((v&127)<<8)|(s.get()&255);}
    String str(int id)throws Exception{
        require(id>=0 && id<strings);
        ByteBuffer s=b.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        s.limit(limit);s.position(start+i(pool+28+4*id));
        boolean utf=(b.getInt(pool+16)&256)!=0;
        int units=utf?length(s):s.getShort()&65535;
        int bytes=utf?length(s):units*2;
        require(units<=512 && bytes<=1536 && s.remaining()>=bytes+(utf?1:2));
        byte[] data=new byte[bytes];s.get(data);
        require((utf?s.get():s.getShort())==0);
        String value=(utf?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE).newDecoder().decode(ByteBuffer.wrap(data)).toString();
        require(value.length()==units && value.indexOf(0)<0);
        return value;
    }
    void attribute(int t)throws Exception{
        int ns=b.getInt(t),key=i(t+4),type=b.get(t+15)&255,data=b.getInt(t+16);
        String name=str(key);
        if(ns==-1 && "package".equals(name)){
            require(pkg==null && type==3);
            pkg=str(data);
            require(pkg.length()<=255 && pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*"));
        }else if(ns>=0 && "http://schemas.android.com/apk/res/android".equals(str(ns))){
            int resource=key<ids?b.getInt(map+4*key):0;
            if("versionCode".equals(name)){
                require(!minor && resource==0x0101021b && (type==16 || type==17));minor=true;
                code|=Integer.toUnsignedLong(data);
            }else if("versionCodeMajor".equals(name)){
                require(!major && resource==0x01010576 && (type==16 || type==17) && data>=0);
                major=true;code|=(long)data<<32;
            }else if("versionName".equals(name)){
                require(!named && resource==0x0101021c);named=true;
                if(type==3){
                    String v=str(data);
                    if(v.matches("[a-zA-Z0-9._+ -]{1,64}"))version=v;
                }
            }
        }
    }
}
