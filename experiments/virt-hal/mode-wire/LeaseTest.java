package dev.modkit.waveshost;
import java.util.HexFormat;
class Intake {
    static final String[] IDS={"","dev.modkit.waveskit.game"},HASH={"","a".repeat(64)};
    static final String CERT="b".repeat(64);
    static String hex(byte[] b){return HexFormat.of().formatHex(b);}
}
class LeaseTest {
    static String msg(String n){
        return "MODE1:"+n+":100.00:Result: Bundle[{mode=V1:"+n+":1:P:"+Intake.IDS[1]+":2:"+Intake.CERT+":"+Intake.HASH[1]+":3427f948-24c6-34db-a67e-16fcf23a8d03:"+"c".repeat(64)+":4d6f726e696e67:101000}]";
    }
    public static void main(String[] args){
        Lease a=new Lease(),b=new Lease();
        String old=msg(a.query(100));b.query(100);
        assert a.answer(old,1200).equals("Профиль · Morning");
        assert b.answer(old,1200).equals(Lease.UNKNOWN);
        assert a.answer(old,1300).equals(Lease.UNKNOWN);
        assert a.answer(msg(a.query(1500)),20000).equals(Lease.UNKNOWN);
        assert a.answer(msg(a.query(21000)).replace(Intake.CERT,"d".repeat(64)),22200).equals(Lease.UNKNOWN);
        assert a.answer(msg(a.query(23000)).replace(Intake.HASH[1],"e".repeat(64)),24200).equals(Lease.UNKNOWN);
        assert a.answer(msg(a.query(25000)),26200).equals("Профиль · Morning");
        assert a.state(42000).equals(Lease.UNKNOWN);
        String pending=msg(a.query(43000));a.clear();
        assert a.answer(pending,44200).equals(Lease.UNKNOWN);
        System.out.println("LEASE_OK replay cross-vm age certificate digest expiry disconnect");
    }
}