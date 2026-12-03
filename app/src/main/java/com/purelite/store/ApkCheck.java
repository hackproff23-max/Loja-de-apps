package com.purelite.store;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.io.File;

/** Confere um APK baixado antes de abrir o instalador. */
public class ApkCheck {

    /** Retorna null se o APK pode ser instalado; senão a mensagem do problema. */
    public static String problem(Context c, File f) {
        if (!f.exists() || f.length() == 0) return "Arquivo não encontrado após o download.";
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
            if (z.getEntry("AndroidManifest.xml") == null) {
                return "Este arquivo é APKS/XAPK, formato que ainda não é suportado (etapa 2).";
            }
        } catch (Exception e) {
            return "Arquivo inválido ou incompleto.";
        }
        if (Build.VERSION.SDK_INT >= 24) {
            PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
            if (pi != null && pi.applicationInfo != null
                    && pi.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
                f.delete();
                return "Incompatível: este APK exige Android " + Compat.androidName(pi.applicationInfo.minSdkVersion)
                        + "+ e o seu é Android " + Build.VERSION.RELEASE + ". Baixe uma versão mais antiga.";
            }
        }
        return null;
    }
}
