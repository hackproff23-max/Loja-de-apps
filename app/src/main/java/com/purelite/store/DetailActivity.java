package com.purelite.store;

import android.app.DownloadManager;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DetailActivity extends AppCompatActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    private AppItem item;
    private Button install;
    private ProgressBar progress;
    private TextView dlStatus, desc, more, verTitle, verStatus;
    private LinearLayout verBox;
    private final List<VersionItem> compatible = new ArrayList<>();
    private final List<TextView> rows = new ArrayList<>();
    private VersionItem chosen = null;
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
                resetButton();
                openInstaller();
            } else if (st == DownloadManager.STATUS_FAILED) {
                dlId = -1;
                progress.setVisibility(View.GONE);
                dlStatus.setText("Falha no download. Toque em INSTALAR para tentar de novo.");
                resetButton();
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
        verTitle = findViewById(R.id.ver_title);
        verStatus = findViewById(R.id.ver_status);
        verBox = findViewById(R.id.ver_box);

        verTitle.setText("Versões para o seu Android " + Build.VERSION.RELEASE);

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

        pool.execute(() -> {
            List<VersionItem> list = null;
            try {
                list = ApkPureClient.versions(item);
            } catch (Exception ignored) {
            }
            final List<VersionItem> res = list;
            ui.post(() -> showVersions(res));
        });
    }

    private void showVersions(List<VersionItem> all) {
        verBox.removeAllViews();
        rows.clear();
        compatible.clear();
        if (all == null || all.isEmpty()) {
            verStatus.setText("Não consegui ler a lista de versões. Será baixada a mais recente, sem checagem prévia (o app confere a compatibilidade depois do download).");
            return;
        }
        int hidden = 0;
        for (VersionItem v : all) {
            if (Compat.sdkOk(v.minSdk) && Compat.abiOk(v.text)) compatible.add(v);
            else hidden++;
        }
        if (compatible.isEmpty()) {
            verStatus.setText("Nenhuma versão compatível com o seu aparelho (Android " + Build.VERSION.RELEASE + ").");
            install.setEnabled(false);
            return;
        }
        verStatus.setText(hidden > 0
                ? hidden + " versões ocultas por exigirem Android mais novo ou outra arquitetura."
                : "Todas as versões listadas são compatíveis.");
        for (int i = 0; i < compatible.size(); i++) {
            final int idx = i;
            VersionItem v = compatible.get(i);
            TextView t = new TextView(this);
            String req = v.minSdk >= 0 ? "Android " + sdkName(v.minSdk) + "+" : "requisito não informado";
            t.setText(v.name + "   •   " + req);
            t.setTextSize(14);
            t.setPadding(24, 22, 24, 22);
            t.setOnClickListener(x -> select(idx));
            verBox.addView(t);
            rows.add(t);
        }
        select(0);
    }

    private static String sdkName(int api) {
        switch (api) {
            case 35: return "15";
            case 34: return "14";
            case 33: return "13";
            case 32: return "12L";
            case 31: return "12";
            case 30: return "11";
            case 29: return "10";
            case 28: return "9";
            case 27: return "8.1";
            case 26: return "8.0";
            case 25: return "7.1";
            case 24: return "7.0";
            case 23: return "6.0";
            case 22: return "5.1";
            case 21: return "5.0";
            case 19: return "4.4";
            default: return "API " + api;
        }
    }

    private void select(int idx) {
        chosen = compatible.get(idx);
        for (int i = 0; i < rows.size(); i++) {
            TextView t = rows.get(i);
            boolean on = i == idx;
            t.setBackgroundColor(on ? Color.parseColor("#DCEFDF") : Color.TRANSPARENT);
            t.setTextColor(on ? Color.parseColor("#2D7A38") : Color.parseColor("#212121"));
        }
        resetButton();
    }

    private void resetButton() {
        install.setEnabled(true);
        install.setText(chosen != null ? "INSTALAR " + chosen.name : "INSTALAR");
    }

    private void start() {
        install.setEnabled(false);
        install.setText("BAIXANDO");
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        dlStatus.setVisibility(View.VISIBLE);
        dlStatus.setText("Procurando o link do APK...");
        final VersionItem want = chosen;
        pool.execute(() -> {
            String url = null;
            if (want != null) {
                try {
                    url = ApkPureClient.resolveDownload(want.href);
                } catch (Exception ignored) {
                }
            }
            final String fu = url;
            ui.post(() -> {
                if (want != null && fu == null) {
                    progress.setVisibility(View.GONE);
                    dlStatus.setText("Não achei link APK desta versão (pode ser só XAPK). Escolha outra versão.");
                    resetButton();
                    return;
                }
                String use = fu != null ? fu
                        : "https://d.apkpure.com/b/APK/" + item.pkg + "?version=latest";
                dlStatus.setText("Iniciando download...");
                dlId = Installer.download(this, item.pkg, item.name, use);
                ui.post(poll);
            });
        });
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
        if (Build.VERSION.SDK_INT >= 24) {
            PackageInfo pi = getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
            if (pi != null && pi.applicationInfo != null
                    && pi.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT) {
                f.delete();
                dlStatus.setText("Incompatível: este APK exige API " + pi.applicationInfo.minSdkVersion
                        + " e o seu Android é API " + Build.VERSION.SDK_INT + ". Escolha uma versão mais antiga.");
                return;
            }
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
