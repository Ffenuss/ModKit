package dev.modkit.slots.game;

public final class Variant extends Original {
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
