package com.purelite.store;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;

public class Installer {

    public static File fileFor(Context c, String pkg) {
        return new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), pkg + ".apk");
    }

    public static long download(Context c, String pkg, String title, String url) {
        File f = fileFor(c, pkg);
        if (f.exists()) f.delete();
        DownloadManager.Request r = new DownloadManager.Request(
                Uri.parse(url));
        r.setTitle(title);
        r.addRequestHeader("User-Agent", "LojaDeApps/1.0 Android");
        r.addRequestHeader("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*");
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        r.setDestinationInExternalFilesDir(c, Environment.DIRECTORY_DOWNLOADS, pkg + ".apk");
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        long id = dm.enqueue(r);
        android.content.SharedPreferences prefs = c.getSharedPreferences("managed_downloads", Context.MODE_PRIVATE);
        prefs.edit().putString("dl_" + id + "_pkg", pkg).putString("dl_" + id + "_title", title).putString("dl_" + id + "_url", url)
                .putLong("dl_" + id + "_created", System.currentTimeMillis()).apply();
        return id;
    }

    public static void cancel(Context c, long id) {
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        dm.remove(id);
        c.getSharedPreferences("managed_downloads", Context.MODE_PRIVATE).edit()
                .remove("dl_" + id + "_pkg").remove("dl_" + id + "_title").remove("dl_" + id + "_url")
                .remove("dl_" + id + "_created").apply();
    }

    /** {status, baixado, total}. */
    public static long[] query(Context c, long id) {
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        try (Cursor cur = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (cur != null && cur.moveToFirst()) {
                int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                long got = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                long tot = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                return new long[]{st, got, tot};
            }
        }
        return new long[]{DownloadManager.STATUS_FAILED, 0, 0};
    }

    /** Retorna false se faltou a permissão de instalar (abre a tela de ajustes). */
    public static boolean install(Context c, File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
            Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + c.getPackageName()));
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(s);
            return false;
        }
        Uri uri = FileProvider.getUriForFile(c, "com.purelite.store.fileprovider", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
        return true;
    }
}
