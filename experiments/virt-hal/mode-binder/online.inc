    // Local integration fixture only. Never write a downloaded setting into a saved slot.
    private final android.os.Handler rightsHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private int generation;
    private boolean checking, remoteActive;
    private String onlineState="Тестовые права · подключение только на этом устройстве";
    private void endRemote(boolean denied){
        generation++;
        rightsHandler.removeCallbacksAndMessages(null);
        checking=false;
        if(remoteActive)finishActivity(92);
        remoteActive=false;
        onlineState=denied?"Оригинал · профиль недоступен":"Оригинал";
        if(resumed&&!isFinishing())render();
    }
    private void online(String account,String name){
        if(checking||remoteActive||!hasWindowFocus()||verified()!=2||!schema.match)return;
        checking=true;
        onlineState="Проверка права и подписи…";
        render();
        renewRight(++generation,account,name);
    }
    private void renewRight(int epoch,String account,String name){
        if(epoch!=generation)return;
        final String pkg=target,apk=pin.hash(2),cert=pin.cert;
        final long start=android.os.SystemClock.elapsedRealtime();
        new Thread(()->{
            long[] result;
            try{result=new dev.modkit.rights.TestAccess(this).check(account,name,pkg,apk,cert);}
            catch(Exception denied){result=new long[]{0,0};}
            final int percent=(int)result[0];
            final long until=android.os.SystemClock.elapsedRealtime()+Math.min(25000L,result[1]*1000L-System.currentTimeMillis());
            runOnUiThread(()->{
                if(epoch!=generation||isDestroyed()||isFinishing())return;
                if(until<=android.os.SystemClock.elapsedRealtime()||percent!=("training".equals(name)?150:100)||!target.equals(pkg)||verified()!=2||
                   !apk.equals(pin.hash(2))||android.os.SystemClock.elapsedRealtime()-start>12000){
                    endRemote(true);return;
                }
                if(!remoteActive){
                    if(!resumed||!hasWindowFocus()){endRemote(true);return;}
                    Map<String,String> vals=new LinkedHashMap<>();
                    for(dev.modkit.waveskit.Schema.Field field:schema.fields)vals.put(field.id,field.initial);
                    vals.put("enabled",Boolean.toString(percent==150));
                    vals.put("percent",Integer.toString(percent));
                    String wire=schema.encode(vals);
                    String token=UUID.randomUUID().toString().replace("-","");
                    android.os.Bundle lifetime=new android.os.Bundle();
                    lifetime.putBinder("issuer",new android.os.Binder());
                    lifetime.putLong("deadline",until);
                    Intent request=new Intent(target+".v3.D").setComponent(endpoint())
                        .putExtra("sha256",apk).putExtra("declaration",pin.declaration(2))
                        .putExtra("online",lifetime).putExtra("identity",token).putExtra("settings",wire)
                        .putExtra("version",2L).putExtra("name",percent==100?"Free":"VIP");
                    try{startActivityForResult(request,92);remoteActive=true;}
                    catch(RuntimeException refused){endRemote(true);return;}
                }
                rightsHandler.removeCallbacksAndMessages(null);
                rightsHandler.postDelayed(()->renewRight(epoch,account,name),6000);
                rightsHandler.postDelayed(()->{if(generation==epoch)endRemote(true);},19000);
            });
        },"online-rights").start();
    }
