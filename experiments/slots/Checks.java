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
            String raw=c.getPackageManager().getActivityInfo(
                new android.content.ComponentName("dev.modkit.slots.game","dev.modkit.slots.game.Variant"),
                android.content.pm.PackageManager.GET_META_DATA).metaData.getString("dev.modkit.slots.contract");
            dev.modkit.slots.Schema schema=new dev.modkit.slots.Schema(raw);
            String valid="v3;size=24;tips=false;theme=Светлая;route=Короткий;pace=Обычно;practice=false";
            require(schema.encode(schema.decode(valid)).equals(valid));
            for (String bad:new String[]{valid.replace("24","37"),valid.replace("24","19"),
                    valid.replace("tips","unknown"),valid.replace("false","1"),valid.replace("Светлая","other"),
                    valid.replace("Короткий","other"),valid.replace("Обычно","0"),valid.replace("practice=false","practice=1"),valid.replace("v3","v2"),valid+";tips=true",valid.replace(";tips=false","")}) {
                try { schema.decode(bad); throw new AssertionError("invalid value accepted"); }
                catch (IllegalArgumentException expected) {}
            }
            for (String bad:new String[]{raw.replace("18,30,6","30,18,6"),raw.replace("18,30,6","18,30,0"),
                    raw.replace("tips:bool","practice:bool"),raw.replace("tips:bool","tips:script"),raw.replace(":Помощь",":"),raw.replace("v3;","v1;"),raw.replace(":24:",":31:")}) {
                try { new dev.modkit.slots.Schema(bad); throw new AssertionError("invalid declaration accepted"); }
                catch (IllegalArgumentException expected) {}
            }
            b.putString("schema","SCHEMA_OK 11 invalid profiles, 7 invalid declarations");
            Pin g=Pin.lookup("dev.modkit.slots.game"), book=Pin.lookup("dev.modkit.slots.reader");
            require(Pin.lookup("untrusted")==null && !g.matches(1,g.cert,book.spec,g.first)
                && !g.matches(1,book.cert,g.spec,book.first) && !g.matches(1,"",g.spec,g.first)
                && !g.matches(2,g.cert,g.spec,g.first) && !book.matches(3,book.cert,book.spec,book.second));
            String changed=Archive.hex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(raw.replace("tips:bool","extra:bool").getBytes("UTF-8")));
            require(!g.matches(1,g.cert,changed,g.first));
            String other=c.getPackageManager().getActivityInfo(
                new android.content.ComponentName(book.pkg,book.pkg+".Variant"),
                android.content.pm.PackageManager.GET_META_DATA).metaData.getString("dev.modkit.slots.contract");
            try { new dev.modkit.slots.Schema(other).decode(valid); throw new AssertionError("cross-app profile"); }
            catch (IllegalArgumentException expected) {}
            b.putString("catalog","PIN_OK foreign schema, cross-app profile, signer, version and APK denied");
            Transfer sample=new Transfer(g,1,"Sample",valid);
            Transfer parsed=Transfer.parse(new ByteArrayInputStream(sample.bytes()));
            require(parsed.pin==g && parsed.version==1 && parsed.name.equals("Sample") && parsed.wire.equals(valid));
            for (byte[] bad:new byte[][]{new byte[2049],new byte[]{(byte)255},new byte[0],
                    new byte[]{1,2,3}}) {
                try { Transfer.parse(new ByteArrayInputStream(bad)); throw new AssertionError("invalid file"); }
                catch (IOException expected) {}
            }
            b.putString("transfer","BOUNDED_OK size, encoding, empty, malformed");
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
