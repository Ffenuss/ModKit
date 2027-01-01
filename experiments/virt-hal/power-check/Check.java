class Check {
    public static void main(String[] args){
        PowerGate g=new PowerGate();
        assert !g.begin(0,false);
        assert g.begin(2,true)&&!g.begin(3,true);
        assert !g.timeout(30001)&&g.timeout(30002);
        assert !g.clean(0,true);
        assert g.begin(30004,true);
        String a="sync() after umount took",b="Reboot ending, jumping to kernel",c="reboot: System halted";
        assert !g.observe(a+b)&&!g.observe(c+a+b);
        String ok=a+" powerctl_shutdown_time_ms:7341:0 "+b+c;
        assert g.observe(ok)&&!g.observe(ok);
        assert !g.begin(80000,true);
        assert !g.clean(1,true)&&!g.clean(0,false)&&g.clean(0,true);
        PowerGate bad=new PowerGate();
        assert bad.observe(ok.replace(":0 ",":2 "))&&!bad.clean(0,true);
        System.out.println("PASS premature, duplicate, timeout, order, :2, failed sync and exit");
    }
}