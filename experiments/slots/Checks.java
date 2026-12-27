package dev.modkit.slots.control;

import android.app.Instrumentation;
import android.os.Bundle;
import android.content.Context;
import java.io.*;

public final class Checks extends Instrumentation {
    public void onCreate(Bundle args) { super.onCreate(args); start(); }
    private static void require(boolean ok) {
        if (!ok) throw new AssertionError("unexpected import result");
    }
    public void onStart() {
        Bundle b = new Bundle();
        try {
            Context c = getTargetContext();
            String game = c.getPackageManager().getApplicationInfo("dev.modkit.slots.game",0).sourceDir;
            try (InputStream src = new FileInputStream(game)) {
                ImportApk.Report r = ImportApk.inspect(c,src,-1);
                require(r.pinned() && r.text.contains("dev.modkit.slots.game") && r.version==1);
            }
            try (InputStream src = new FileInputStream(c.getApplicationInfo().sourceDir)) {
                ImportApk.Report r = ImportApk.inspect(c,src,-1);
                require(!r.pinned() && r.text.contains("не определён"));
            }
            for (long size:new long[]{Archive.MAX+1,-1}) {
                try {
                    ImportApk.inspect(c,new ByteArrayInputStream(new byte[48]),size);
                    throw new AssertionError("invalid archive accepted");
                } catch (Archive.Invalid e) {
                    require(e.getMessage().equals(size<0 ? Archive.BAD : Archive.LIMIT));
                }
            }
            try (InputStream src=new FileInputStream(game) {
                public int read(byte[] buf) throws IOException {
                    int n=super.read(buf);
                    Thread.currentThread().interrupt();
                    return n;
                }
            }) {
                ImportApk.inspect(c,src,-1);
                throw new AssertionError("cancellation ignored");
            } catch (InterruptedIOException expected) {
                Thread.interrupted();
            }
            require(!new File(c.getCacheDir(),"static-import.apk").exists());
            b.putString("result","IMPORT_OK pinned, report-only, unknown engine, limit, corrupt, cancel, cleanup");
            finish(-1,b);
        } catch (Throwable error) {
            b.putString("result",android.util.Log.getStackTraceString(error));
            finish(0,b);
        }
    }
}
