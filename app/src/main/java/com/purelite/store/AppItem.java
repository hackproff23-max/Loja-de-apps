package com.purelite.store;

public class AppItem {
    public final String name;
    public final String icon;
    public final String path; // /slug/pacote
    public final String pkg;

    public AppItem(String name, String icon, String path, String pkg) {
        this.name = name;
        this.icon = icon;
        this.path = path;
        this.pkg = pkg;
    }
}
