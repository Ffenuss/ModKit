package dev.modkit.waveshost;
import java.io.*;
import java.nio.file.*;
public class Check {
    public static void main(String[] a)throws Exception{
        File dest=new File("waves.img"), m=new File(a[0]), g=new File(a[1]);
        Media.build(dest,m,g);
        byte[] bytes=Files.readAllBytes(dest.toPath());
        File bad=new File("invalid.apk");
        byte[] copy=Files.readAllBytes(g.toPath());copy[100]^=1; Files.write(bad.toPath(),copy);
        for(File[] inputs:new File[][]{{g,m},{m,bad}}){
            try{ Media.build(dest,inputs);throw new AssertionError("accepted"); }
            catch(SecurityException correct){System.out.println("rejected "+correct);}
            if(!java.util.Arrays.equals(bytes,Files.readAllBytes(dest.toPath())))throw new AssertionError("overwritten");
        }
    }
}