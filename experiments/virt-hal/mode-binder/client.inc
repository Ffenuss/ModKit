    android.os.IBinder issuer;
    long deadline;
    boolean leaseOk(){return issuer==null||(issuer.isBinderAlive()&&android.os.SystemClock.elapsedRealtime()<deadline);}
    void expired(){if(!isDestroyed()&&!isFinishing()){mode=null;dropSamples();setResult(93);finish();}}
    @Override protected void onResume(){super.onResume();if(!leaseOk())expired();}
    TextView modeBadge;
    Thread worker;
    long displayed;
    static final java.util.concurrent.atomic.AtomicLong samples=new java.util.concurrent.atomic.AtomicLong();
    void dropSamples(){
        if(worker!=null)worker.interrupt();
        worker=null;
        if(modeBadge!=null)modeBadge.setText("Статус · Не подтверждено");
    }
    void beginSamples(android.os.IBinder token){
        dropSamples();
        if(getPackageManager().checkSignatures(getPackageName(),"dev.modkit.bridge")!=android.content.pm.PackageManager.SIGNATURE_MATCH)return;
        dev.modkit.bridge.IMode remote=dev.modkit.bridge.IMode.Stub.asInterface(token);
        worker=new Thread(()->{
            Thread thread=Thread.currentThread();
            try{
                while(!thread.isInterrupted()){
                    String query=remote.challenge(1);
                    long seq=samples.incrementAndGet();
                    java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<>(()->{
                        if(worker!=thread||!leaseOk()||mode==null||!hasWindowFocus()||isFinishing()||isDestroyed())return null;
                        return mode;
                    });
                    runOnUiThread(task);
                    String current=task.get(2,java.util.concurrent.TimeUnit.SECONDS);
                    String result="Не подтверждено";
                    if(current!=null){
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(remote.submit(query,seq,now,"V1:"+query+":"+seq+":"+current+":"+now))result=remote.confirmed();
                    }
                    String state=result;
                    runOnUiThread(()->{
                        if(thread!=worker||modeBadge==null)return;
                        modeBadge.setText("Статус · "+(hasWindowFocus()&&java.util.Objects.equals(current,mode)?state:"Не подтверждено"));
                        displayed=seq;
                        modeBadge.postDelayed(()->{if(worker==thread&&modeBadge!=null&&displayed==seq)modeBadge.setText("Статус · Не подтверждено");},3500);
                    });
                    Thread.sleep(1300);
                }
            }catch(Exception lost){runOnUiThread(()->{if(worker==thread)dropSamples();});}
        },"mode-sample");
        worker.start();
    }
