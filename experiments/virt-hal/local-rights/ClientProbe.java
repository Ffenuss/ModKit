package dev.modkit.rights;
import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.security.cert.CertificateFactory;
import javax.net.ssl.*;

public class ClientProbe {
    public static void main(String[] args)throws Exception{
        KeyStore ca=KeyStore.getInstance("PKCS12");ca.load(null,null);
        ca.setCertificateEntry("ca",CertificateFactory.getInstance("X.509").generateCertificate(Files.newInputStream(Path.of("ca.pem"))));
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(ca);
        KeyStore client=KeyStore.getInstance("PKCS12");
        char[] pass=System.getenv("PROBE_PASS").toCharArray();
        client.load(Files.newInputStream(Path.of("probe.p12")),pass);
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(client,pass);
        SSLContext tls=SSLContext.getInstance("TLSv1.3");tls.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        KeyFactory f=KeyFactory.getInstance("Ed25519");
        PublicKey rights=f.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(Path.of("rights.der"))));
        PublicKey store=f.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(Path.of("store.der"))));
        RightsClient api=new RightsClient(tls.getSocketFactory(),Integer.parseInt(args[0]),Integer.parseInt(args[1]),rights,store,args[2],args[3]);
        int value;
        try{value=api.request(args[4],"dev.modkit.waveskit.game",2,"58625dc206ae71440ea4786b68e7fc96f6504894c308e3ee8fd88ac9122dec50","5c37438e3684451a744ab04ca99dd38796a370c8938b3f2893f9d02009f1fcab");}
        catch(SecurityException e){value=-1;}
        if(value!=Integer.parseInt(args[5]))throw new AssertionError(value);
        System.out.println("PASS Java client "+value);
    }
}
