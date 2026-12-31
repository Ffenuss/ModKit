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
        if(nonce==null||now<issued||now-issued>60000||line==null||line.length()>650)return UNKNOWN;
        String prefix="MODE1:"+nonce+":";
        if(!line.startsWith(prefix))return UNKNOWN;
        int split=line.indexOf(':',prefix.length());
        if(split<0)return UNKNOWN;
        String clock=line.substring(prefix.length(),split);
        if(!clock.matches("[0-9]{1,8}[.][0-9]{2}"))return UNKNOWN;
        long received=10*Long.parseLong(clock.replace(".",""));
        String start=prefix+clock+":Result: Bundle[{mode=V1:"+nonce+":";
        if(!line.startsWith(start)||!line.endsWith("}]"))return UNKNOWN;
        String[] v=line.substring(start.length(),line.length()-2).split(":",-1);
        if(v.length!=10||!v[0].matches("[1-9][0-9]{0,17}")||!Intake.IDS[1].equals(v[2])||
            !"2".equals(v[3])||!Intake.CERT.equals(v[4])||!Intake.HASH[1].equals(v[5])||
            !v[7].matches("[0-9a-f]{64}")||!v[8].matches("(?:[0-9a-f]{2}){1,80}"))return UNKNOWN;
        if(!v[9].matches("[0-9]{1,12}"))return UNKNOWN;
        long preparation=Long.parseLong(v[9])-received;
        if(preparation<0||preparation>now-issued+100)return UNKNOWN;
        long age=Math.max(0,now-issued-preparation)+100;
        if(age>12000)return UNKNOWN;
        byte[] b=new byte[v[8].length()/2];
        for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(v[8].substring(i*2,i*2+2),16);
        String name=new String(b,StandardCharsets.UTF_8);
        if("O".equals(v[1])&&v[6].equals("base")&&"Оригинал".equals(name))label=name;
        else if("P".equals(v[1])&&v[6].matches("[a-f0-9]{8}-[a-f0-9]{4}-3[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")&&
            name.matches("[A-Za-zА-Яа-яЁё0-9][A-Za-zА-Яа-яЁё0-9 _-]{0,19}")&&name.equals(name.trim()))label="Профиль · "+name;
        expires=now+15000-age;
        return label;
    }
}
