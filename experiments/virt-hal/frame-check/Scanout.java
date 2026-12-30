package dev.modkit.indexprobe;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.file.*;
import org.json.JSONObject;

/** Only inspect this run's own GPU, through the APK-private filesystem. */
final class Scanout {
    private static int samples;
    static boolean visible(Path dir,int n)throws IOException {
        byte[] p=Files.readAllBytes(dir.resolve("scan"+n+".ppm"));
        int start=0;
        for(int i=0;i<3;i++)while(start<p.length && p[start++]!=10){}
        int hits=0;
        int color=n==2?0x775417:0x5734a0;
        for(int i=start;i+2<p.length;i+=3)
            if((((p[i]&255)<<16)|((p[i+1]&255)<<8)|(p[i+2]&255))==color)hits++;
        if ((samples++%10)==0) {
            try(FileWriter log=new FileWriter(dir.resolve("copies").toFile(),true)){
                log.write("probe "+n+" hits="+hits+" rgb="+Integer.toHexString((p[start+((p.length-start)/30)*3]&255)*65536+(p[start+((p.length-start)/30)*3+1]&255)*256+(p[start+((p.length-start)/30)*3+2]&255))+"\n");
            }
        }
        return hits>10000;
    }
    static boolean take(android.app.Instrumentation test, Path dir, int n) {
        try (LocalSocket socket = new LocalSocket()) {
            socket.connect(new LocalSocketAddress(dir.resolve("gpu.qmp").toString(), LocalSocketAddress.Namespace.FILESYSTEM));
            socket.setSoTimeout(2500);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));
            if (!new JSONObject(reader.readLine()).has("QMP")) throw new IOException("no greeting");
            boolean input=n==2;
            if(n>=2){
                String log=new String(Files.readAllBytes(dir.resolve("trace.log")),"UTF-8");
                if(!log.contains("GuestFrame: draw="+(n-2))||
                   log.lastIndexOf("GuestFrame: focus=true")<=log.lastIndexOf("GuestFrame: focus=false")) return false;
            }
            for (String op : input ? new String[]{"qmp_capabilities","screendump","send-key"} : new String[]{"qmp_capabilities","screendump"}) {
                
                JSONObject request = new JSONObject().put("execute",op);
                if (op.equals("screendump")) request.put("arguments",new JSONObject().put("filename",dir.resolve("scan"+n+".ppm").toString()));
                if (input && op.equals("send-key")) {
                    if(!visible(dir,n))return false;
                    Viewer.present(dir,n);
                    Viewer.tap(test);
                    try(FileWriter out=new FileWriter(dir.resolve("copies").toFile(),true)){out.write("host tap -> VirtIO SPACE\n");}
                }
                if(op.equals("send-key"))request.put("arguments",new JSONObject("{\"keys\":[{\"type\":\"qcode\",\"data\":\"spc\"}]}"));
                socket.getOutputStream().write((request.toString()+"\n").getBytes("UTF-8"));
                JSONObject reply;
                do { reply=new JSONObject(reader.readLine()); } while(reply.has("event"));
                if(!reply.has("return")) throw new IOException(reply.toString());
            }
            if(n==3&&!visible(dir,n))return false;
            if(!input)Viewer.present(dir,n);return true;
        } catch (Exception e) {
            try(FileWriter log=new FileWriter(dir.resolve("scan-errors").toFile(),true)){ log.write(e.toString()+"\n"); }
            catch(IOException ignored) {}
            throw new IllegalStateException(e);
        }
    }
}
