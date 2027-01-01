package dev.modkit.rights;
import javax.net.ssl.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.spec.*;
import java.io.*;
import android.util.Log;
import static dev.modkit.rights.RightsClient.*;

public final class Phone extends android.app.Activity {
    static final int R=19441,S=19442;
    static final String P="{\"damagePercent\":150,\"game\":"+GAME+",\"name\":\"training\",\"revision\":1}";
    byte[] get(String n)throws Exception{
        try(InputStream in=getAssets().open(n)){return in.readAllBytes();}
    }
    java.security.cert.Certificate cert(String n)throws Exception{
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(get(n+".pem")));
    }
    RightsClient client(String who,boolean bad)throws Exception{
        KeyStore trust=KeyStore.getInstance("PKCS12"),id=KeyStore.getInstance("PKCS12");
        trust.load(null,null);id.load(null,null);
        trust.setCertificateEntry("issuer",cert(bad?"free":"ca"));
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
        PrivateKey k=KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(get(who+".der")));
        id.setKeyEntry("fixture",k,new char[0],new java.security.cert.Certificate[]{cert(who),cert("ca")});
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(id,new char[0]);
        SSLContext tls=SSLContext.getInstance("TLSv1.3");tls.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        KeyFactory f=KeyFactory.getInstance("Ed25519");
        String[] pins=new String(get(who+".txt"),"US-ASCII").split(" ");
        return new RightsClient(tls.getSocketFactory(),R,S,f.generatePublic(new X509EncodedKeySpec(get("rights.der"))),
            f.generatePublic(new X509EncodedKeySpec(get("store.der"))),pins[0],pins[1]);
    }
    int getProfile(RightsClient api,String name)throws Exception{
        return api.request(name,"dev.modkit.waveskit.game",2,"58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50","5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab");
    }
    static String requestBody(String t){return "{\"name\":\"training\",\"ticket\":"+t+"}";}
    interface Op{void run()throws Exception;}
    void denied(String label,Op op)throws Exception{
        try{op.run();}catch(SecurityException expected){pass(label);return;}
        throw new AssertionError(label);
    }
    void pass(String s){Log.i("RightsTest","PASS "+s);}
    void runTest()throws Exception{
        RightsClient free=client("free",false),vip=client("vip",false);
        check(getProfile(free,"base")==100);pass("free");
        check(getProfile(vip,"training")==150);pass("vip");
        denied("tier",()->getProfile(free,"training"));
        try{getProfile(client("vip",true),"training");throw new AssertionError();}
        catch(SSLHandshakeException expected){pass("tls");}
        String ticket=vip.post(R,"/v1/grants",P);
        denied("binding",()->free.post(S,"/v1/download",requestBody(ticket)));
        String delivered=vip.post(S,"/v1/download",requestBody(ticket));
        denied("replay",()->vip.post(S,"/v1/download",requestBody(ticket)));
        PublicKey key=KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(get("store.der")));
        check(verified(delivered,key).equals(P));
        denied("tamper",()->verified(delivered.replace("150,","151,"),key));
        String expiry=vip.post(R,"/v1/grants",P);
        Thread.sleep(32000);
        denied("expiry",()->vip.post(S,"/v1/download",requestBody(expiry)));
        String revoked=vip.post(R,"/v1/grants",P);
        Log.i("RightsTest","REVOKE");Thread.sleep(4000);
        denied("revocation",()->vip.post(S,"/v1/download",requestBody(revoked)));
        String base=free.post(R,"/v1/grants",P.replace("training","base").replace("150,","100,"));
        Log.i("RightsTest","STOP");Thread.sleep(4000);
        denied("outage",()->free.post(S,"/v1/download","{\"name\":\"base\",\"ticket\":"+base+"}"));
        pass("complete");
    }
    public void onCreate(android.os.Bundle b){
        super.onCreate(b);
        new Thread(()->{try{runTest();}catch(Throwable e){Log.e("RightsTest","FAILED",e);}}).start();
    }
}
