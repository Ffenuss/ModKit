from pathlib import Path
p=Path("experiments/virt-hal/waves-product/Machine.java")
s=p.read_text()
d=p.parent.parent/"power-check"
s=s.replace("public final class Machine", (d/"PowerGate.java").read_text()+"\npublic final class Machine")
s=s.replace('    volatile boolean running=true;', '    final PowerGate gate=new PowerGate();\n    volatile boolean running=true;')
s=s.replace('if(tail.contains("reboot: System halted")&&tail.contains("sync() after umount took")&&tail.contains("Reboot ending, jumping to kernel")){','''if(gate.timeout(SystemClock.elapsedRealtime()))status("Выключение не подтверждено. Проверьте экран Android.");
                    if(gate.observe(tail)){''')
s=s.replace('throw new IOException("quit");','''throw new IOException("quit");
                        try(RandomAccessFile disk=new RandomAccessFile(raw.toFile(),"rw")){disk.getFD().sync();}
                        android.util.Log.i("VMTime","QEMU exit=0 disk sync=ok");
                        if(!gate.clean(p.exitValue(),true))throw new IOException("unclean guest unmount");''')
s=s.replace('long[] last={-100000L};','').replace('String request=now-last[0]<90000?"power-long":"power-menu";','''if(!gate.begin(now,guestReady)){status("Запрос уже отправлен или система загружается");return true;}
                    String request="power-long";''').replace('last[0]=now;','')
a=s.index('else if(e.equals("power-menu"))')
b=s.index('else send("send-key"',a)
s=s[:a]+'''else if(e.equals("power-long")){
                            powerEdge(true);
                            releaseAt=SystemClock.elapsedRealtime()+2600;
                        }
                        
                        '''+s[b:]
s=s.replace('    void send(String op','''    void powerEdge(boolean down)throws Exception{
        JSONObject key=new JSONObject().put("type","qcode").put("data","power");
        JSONObject detail=new JSONObject().put("key",key).put("down",down);
        JSONObject edge=new JSONObject().put("type","key").put("data",detail);
        send("input-send-event",new JSONObject().put("events",new JSONArray().put(edge)));
        android.util.Log.i("VMTime","Power edge down="+down);
    }
    void send(String op''')
s=s.replace('long hotUntil=0','long releaseAt=0,hotUntil=0').replace('while(p.isAlive()){','''while(p.isAlive()){
                    if(releaseAt!=0&&SystemClock.elapsedRealtime()>=releaseAt){
                        powerEdge(false);releaseAt=0;
                    }''')
assert 'gate.observe(tail)' in s and 'gate.clean(' in s
p.write_text(s)

s=p.read_text()
s=s.replace('for(String event:tail.split','''if(tail.contains("permissive=0")&&steps.add("permissive=0"))
                            android.util.Log.i("VMTime","audit denial permissive=0");
                        for(String event:tail.split''')
s=s.replace('На рабочем столе нажмите «Список» → Import. Подтвердите установку обоих приложений.', '«Список» → Import. Выключение: дважды смахните сверху вниз → ⏻ → Power off.')
p.write_text(s)

s=p.read_text().replace('    void display(File ppm)', '''    byte[] previousScanout;
    int duplicateFrames;
    void display(File ppm)''')
s=s.replace('int[] pixels=new int[360*640];','''if(java.util.Arrays.equals(data,previousScanout)){duplicateFrames++;return;}
        previousScanout=data;
        int[] pixels=new int[360*640];''')
s=s.replace('" capture_ms="+spent','" capture_ms="+spent+" same="+duplicateFrames')
s=s.replace('interval=before;frames=spent=0;', 'interval=before;frames=spent=0;duplicateFrames=0;')
assert 'previousScanout=data' in s
p.write_text(s)
