package dev.modkit.waveshost;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

final class Lease {
    static final String UNKNOWN="Не подтверждено";
    private final SecureRandom rng=new SecureRandom();
    private String pending, label=UNKNOWN;
    private long issued, expires;
    synchronized String query(long now){
        if(pending!=null)clear();
        byte[] bytes=new byte[16];rng.nextBytes(bytes);
        issued=now;
        return pending=Intake.hex(bytes);
    }
    synchronized void clear(){pending=null;label=UNKNOWN;expires=0;}
    synchronized String state(long now){return now>=expires?UNKNOWN:label;}
    synchronized String answer(String line,long now){
        String nonce=pending;
        clear();
        if(nonce==null||now<issued||now-issued>12000||line==null||line.length()>650)return UNKNOWN;
        String start="MODE1:"+nonce+":Result: Bundle[{mode=V1:"+nonce+":";
        if(!line.startsWith(start)||!line.endsWith("}]"))return UNKNOWN;
        String[] v=line.substring(start.length(),line.length()-2).split(":",-1);
        if(v.length!=9||!v[0].matches("[1-9][0-9]{0,17}")||!Intake.IDS[1].equals(v[2])||
            !"2".equals(v[3])||!Intake.CERT.equals(v[4])||!Intake.HASH[1].equals(v[5])||
            !v[7].matches("[0-9a-f]{64}")||!v[8].matches("(?:[0-9a-f]{2}){1,80}"))return UNKNOWN;
        byte[] b=new byte[v[8].length()/2];
        for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(v[8].substring(i*2,i*2+2),16);
        String name=new String(b,StandardCharsets.UTF_8);
        if("O".equals(v[1])&&v[6].equals("base")&&"Оригинал".equals(name))label=name;
        else if("P".equals(v[1])&&v[6].matches("[a-f0-9]{8}-[a-f0-9]{4}-3[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")&&
            name.matches("[A-Za-zА-Яа-яЁё0-9][A-Za-zА-Яа-яЁё0-9 _-]{0,19}")&&name.equals(name.trim()))label="Профиль · "+name;
        expires=issued+15000;
        return label;
    }
}
