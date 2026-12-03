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

        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "ABI desconhecida";
        verTitle.setText("Versões para Android " + Build.VERSION.RELEASE
                + " • API " + Build.VERSION.SDK_INT + " • " + abi);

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
                String[] r = PlayModsClient.detail(item);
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
                list = PlayModsClient.versions(item);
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
        int incompatible = 0;
        for (VersionItem v : all) compatible.add(v); // exibe todas; incompatíveis ficam identificadas
        verStatus.setText("MOD: versões encontradas no PlayMods • OFICIAL: versão atual na Google Play. " +
                "Versões antigas oficiais só aparecem se a loja as disponibilizar.");
        for (int i = 0; i < compatible.size(); i++) {
            final int idx = i;
            VersionItem v = compatible.get(i);
            boolean ok = "OFICIAL".equals(v.type) || (Compat.sdkOk(v.minSdk) && Compat.abiOk(v.text));
            if (!ok) incompatible++;
            TextView t = new TextView(this);
            String req = v.minSdk >= 0 ? "Android " + sdkName(v.minSdk) + "+" : "Android não informado";
            String state = ok ? "" : " • NÃO COMPATÍVEL COM ESTE APARELHO";
            t.setText("[" + v.type + "] " + v.name + "   •   " + req + state);
            t.setTextSize(14);
            t.setPadding(24, 22, 24, 22);
            t.setAlpha(ok ? 1f : 0.55f);
            t.setOnClickListener(x -> {
                if ("OFICIAL".equals(v.type)) {
                    try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(v.href))); }
                    catch (Exception ignored) { verStatus.setText("Não foi possível abrir a Google Play."); }
                } else if (ok) select(idx);
                else verStatus.setText("Esta versão não atende aos requisitos detectados no seu aparelho.");
            });
            verBox.addView(t);
            rows.add(t);
        }
        if (incompatible > 0) verStatus.append(" " + incompatible + " versão(ões) MOD incompatíveis foram mantidas na lista.");
        int firstMod = -1;
        for (int i=0;i<compatible.size();i++) if ("MOD".equals(compatible.get(i).type)
                && Compat.sdkOk(compatible.get(i).minSdk) && Compat.abiOk(compatible.get(i).text)) { firstMod=i; break; }
        if (firstMod >= 0) select(firstMod);
        else {
            chosen = null;
            install.setText("ESCOLHA UMA VERSÃO MOD");
            install.setEnabled(false);
        }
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
        if ("OFICIAL".equals(chosen.type)) return;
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
        if (want != null && "OFICIAL".equals(want.type)) {
            try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(want.href))); }
            catch (Exception ignored) { dlStatus.setText("Não foi possível abrir a Google Play."); }
            resetButton();
            return;
        }
        pool.execute(() -> {
            String url = null;
            try {
                url = want != null ? PlayModsClient.resolveDownload(want.href)
                        : PlayModsClient.latestUrl(item);
            } catch (Exception ignored) {
            }
            final String fu = url;
            ui.post(() -> {
                if (fu == null) {
                    progress.setVisibility(View.GONE);
                    dlStatus.setText("Não achei o link de download desta versão. Tente outra versão.");
                    resetButton();
                    return;
                }
                dlStatus.setText("Iniciando download...");
                dlId = Installer.download(this, item.pkg, item.name, fu);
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
            dlStatus.setText("Este app vem em formato APKS/XAPK, que ainda não é suportado (etapa 2).");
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
