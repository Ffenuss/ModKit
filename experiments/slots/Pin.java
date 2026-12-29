package dev.modkit.slots.control;

/** Exact allowlist entry for two explicitly approved same-schema releases. */
final class Pin {
    final String pkg,title,cert,spec,first,second,updated;
    Pin(String pkg,String title,String cert,String spec,String first,String second) {
        this(pkg,title,cert,spec,first,second,spec);
    }
    Pin(String pkg,String title,String cert,String spec,String first,String second,String updated) {
        this.updated=updated;
        this.pkg=pkg; this.title=title; this.cert=cert; this.spec=spec;
        this.first=first; this.second=second;
    }

    static Pin lookup(String pkg) {
        for (Pin pin:Catalog.ALL) if (pin.pkg.equals(pkg)) return pin;
        return null;
    }

    String declaration(long version){ return version==2 ? updated : spec; }

    String hash(long version) {
        return version==1 ? first : version==2 ? second : null;
    }

    boolean matches(long version,String signer,String declaration,String apk) {
        return cert.equals(signer) && declaration(version).equals(declaration) && apk!=null && apk.equals(hash(version));
    }
}
