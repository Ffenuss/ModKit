package dev.modkit.indexprobe;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.*;
import java.nio.file.*;
import org.json.JSONObject;

/** Only inspect this run's own GPU, through the APK-private filesystem. */
final class Scanout {
    static void quitHalted(Path dir) throws Exception {
        try(LocalSocket socket=new LocalSocket()){
            socket.connect(new LocalSocketAddress(dir.resolve("gpu.qmp").toString(),LocalSocketAddress.Namespace.FILESYSTEM));
            socket.setSoTimeout(5000);
            BufferedReader r=new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));
            if(!new JSONObject(r.readLine()).has("QMP"))throw new IOException("QMP");
            for(String op:new String[]{"qmp_capabilities","quit"}){
                socket.getOutputStream().write((new JSONObject().put("execute",op).toString()+"\n").getBytes("UTF-8"));
                socket.getOutputStream().flush();
                JSONObject reply;
                do {reply=new JSONObject(r.readLine());} while(reply.has("event"));
                if(!reply.has("return"))throw new IOException(reply.toString());
            }
        }
    }
    private static long offset;
    private static boolean observed(Path dir,String gate)throws IOException{
        try(RandomAccessFile trace=new RandomAccessFile(dir.resolve("trace.log").toFile(),"r")){
            long end=trace.length();
            if(end>16777216)throw new IOException("trace bound");
            long from=Math.max(0,offset-512);
            if(from>end)from=0;
            trace.seek(from);
            byte[] chunk=new byte[(int)(end-from)];
            trace.readFully(chunk);
            boolean found=new String(chunk,"UTF-8").contains("WaveProof: "+gate);
            if(!found)offset=end;
            return found;
        }
    }
    static boolean take(android.app.Instrumentation test, Path dir, int n) {
        try (LocalSocket socket = new LocalSocket()) {
            socket.connect(new LocalSocketAddress(dir.resolve("gpu.qmp").toString(), LocalSocketAddress.Namespace.FILESYSTEM));
            socket.setSoTimeout(2500);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(),"UTF-8"));
            if (!new JSONObject(reader.readLine()).has("QMP")) throw new IOException("no greeting");
            String[] gates={"original ready","original Волна 1 · здоровье 20","profile Волна 1 · здоровье 15","return Волна 1 · здоровье 20","persisted Волна 1 · здоровье 15","restored Волна 1 · здоровье 20"};
            if(!observed(dir,gates[n]))return false;
            Thread.sleep(2000);
            for (String op : new String[]{"qmp_capabilities","screendump"}) {
                
                JSONObject request = new JSONObject().put("execute",op);
                if (op.equals("screendump")) request.put("arguments",new JSONObject().put("filename",dir.resolve("scan"+n+".ppm").toString()));
                socket.getOutputStream().write((request.toString()+"\n").getBytes("UTF-8"));
                JSONObject reply;
                do { reply=new JSONObject(reader.readLine()); } while(reply.has("event"));
                if(!reply.has("return")) throw new IOException(reply.toString());
            }
            byte[] raw=Files.readAllBytes(dir.resolve("scan"+n+".ppm"));
            if(raw.length<72000)return false;
            java.util.HashSet<Integer> palette=new java.util.HashSet<>();
            for(int k=30;k+2<raw.length && palette.size()<24;k+=51)
                palette.add((raw[k]&255)*65536+(raw[k+1]&255)*256+(raw[k+2]&255));
            if(palette.size()<24)return false;
            Viewer.present(dir,n);return true;
        } catch (Exception e) {
            try(FileWriter log=new FileWriter(dir.resolve("scan-errors").toFile(),true)){ log.write(e.toString()+"\n"); }
            catch(IOException ignored) {}
            throw new IllegalStateException(e);
        }
    }
}
