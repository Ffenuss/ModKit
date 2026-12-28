package dev.modkit.orbitlinked;

public final class Variant extends dev.modkit.scanpreview.Screen {
    private java.util.Map<String,String> settings;
    protected void onCreate(android.os.Bundle state){
        super.onCreate(state);
        String id=slot();
        if(id!=null && !storageSuffix.isEmpty() && state==null){
            startActivity(new android.content.Intent(this,Play.class)
                .putExtra("radius",Integer.parseInt(settings.get("radius")))
                .putExtra("store",id+storageSuffix));
        }
        finish();
    }
    protected String slot() {
        try {
            if (!CONTROL.equals(getCallingPackage()) || !trusted()
                || !declarationHash.equals(getIntent().getStringExtra("declaration"))
                || !allowedName(getIntent().getStringExtra("name"))
                || version() != getIntent().getLongExtra("version",-1)
                || !digest().equals(getIntent().getStringExtra("sha256"))) return null;
            String token=getIntent().getStringExtra("identity");
            if (!validIdentity(token)) return null;
            storageSuffix=token.equals("legacy") ? "" : "_"+token;
            settings=schema.decode(getIntent().getStringExtra("settings"));
            String action = getIntent().getAction();
            for (String id:SLOTS) if ((target+".v3."+id).equals(action)) return id;
        } catch (Exception ignored) {}
        return null;
    }
}
