package dev.modkit.slots.control;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import dev.modkit.slots.Schema;

/** A bounded UTF-8 document. The checksum detects corruption, never grants trust. */
final class Transfer {
    static final int LIMIT=2048;
    final Pin pin;
    final long version;
    final String name,wire;
    Transfer(Pin pin,long version,String name,String wire) {
        this.pin=pin; this.version=version; this.name=name; this.wire=wire;
    }

    static String checksum(String body) throws Exception {
        return Archive.hex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8)));
    }

    byte[] bytes() throws Exception {
        String body=String.join("\n","MODKIT/1",pin.pkg,Long.toString(version),pin.cert,
            pin.hash(version),pin.declaration(version),name,wire)+"\n";
        byte[] encoded=(body+checksum(body)+"\n").getBytes(StandardCharsets.UTF_8);
        if (encoded.length>LIMIT) throw new IOException();
        return encoded;
    }

    static Transfer parse(InputStream in) throws Exception {
        byte[] buffer=new byte[LIMIT+1];
        int used=0;
        while (used<buffer.length) {
            int n=in.read(buffer,used,buffer.length-used);
            if (n<0) break;
            if (n==0) throw new IOException();
            used+=n;
        }
        if (used>LIMIT) throw new IOException();
        String data=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buffer,0,used)).toString();
        String[] p=data.split("\n",-1);
        if (p.length!=10 || !p[9].isEmpty() || !p[0].equals("MODKIT/1")
            || !p[8].matches("[a-f0-9]{64}") || !checksum(data.substring(0,data.length()-65)).equals(p[8]))
            throw new IOException();
        Pin pin=Pin.lookup(p[1]);
        if (pin==null) throw new Rejected("Приложения нет в каталоге");
        long v=Long.parseLong(p[2]);
        if (!Long.toString(v).equals(p[2]) || !pin.matches(v,p[3],p[5],p[4]))
            throw new Rejected("Не совпадают версия, сертификат или APK");
        return new Transfer(pin,v,p[6],p[7]);
    }

    static final class Rejected extends IOException {
        Rejected(String message) { super(message); }
    }
}
