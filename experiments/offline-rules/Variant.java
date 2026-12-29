// SPDX-License-Identifier: MIT
package dev.modkit.offline.exercise;

import android.content.Intent;
import android.content.pm.*;
import dev.modkit.offline.Main;
import dev.modkit.offline.Arena;
import dev.modkit.scanpreview.Schema;
import java.util.*;
import static dev.modkit.offline.Rules.*;

public final class Variant extends Main {
    private static final String HOST="dev.modkit.scanpreview.control";

    @Override protected void leave(){ finish(); }
    @Override protected void enter(Identity apk){
        try {
            PackageManager pm=getPackageManager();
            Intent i=getIntent();
            String permission=GAME+".SELECT";
            PermissionInfo guard=pm.getPermissionInfo(permission,0);
            ActivityInfo entry=pm.getActivityInfo(getComponentName(),PackageManager.GET_META_DATA);
            String spec=entry.metaData.getString("dev.modkit.slots.contract");
            String token=i.getStringExtra("identity");
            String name=i.getStringExtra("name");
            if(!HOST.equals(getCallingPackage()) || !GAME.equals(guard.packageName)
                || !permission.equals(entry.permission) || guard.getProtection()!=PermissionInfo.PROTECTION_SIGNATURE
                || pm.checkSignatures(HOST,GAME)!=PackageManager.SIGNATURE_MATCH
                || pm.checkPermission(permission,HOST)!=PackageManager.PERMISSION_GRANTED
                || pm.getPackageInfo(HOST,0).getLongVersionCode()!=1
                || !(Schema.WAVES.equals(spec) || Schema.ARENA.equals(spec) || Schema.MATCH.equals(spec))
                || apk.versionCode()!=(Schema.MATCH.equals(spec)?2:1)
                || !hashSpec(spec).equals(i.getStringExtra("declaration"))
                || !apk.apk().equals(i.getStringExtra("sha256"))
                || apk.versionCode()!=i.getLongExtra("version",-1)
                || token==null || !token.matches("[0-9a-f]{32}")
                || name==null || !name.matches("[A-Za-zА-Яа-яЁё0-9][A-Za-zА-Яа-яЁё0-9 _-]{0,19}")
                || !name.equals(name.trim()) || !Arrays.asList(GAME+".v3.A",GAME+".v3.B",GAME+".v3.C",GAME+".v3.D").contains(i.getAction()))
                throw new SecurityException();
            Map<String,String> v=new Schema(spec).decode(i.getStringExtra("settings"));
            if(Schema.MATCH.equals(spec)) configure(v);
            if(Schema.ARENA.equals(spec) || Schema.MATCH.equals(spec)) tuning=Arena.Tuning.from(v);
            UUID id=UUID.nameUUIDFromBytes((i.getAction()+":"+token).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            play(new Profile(id,name,apk,Boolean.parseBoolean(v.get("enabled")),
                Integer.parseInt(v.get("percent")),Boolean.parseBoolean(v.get("auto"))),false);
        } catch(Exception refused){ finish(); }
    }
}
