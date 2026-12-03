package com.purelite.store;

import android.app.DownloadManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DetailActivity extends AppCompatActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    private AppItem item;
    private Button install;
    private ProgressBar progress;
    private TextView dlStatus, desc, more;
    private long dlId = -1;
    private boolean expanded = false;
    private boolean pendingInstall = false;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (dlId < 0) return;
            long[] q = Installer.query(DetailActivity.this, dlId);
            int st = (int) q[0];
            if (st == DownloadManager.STATUS_SUCCESSFUL) {
                dlId = -1;
                progress.setVisibility(View.GONE);
                dlStatus.setText("Download concluído");
                install.setEnabled(true);
                install.setText("INSTALAR");
                openInstaller();
            } else if (st == DownloadManager.STATUS_FAILED) {
                dlId = -1;
                progress.setVisibility(View.GONE);
                dlStatus.setText("Falha no download. Toque em INSTALAR para tentar de novo.");
                install.setEnabled(true);
                install.setText("INSTALAR");
            } else {
                if (q[2] > 0) {
                    int p = (int) (q[1] * 100 / q[2]);
                    progress.setIndeterminate(false);
                    progress.setProgress(p);
                    dlStatus.setText("Baixando... " + p + "%");
                } else {
                    progress.setIndeterminate(true);
                    dlStatus.setText("Baixando...");
                }
                ui.postDelayed(this, 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_detail);

        item = new AppItem(
                getIntent().getStringExtra("name"),
                getIntent().getStringExtra("icon"),
                getIntent().getStringExtra("path"),
                getIntent().getStringExtra("pkg"));

        ((TextView) findViewById(R.id.name)).setText(item.name);
        ((TextView) findViewById(R.id.pkg)).setText(item.pkg);
        ImageLoader.load(this, item.icon, (ImageView) findViewById(R.id.icon));

        install = findViewById(R.id.install);
        progress = findViewById(R.id.progress);
        dlStatus = findViewById(R.id.dl_status);
        desc = findViewById(R.id.desc);
        more = findViewById(R.id.more);

        more.setOnClickListener(v -> {
            expanded = !expanded;
            desc.setMaxLines(expanded ? 1000 : 4);
            more.setText(expanded ? "LER MENOS" : "LER MAIS");
        });

        install.setOnClickListener(v -> start());

        pool.execute(() -> {
            String d = "Sem descrição disponível.";
            String img = "";
            try {
                String[] r = ApkPureClient.detail(item);
                if (!r[0].isEmpty()) d = r[0];
                img = r[1];
            } catch (Exception ignored) {
            }
            final String fd = d, fi = img;
            ui.post(() -> {
                desc.setText(fd);
                if (!fi.isEmpty()) ImageLoader.load(this, fi, (ImageView) findViewById(R.id.banner));
            });
        });
    }

    private void start() {
        install.setEnabled(false);
        install.setText("BAIXANDO");
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        dlStatus.setVisibility(View.VISIBLE);
        dlStatus.setText("Iniciando download...");
        dlId = Installer.download(this, item.pkg, item.name);
        ui.post(poll);
    }

    private void openInstaller() {
        File f = Installer.fileFor(this, item.pkg);
        if (!f.exists() || f.length() == 0) {
            dlStatus.setText("Arquivo não encontrado após o download.");
            return;
        }
        if (!isApk(f)) {
            dlStatus.setText("Este app vem em formato XAPK/APKS, que ainda não é suportado (etapa 2).");
            return;
        }
        if (!Installer.install(this, f)) {
            pendingInstall = true;
            dlStatus.setText("Permita instalar apps do PureLite e volte para continuar.");
        }
    }

    /** XAPK/APKS também são zips; checa se tem AndroidManifest.xml na raiz. */
    private boolean isApk(File f) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
            return z.getEntry("AndroidManifest.xml") != null;
        } catch (Exception e) {
            return false;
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
    protected void onDestroy() {
        ui.removeCallbacks(poll);
        super.onDestroy();
    }
}
