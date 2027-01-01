package dev.modkit.inbox;
import java.io.*;
import java.security.*;

final class Gate {
    static final String[] IDS={"dev.modkit.waveskit.control","dev.modkit.waveskit.game"};
    static final int MAX=2*1024*1024;
    static void check(boolean ok) { if(!ok)throw new SecurityException("not in release catalog"); }
    static String sha(byte[] b)throws Exception{
        StringBuilder s=new StringBuilder();
        for(byte v:MessageDigest.getInstance("SHA-256").digest(b))
            s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));
        return s.toString();
    }
    static byte[] read(int slot,DataInputStream in)throws Exception{
        check(slot==0||slot==1);
        check(in.readInt()==0x57415631 && in.readUnsignedByte()==slot);
        int size=in.readInt();
        check(size>0 && size<=MAX && size==Pins.SIZE[slot]);
        byte[] bytes=new byte[size];
        in.readFully(bytes);
        check(sha(bytes).equals(Pins.SHA[slot]));
        return bytes;
    }
    static void identity(int slot,String pkg,long version,String signer,int count){
        check(IDS[slot].equals(pkg)&&version==slot+1&&count==1&&Pins.CERT.equals(signer));
    }
}
