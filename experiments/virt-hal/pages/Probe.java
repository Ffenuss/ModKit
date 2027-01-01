package dev.modkit.pages;
public class Probe extends android.app.Activity {
 public void onCreate(android.os.Bundle state){
  super.onCreate(state);
  new Thread(()->{
   try{
    long page=android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE);
    Process p=new ProcessBuilder(getApplicationInfo().nativeLibraryDir+"/libvirtprobe.so","--version").start();
    String line=new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream())).readLine();
    if(p.waitFor()==0)android.util.Log.i("PageProbe",page+" "+line);
   }catch(Exception e){throw new IllegalStateException(e);}
  }).start();
 }
}
