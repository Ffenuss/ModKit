package dev.modkit.rights;

import javax.net.ssl.*;
import java.net.URL;
import java.io.*;
import java.security.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

/** Android API 35 / JVM. Exact offline/3 test catalog only. Run off the UI thread. */
public final class RightsClient {
    static final String GAME="{\"apk\":\"58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50\",\"cert\":\"5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab\",\"package\":\"dev.modkit.waveskit.game\",\"schema\":\"offline/3\",\"version\":2}";
    private final SSLSocketFactory tls;
    private final int auth,store;
    private final PublicKey grant,content;
    private final String session,subject;
    public RightsClient(SSLSocketFactory tls,int auth,int store,PublicKey grant,PublicKey content,String session,String subject){
        this.tls=tls;this.auth=auth;this.store=store;this.grant=grant;this.content=content;
        check(session.matches("[0-9a-f]{64}")&&subject.matches("[0-9a-f]{32}"));
        this.session=session;this.subject=subject;
    }
    static void check(boolean value){if(!value)throw new SecurityException("denied");}
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static String hash(String s)throws Exception{
        StringBuilder b=new StringBuilder();
        for(byte v:MessageDigest.getInstance("SHA-256").digest(bytes(s)))b.append(String.format(java.util.Locale.ROOT,"%02x",v&255));
        return b.toString();
    }
    static final class ExplicitKey implements PublicKey {
        final Provider provider;
        final PublicKey delegate;
        ExplicitKey(Provider provider,byte[] x509)throws Exception{
            this.provider=provider;
            delegate=KeyFactory.getInstance("Ed25519",provider).generatePublic(new java.security.spec.X509EncodedKeySpec(x509));
        }
        public String getAlgorithm(){return delegate.getAlgorithm();}
        public String getFormat(){return delegate.getFormat();}
        public byte[] getEncoded(){return delegate.getEncoded();}
    }
    static String verified(String signed,PublicKey key)throws Exception{
        Matcher m=Pattern.compile("\\{\"body\":(\\{.*\\}),\"signature\":\"([0-9a-f]{128})\"\\}").matcher(signed);
        check(m.matches());
        byte[] sig=new byte[64];
        for(int i=0;i<64;i++)sig[i]=(byte)Integer.parseInt(m.group(2).substring(i*2,i*2+2),16);
        Signature v=key instanceof ExplicitKey?Signature.getInstance("Ed25519",((ExplicitKey)key).provider):Signature.getInstance("Ed25519");
        v.initVerify(key instanceof ExplicitKey?((ExplicitKey)key).delegate:key);v.update(bytes(m.group(1)));check(v.verify(sig));
        return m.group(1);
    }
    String post(int port,String path,String json)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://127.0.0.1:"+port+path).openConnection();
        try{
            c.setSSLSocketFactory(tls);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setConnectTimeout(4000);c.setReadTimeout(5000);
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setFixedLengthStreamingMode(json.length());
            c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()){out.write(bytes(json));}
            check(c.getResponseCode()==200);
            try(InputStream in=c.getInputStream()){
                byte[] buf=in.readNBytes(16385);
                check(buf.length<=16384);
                for(byte b:buf)check(b>=32&&b<=126);
                return new String(buf,StandardCharsets.US_ASCII);
            }
        }finally{c.disconnect();}
    }
    static byte[] raw(String hex){
        byte[] b=new byte[32];for(int i=0;i<32;i++)b[i]=(byte)Integer.parseInt(hex.substring(2*i,2*i+2),16);
        return b;
    }
    static String nonce(){
        byte[] raw=new byte[32];new SecureRandom().nextBytes(raw);
        return String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,raw));
    }
    public byte[] request(String challenge,String boot,String manager,String name,String packageId,int version,String apkHash,String certHash)throws Exception{
        check(name.equals("base")||name.equals("training"));
        check(GAME.equals("{\"apk\":\""+apkHash+"\",\"cert\":\""+certHash+"\",\"package\":\""+packageId+"\",\"schema\":\"offline/3\",\"version\":"+version+"}"));
        int percent=name.equals("base")?100:150;
        String profile="{\"damagePercent\":"+percent+",\"game\":"+GAME+",\"name\":\""+name+"\",\"revision\":1}";
        check(boot.matches("[a-f0-9]{64}")&&manager.matches("[a-f0-9]{64}"));
        String scope="{\"boot\":\""+boot+"\",\"manager\":\""+manager+"\",\"request\":\""+challenge+"\"}";
        String ticket=post(auth,"/v2/grants","{\"binding\":"+scope+","+profile.substring(1));
        String body=verified(ticket,grant);
        String binding=",\"game\":"+GAME+",\"hash\":\""+hash(profile)+"\",\"iat\":";
        String ending=",\"revision\":1,\"session\":\""+session+"\",\"sub\":\""+subject+"\"}";
        Matcher m=Pattern.compile("\\{\"aud\":\"vm-profiles-v2\",\"binding\":"+Pattern.quote(scope)+",\"epoch\":[0-9]{1,12},\"exp\":([0-9]{10})"+
            Pattern.quote(binding)+"([0-9]{10}),\"iss\":\"vm-rights-v2\",\"jti\":\"[a-f0-9]{40}\",\"name\":\""+name+"\",\"nbf\":([0-9]{10})"+Pattern.quote(ending)).matcher(body);
        check(m.matches());
        long exp=Long.parseLong(m.group(1)),iat=Long.parseLong(m.group(2)),now=System.currentTimeMillis()/1000;
        // An emulator clock can trail the issuer across a second boundary.
        // Never redeem early. Reject larger skew instead of extending validity.
        if(iat>now && iat-now<=2){
            try{Thread.sleep(Math.max(0,Math.min(2010,iat*1000-System.currentTimeMillis()+10)));}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw interrupted;}
            now=System.currentTimeMillis()/1000;
        }
        check(iat==Long.parseLong(m.group(3))&&iat<=now&&now<exp&&exp-iat==30);
        String envelope=post(store,"/v2/download","{\"binding\":"+scope+",\"name\":\""+name+"\",\"ticket\":"+ticket+"}");
        String redeemed=verified(envelope,content);
        String prefix="{\"binding\":"+scope+",\"profile\":";
        String suffix=",\"ticket_hash\":\""+hash(ticket)+"\"}";
        check(redeemed.startsWith(prefix)&&redeemed.endsWith(suffix));
        String[] pair=redeemed.substring(prefix.length(),redeemed.length()-suffix.length()).split(",\"receipt\":\"", -1);
        check(pair.length==2&&verified(pair[0],content).equals(profile));
        check(pair[1].matches("[0-9a-f]{556,570}\"")&&pair[1].length()%2==1);
        byte[] wire=new byte[pair[1].length()/2];
        for(int i=0;i<wire.length;i++)wire[i]=(byte)Integer.parseInt(pair[1].substring(2*i,2*i+2),16);
        check(java.util.Arrays.equals(java.util.Arrays.copyOfRange(wire,149,181),raw(boot)));
        check(java.util.Arrays.equals(java.util.Arrays.copyOfRange(wire,181,213),raw(session)));
        now=System.currentTimeMillis()/1000;
        check(now>=iat&&now<exp);
        return wire;
    }
}
