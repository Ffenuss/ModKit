package dev.modkit.slots.game;

public final class Variant extends Original {
    protected String slot() {
        try {
            if (!CONTROL.equals(getCallingPackage()) || !trusted()
                || !allowedName(getIntent().getStringExtra("name"))
                || version() != getIntent().getLongExtra("version",-1)
                || !digest().equals(getIntent().getStringExtra("sha256"))) return null;
            settings=schema.decode(getIntent().getStringExtra("settings"));
            String action = getIntent().getAction();
            if ((GAME+".v3.A").equals(action)) return "A";
            if ((GAME+".v3.B").equals(action)) return "B";
        } catch (Exception ignored) {}
        return null;
    }
}
