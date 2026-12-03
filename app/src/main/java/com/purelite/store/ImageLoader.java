package com.purelite.store;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ImageLoader {
    private static final LruCache<String, Bitmap> MEM = new LruCache<>(40);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static void load(Context ctx, String url, ImageView view) {
        view.setTag(url);
        view.setImageDrawable(null);
        if (url == null || url.trim().isEmpty()) return;
        Bitmap hit = MEM.get(url);
        if (hit != null) { view.setImageBitmap(hit); return; }
        final File dir = new File(ctx.getCacheDir(), "img");
        POOL.execute(() -> {
            Bitmap bmp = null;
            HttpURLConnection c = null;
            try {
                dir.mkdirs();
                File f = new File(dir, Integer.toHexString(url.hashCode()) + ".img");
                if (f.exists() && f.length() > 128) {
                    bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (bmp == null) f.delete();
                }
                if (bmp == null) {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", PlayModsClient.UA);
                    c.setRequestProperty("Referer", "https://www.playmods.io/");
                    c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                    c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8");
                    c.setConnectTimeout(7000);
                    c.setReadTimeout(7000);
                    c.connect();
                    String type = c.getContentType();
                    if (c.getResponseCode() == HttpURLConnection.HTTP_OK
                            && type != null && type.toLowerCase().startsWith("image/")) {
                        ByteArrayOutputStream data = new ByteArrayOutputStream();
                        try (InputStream in = c.getInputStream()) {
                            byte[] buffer = new byte[8192]; int n;
                            while ((n = in.read(buffer)) != -1) data.write(buffer, 0, n);
                        }
                        byte[] bytes = data.toByteArray();
                        if (bytes.length <= 4 * 1024 * 1024) {
                            BitmapFactory.Options bounds = new BitmapFactory.Options();
                            bounds.inJustDecodeBounds = true;
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                            BitmapFactory.Options options = new BitmapFactory.Options();
                            options.inSampleSize = 1;
                            while (bounds.outWidth / options.inSampleSize > 256 || bounds.outHeight / options.inSampleSize > 256) options.inSampleSize *= 2;
                            bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                            if (bmp != null) try (FileOutputStream out = new FileOutputStream(f)) { out.write(bytes); }
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            final Bitmap result = bmp;
            if (result != null) {
                MEM.put(url, result);
                UI.post(() -> { if (url.equals(view.getTag())) view.setImageBitmap(result); });
            }
        });
    }
}