package dev.modkit.indexprobe;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.file.*;
import org.json.JSONObject;

/** Only inspect this run's own GPU, through the APK-private filesystem. */
final class Scanout {
    static void take(android.app.Instrumentation test, Path dir, int n) {
        try (LocalSocket socket = new LocalSocket()) {
            socket.connect(new LocalSocketAddress(dir.resolve("gpu.qmp").toString(), LocalSocketAddress.Namespace.FILESYSTEM));
            socket.setSoTimeout(2500);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));
            if (!new JSONObject(reader.readLine()).has("QMP")) throw new IOException("no greeting");
            boolean input=n==2 && new String(Files.readAllBytes(dir.resolve("trace.log")),"UTF-8").contains("GuestFrame: draw=0");
            for (String op : input ? new String[]{"qmp_capabilities","screendump","send-key"} : new String[]{"qmp_capabilities","screendump"}) {
                
                JSONObject request = new JSONObject().put("execute",op);
                if (op.equals("screendump")) request.put("arguments",new JSONObject().put("filename",dir.resolve("scan"+n+".ppm").toString()));
                if (input && op.equals("send-key")) {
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
            if(!input)Viewer.present(dir,n);
        } catch (Exception e) {
            try(FileWriter log=new FileWriter(dir.resolve("scan-errors").toFile(),true)){ log.write(e.toString()+"\n"); }
            catch(IOException ignored) {}
        }
    }
}
