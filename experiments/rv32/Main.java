package dev.modkit.rvproof;
public final class Main extends android.app.Activity {
    static {System.loadLibrary("rvproof");}
    private static native String probe();
    protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        android.widget.TextView result=new android.widget.TextView(this);
        setContentView(result);
        new Thread(()->{
            String report=probe()+" abi="+android.os.Build.SUPPORTED_ABIS[0]+" uid="+android.os.Process.myUid();
            android.util.Log.i("RvProof",report);
            runOnUiThread(()->result.setText(report));
        }).start();
    }
}