package com.purelite.store;

public class VersionItem {
    public final String name;
    public final String href; // link absoluto da página da versão
    public final int minSdk;  // -1 = o site não informou
    public final String text; // texto bruto da linha (para checar ABI)
    public final String type; // MOD ou OFICIAL

    public VersionItem(String name, String href, int minSdk, String text) {
        this(name, href, minSdk, text, "MOD");
    }

    public VersionItem(String name, String href, int minSdk, String text, String type) {
        this.name = name;
        this.href = href;
        this.minSdk = minSdk;
        this.text = text;
        this.type = type;
    }
}
