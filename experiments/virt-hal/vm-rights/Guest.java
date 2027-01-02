package dev.modkit.rights;
import java.security.*;
import java.io.*;
public final class Guest {
    private final android.content.Context c;
    public Guest(android.content.Context c){this.c=c;}
    static void check(boolean ok){if(!ok)throw new SecurityException();}
    static String hex(byte[] b){
        StringBuilder out=new StringBuilder();
        for(byte n:b)out.append(String.format(java.util.Locale.ROOT,"%02x",n&255));
        return out.toString();
    }
    public long[] check(String account,String name,String id,String hash,String cert)throws Exception{
        check("dev.modkit.waveskit.game".equals(id)&&"GAME_PIN".equals(hash)&&"CERT_PIN".equals(cert));
        android.content.pm.PackageManager pm=c.getPackageManager();
        android.content.pm.ProviderInfo pi=pm.resolveContentProvider("dev.modkit.relay.grants",0);
        check(pi!=null&&"dev.modkit.relay".equals(pi.packageName)&&
            pm.checkSignatures(c.getPackageName(),pi.packageName)==android.content.pm.PackageManager.SIGNATURE_MATCH);
        String selector="free".equals(account)?("base".equals(name)?"0":"2"):"1";
        byte[] nonce=new byte[32];new SecureRandom().nextBytes(nonce);
        android.os.Bundle reply=c.getContentResolver().call(android.net.Uri.parse("content://dev.modkit.relay.grants"),"lease2",selector+hex(nonce),null);
        byte[] frame=reply.getByteArray("lease");
        check(frame!=null&&frame.length>=64&&frame.length<=512);
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(frame));
        byte[] msg=in.readNBytes(213);
        Signature signature=Signature.getInstance("SHA256withECDSA");
        signature.initVerify(KeyFactory.getInstance("EC").generatePublic(new java.security.spec.X509EncodedKeySpec(android.util.Base64.decode("STORE_PUB",0))));
        signature.update(msg);check(signature.verify(in.readAllBytes()));
        DataInputStream data=new DataInputStream(new ByteArrayInputStream(msg));
        check(data.readInt()==0x574c5332);
        int percent=data.readUnsignedByte();
        check(percent==("0".equals(selector)?100:150)&&!"2".equals(selector));
        long issued=data.readLong(),exp=data.readLong();
        check(MessageDigest.isEqual(nonce,data.readNBytes(32)));
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream raw=new FileInputStream(c.getApplicationInfo().sourceDir)){
            byte[] buf=new byte[65536];int n;
            while((n=raw.read(buf))!=-1)d.update(buf,0,n);
        }
        check(MessageDigest.isEqual(d.digest(),data.readNBytes(32)));
        check(hash.equals(hex(data.readNBytes(32)))&&cert.equals(hex(data.readNBytes(32))));
        check(data.readNBytes(32).length==32&&("0".equals(selector)?"FREE_SESSION":"VIP_SESSION").equals(hex(data.readNBytes(32)))&&data.available()==0);
        long now=System.currentTimeMillis()/1000;
        check(issued<=now&&now<exp&&exp-issued==30);
        return new long[]{percent,exp};
    }
}
