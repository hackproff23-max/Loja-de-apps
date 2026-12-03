package com.purelite.store;

import android.app.DownloadManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.Locale;

/** O site do Uptodown dentro do app. Downloads passam pela checagem de compatibilidade. */
public class UptodownActivity extends AppCompatActivity {
    private static final String HOME = "https://pt.uptodown.com/android";
    private static final String FILE = "uptodown_web.apk";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private ProgressBar bar;
    private TextView status;
    private long dlId = -1;
    private boolean pendingInstall = false;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (dlId < 0) return;
            long[] q = Installer.query(UptodownActivity.this, dlId);
            int st = (int) q[0];
            if (st == DownloadManager.STATUS_SUCCESSFUL) {
                dlId = -1;
                openInstaller();
            } else if (st == DownloadManager.STATUS_FAILED) {
                dlId = -1;
                say("Falha no download. Tente de novo.");
            } else {
                say(q[2] > 0 ? "Baixando... " + (q[1] * 100 / q[2]) + "%" : "Baixando...");
                ui.postDelayed(this, 500);
            }
        }
    };

    private File target() {
        return new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FILE);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView top = new TextView(this);
        top.setText("Uptodown no PureLite  •  o app confere se o APK roda no seu Android antes de instalar");
        top.setTextColor(0xFFFFFFFF);
        top.setTextSize(12);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(32, 24, 32, 24);
        top.setBackgroundResource(R.drawable.bg_header);
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 8));

        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(0xFF212121);
        status.setBackgroundColor(0xFFDCEFDF);
        status.setPadding(32, 20, 32, 20);
        status.setVisibility(View.GONE);
        root.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                return scheme != null && !scheme.equals("http") && !scheme.equals("https");
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) -> onDownload(url, ua, cd, mime));
        web.loadUrl(HOME);
    }

    private void say(String t) {
        status.setText(t);
        status.setVisibility(View.VISIBLE);
    }

    private void onDownload(String url, String ua, String cd, String mime) {
        String name = URLUtil.guessFileName(url, cd, mime).toLowerCase(Locale.ROOT);
        if (name.endsWith(".xapk") || name.endsWith(".apks") || name.endsWith(".apkm")) {
            say("Este download é XAPK/APKS, formato que ainda não é suportado (etapa 2).");
            return;
        }
        File f = target();
        if (f.exists()) f.delete();
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.addRequestHeader("User-Agent", ua);
        String ck = CookieManager.getInstance().getCookie(url);
        if (ck != null) r.addRequestHeader("Cookie", ck);
        if (web.getUrl() != null) r.addRequestHeader("Referer", web.getUrl());
        r.setTitle(name);
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, FILE);
        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        dlId = dm.enqueue(r);
        say("Iniciando download...");
        ui.post(poll);
    }

    private void openInstaller() {
        File f = target();
        String problem = ApkCheck.problem(this, f);
        if (problem != null) {
            say(problem);
            return;
        }
        say("Download concluído. Abrindo o instalador...");
        if (!Installer.install(this, f)) {
            pendingInstall = true;
            say("Permita instalar apps do PureLite e volte para continuar.");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstall) {
            pendingInstall = false;
            openInstaller();
        }
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(poll);
        web.destroy();
        super.onDestroy();
    }
}
