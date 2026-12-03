package com.purelite.store;

public class AppItem {
    public final String name;
    public final String icon;
    public final String path;
    public final String pkg;
    public final String note;
    public final String version;
    public final long versionCode;

    public AppItem(String name, String icon, String path, String pkg) {
        this(name, icon, path, pkg, "", "", -1);
    }

    public AppItem(String name, String icon, String path, String pkg, String note) {
        this(name, icon, path, pkg, note, "", -1);
    }

    public AppItem(String name, String icon, String path, String pkg, String note,
                   String version, long versionCode) {
        this.name = name == null ? "" : name;
        this.icon = icon == null ? "" : icon;
        this.path = path == null ? "" : path;
        this.pkg = pkg == null ? "" : pkg;
        this.note = note == null ? "" : note;
        this.version = version == null ? "" : version;
        this.versionCode = versionCode;
    }
}
