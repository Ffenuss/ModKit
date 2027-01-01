// SPDX-License-Identifier: MIT
// One instance per QEMU process. Values from the UI never stand for shutdown evidence.
final class PowerGate {
    private long deadline;
    private boolean halted,flushed;
    synchronized boolean begin(long now,boolean ready){
        if(!ready||halted||deadline!=0||now<0)return false;
        deadline=now+30000;
        return true;
    }
    synchronized boolean timeout(long now){
        if(halted||deadline==0||now<deadline)return false;
        deadline=0;
        return true;
    }
    synchronized boolean observe(String uart){
        if(halted)return false;
        int a=uart.lastIndexOf("sync() after umount took");
        int b=uart.lastIndexOf("Reboot ending, jumping to kernel");
        int c=uart.lastIndexOf("reboot: System halted");
        halted=a>=0&&b>a&&c>b;
        flushed=halted&&java.util.regex.Pattern.compile("powerctl_shutdown_time_ms:[0-9]+:0(?![0-9])").matcher(uart).find();
        return halted;
    }
    synchronized boolean clean(int exit,boolean synced){return halted&&flushed&&exit==0&&synced;}
}
