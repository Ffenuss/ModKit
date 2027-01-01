package dev.modkit.inbox;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public final class Check {
    static byte[] packet(int slot,byte[] b)throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(buf);
        out.writeInt(0x57415631);out.writeByte(slot);out.writeInt(b.length);out.write(b);
        return buf.toByteArray();
    }
    static byte[] read(int slot,byte[] b)throws Exception{
        return Gate.read(slot,new DataInputStream(new ByteArrayInputStream(b)));
    }
    interface Case{void run()throws Exception;}
    static void deny(String label,Case c)throws Exception{
        try{c.run();}catch(SecurityException|EOFException expected){System.out.println("DENY "+label);return;}
        throw new AssertionError(label);
    }
    public static void main(String[] args)throws Exception{
        for(int n=0;n<2;n++){
            final int i=n;
            byte[] original=Files.readAllBytes(Path.of(args[i]));
            byte[] b=packet(i,original);
            if(!Arrays.equals(read(i,b),original))throw new AssertionError();
            Gate.identity(i,Gate.IDS[i],i+1,Pins.CERT,1);
            System.out.println("PASS "+i+" bytes="+original.length+" hash="+Gate.sha(original));
            deny("slot",()->read(1-i,b));
            deny("short",()->read(i,Arrays.copyOf(b,b.length-1)));
            deny("wrong signer",()->Gate.identity(i,Gate.IDS[i],i+1,"bad",1));
            deny("multiple",()->Gate.identity(i,Gate.IDS[i],i+1,Pins.CERT,2));
            deny("version",()->Gate.identity(i,Gate.IDS[i],0,Pins.CERT,1));
            deny("package",()->Gate.identity(i,Gate.IDS[1-i],i+1,Pins.CERT,1));
            b[b.length-1]^=1;deny("tamper",()->read(i,b));
            b[5]=127;deny("oversized",()->read(i,b));
            b[5]=-1;deny("negative",()->read(i,b));
            deny("unauthorized slot",()->read(2,b));
        }
    }
}
