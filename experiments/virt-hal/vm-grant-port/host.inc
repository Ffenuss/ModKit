    void attachGrants(String path,java.lang.Process owner){
        new Thread(()->{
            try(LocalSocket peer=new LocalSocket()){
                peer.connect(new LocalSocketAddress(path,LocalSocketAddress.Namespace.FILESYSTEM));
                DataInputStream in=new DataInputStream(peer.getInputStream());
                DataOutputStream out=new DataOutputStream(peer.getOutputStream());
                byte[] session=new byte[32];new java.security.SecureRandom().nextBytes(session);
                String boot=Intake.hex(session);
                dev.modkit.rights.TestAccess access=new dev.modkit.rights.TestAccess(this);
                for(int count=0;owner.isAlive()&&count<96;count++){
                    int op=in.readUnsignedByte();if(op>2)return;
                    byte[] challenge=new byte[32];in.readFully(challenge);
                    long start=SystemClock.elapsedRealtime();
                    byte[] answer=new byte[0];
                    try{
                        byte[] response=access.redeem(boot,Intake.HASH[0],(char)('0'+op),Intake.hex(challenge));
                        if(owner.isAlive()&&response.length<=285&&SystemClock.elapsedRealtime()-start<8000)answer=response;
                    }catch(Exception denied){android.util.Log.i("VMGrant","denied "+denied.getClass().getSimpleName());}
                    out.writeShort(answer.length);out.write(answer);out.flush();
                    android.util.Log.i("VMGrant","size="+answer.length+" ms="+(SystemClock.elapsedRealtime()-start));
                }
            }catch(Exception stopped){android.util.Log.i("VMGrant","closed "+stopped.getClass().getSimpleName());}
        },"grants").start();
    }
