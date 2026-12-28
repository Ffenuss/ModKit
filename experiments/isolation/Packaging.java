package dev.modkit.slots.control;

import java.util.*;
import java.util.zip.*;

// Only structural features. Never used for authorization or package selection.
final class Packaging {
    static final int IL=1,MONO=2,UNREAL=4,GODOT=8,COCOS=16,FLUTTER=32,CORDOVA=64,RN=128;
    static final int UNKNOWN=0,ANDROID=256,PARTIAL=257,INVALID=258;
    static boolean valid(int n){return n>=0 && n<=INVALID;}
    private static final String[] ARCH={"arm64-v8a","armeabi-v7a","x86","x86_64"};
    private static final int[] MACHINE={183,40,3,62};
    private static final List<String> LIB=Arrays.asList("libunity.so","libil2cpp.so","libmonobdwgc-2.0.so",
        "libmono.so","libUnreal.so","libUE4.so","libgodot_android.so","libcocos.so","libcocos2djs.so",
        "libflutter.so","libapp.so","libreactnative.so");
    private static final String[] ASSET={
        "assets/bin/Data/Managed/Metadata/global-metadata.dat",
        "assets/bin/Data/Managed/Assembly-CSharp.dll",
        "assets/main.obb.png","assets/project.binary","assets/main.js","assets/src/settings.json",
        "assets/flutter_assets/AssetManifest.bin","assets/flutter_assets/AssetManifest.json",
        "assets/www/index.html","assets/www/cordova.js","assets/www/cordova_plugins.js",
        "assets/index.android.bundle"};
    private final boolean[] data=new boolean[ASSET.length];
    private final boolean[][] libs=new boolean[4][LIB.size()];
    private boolean invalid,hint,dex,arsc,other;
    int abiMask;
    private boolean elf(Index z,long offset,int size,int method,int arch)throws Exception{
        byte[] h=new byte[20];
        if(method==0)h=z.read(offset,20).array();
        else{
            Inflater inf=new Inflater(true);
            try{
                inf.setInput(z.read(offset,Math.min(size,4096)).array());
                for(int used=0;used<20;){
                    int n=inf.inflate(h,used,20-used);
                    if(n==0)return false;
                    used+=n;
                }
            }catch(DataFormatException e){return false;}
            finally{inf.end();}
        }
        return h[0]==127 && h[1]=='E' && h[2]=='L' && h[3]=='F' &&
            h[4]==(arch==0 || arch==3?2:1) && h[5]==1 && h[6]==1 &&
            h[16]==3 && h[17]==0 && (h[18]&255)==MACHINE[arch] && h[19]==0;
    }
    void entry(Index z,String name,long offset,long packed,long raw,int method)throws Exception{
        if(name.equals("classes.dex") && raw>=112)dex=true;
        if(name.equals("resources.arsc") && raw>=12)arsc=true;
        if(name.startsWith("assets/")){
            other=true;
            for(int k=0;k<data.length;k++)if(ASSET[k].equals(name)){
                hint=true;
                data[k]=raw>0 && packed>0;
            }
        }
        if(!name.startsWith("lib/"))return;
        other=true;
        String[] parts=name.split("/",4);
        if(parts.length!=3 || !parts[2].endsWith(".so"))return;
        int arch=Arrays.asList(ARCH).indexOf(parts[1]);
        if(raw>0)abiMask|=arch<0?16:1<<arch;
        int k=LIB.indexOf(parts[2]);
        if(k<0)return;
        hint=true;
        // At most four ABI directories times twelve exact library names.
        if(arch<0 || raw<64 || packed==0 || !elf(z,offset,(int)packed,method,arch)){invalid=true;return;}
        libs[arch][k]=true;
    }
    int result(){
        int hits=0;
        for(boolean[] l:libs){
            if(l[0] && l[1] && data[0])hits|=IL;
            if(l[0] && (l[2] || l[3]) && data[1])hits|=MONO;
            if((l[4] || l[5]) && data[2])hits|=UNREAL;
            if(l[6] && data[3])hits|=GODOT;
            if((l[7] || l[8]) && data[4] && data[5])hits|=COCOS;
            if(l[9] && l[10] && (data[6] || data[7]))hits|=FLUTTER;
            if(l[11] && data[11])hits|=RN;
        }
        if(data[8] && data[9] && data[10])hits|=CORDOVA;
        if(hits!=0)return hits;
        if(invalid)return INVALID;
        if(hint)return PARTIAL;
        return dex && arsc && !other ? ANDROID:UNKNOWN;
    }
    static String report(int code){
        if(code==ANDROID)return "Вероятно обычный Android · низкая уверенность. classes.dex и resources.arsc без lib/ и assets/.";
        if(code==INVALID)return "Не определено · библиотека пустая, ABI неизвестен или заголовок ELF не совпал.";
        if(code==PARTIAL)return "Не определено · нет полного сочетания файлов для одной архитектуры.";
        if(code<=0 || !valid(code))return "Не определено · недостаточно признаков.";
        String[] titles={"Unity IL2CPP","Unity Mono","Unreal","Godot","Cocos Creator","Flutter","Гибрид Cordova","React Native"};
        String[] reasons={"libunity + libil2cpp + global-metadata.dat","libunity + Mono + Assembly-CSharp.dll",
            "libUnreal или libUE4 и main.obb.png","libgodot_android и project.binary",
            "Cocos ELF, main.js и src/settings.json","libflutter + libapp + AssetManifest",
            "www/index.html, cordova.js и cordova_plugins.js","libreactnative и index.android.bundle"};
        List<String> found=new ArrayList<>();
        for(int i=0;i<titles.length;i++)if((code&(1<<i))!=0)found.add(titles[i]+" ("+reasons[i]+")");
        if(found.size()>1)return "Смешанные признаки · единый движок не определён. "+String.join(", ",found);
        return found.get(0)+" · "+(code==IL || code==MONO || code==FLUTTER?"высокая":"средняя")+" уверенность в типе упаковки.";
    }
}
