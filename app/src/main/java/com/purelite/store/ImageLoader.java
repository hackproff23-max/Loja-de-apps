package com.purelite.store;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Carregador de imagens simples: cache em memória + disco. */
public class ImageLoader {
    private static final LruCache<String, Bitmap> MEM = new LruCache<>(40);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static void load(Context ctx, String url, ImageView view) {
        view.setTag(url);
        view.setImageDrawable(null);
        if (url == null || url.isEmpty()) return;
        Bitmap hit = MEM.get(url);
        if (hit != null) {
            view.setImageBitmap(hit);
            return;
        }
        final File dir = new File(ctx.getCacheDir(), "img");
        POOL.execute(() -> {
            Bitmap bmp = null;
            try {
                dir.mkdirs();
                File f = new File(dir, Integer.toHexString(url.hashCode()));
                if (!f.exists()) {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setRequestProperty("User-Agent", PlayModsClient.UA);
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(f)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 2;
                bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            } catch (Exception ignored) {
            }
            final Bitmap result = bmp;
            if (result != null) {
                MEM.put(url, result);
                UI.post(() -> {
                    if (url.equals(view.getTag())) view.setImageBitmap(result);
                });
            }
        });
    }
}
