package com.purelite.store;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class UpdatesActivity extends AppCompatActivity {
    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    private LinearLayout list;
    private TextView status;
    private ProgressBar progress;
    private TextView scanButton;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundColor(0xFFF5F6F7);

        TextView title = new TextView(this);
        title.setText("Atualizações");
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF202124);
        root.addView(title);

        status = new TextView(this);
        status.setText("Verifique se existem versões mais recentes dos seus aplicativos.");
        status.setTextSize(14);
        status.setTextColor(0xFF666666);
        status.setPadding(0, dp(8), 0, dp(8));
        root.addView(status);

        scanButton = new TextView(this);
        scanButton.setText("VERIFICAR ATUALIZAÇÕES");
        scanButton.setGravity(Gravity.CENTER);
        scanButton.setTextColor(0xFFFFFFFF);
        scanButton.setTypeface(null, Typeface.BOLD);
        scanButton.setBackgroundColor(0xFF318A50);
        scanButton.setPadding(dp(12), dp(13), dp(12), dp(13));
        root.addView(scanButton);
        scanButton.setOnClickListener(v -> scan());

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        root.addView(progress);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        scan();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void scan() {
        scanButton.setEnabled(false);
        scanButton.setAlpha(.6f);
        progress.setVisibility(View.VISIBLE);
        list.removeAllViews();
        status.setText("Lendo aplicativos instalados...");
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> installed = pm.getInstalledApplications(0);
        List<ApplicationInfo> candidates = new ArrayList<>();
        for (ApplicationInfo app : installed) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                    && !getPackageName().equals(app.packageName)) candidates.add(app);
        }
        if (candidates.isEmpty()) {
            finishScan("Nenhum aplicativo instalado de terceiros foi encontrado.");
            return;
        }
        AtomicInteger pending = new AtomicInteger(candidates.size());
        AtomicInteger checked = new AtomicInteger();
        AtomicInteger found = new AtomicInteger();
        status.setText("Comparando " + candidates.size() + " aplicativos com o catálogo Aptoide...");
        for (ApplicationInfo app : candidates) {
            workers.execute(() -> {
                try {
                    PackageInfo local = packageInfo(pm, app.packageName);
                    long installedCode = Build.VERSION.SDK_INT >= 28
                            ? local.getLongVersionCode() : local.versionCode;
                    List<AppItem> matches = AptoideClient.search(app.packageName);
                    AppItem newest = null;
                    for (AppItem candidate : matches) {
                        if (app.packageName.equals(candidate.pkg)
                                && candidate.versionCode > (newest == null ? -1 : newest.versionCode)) {
                            newest = candidate;
                        }
                    }
                    if (newest != null && newest.versionCode > installedCode
                            && newest.note.contains("Segurança: TRUSTED")) {
                        final AppItem update = newest;
                        final String label = String.valueOf(pm.getApplicationLabel(app));
                        runOnUiThread(() -> {
                            addUpdate(label, app.packageName, local.versionName, update);
                            found.incrementAndGet();
                        });
                    }
                } catch (Exception ignored) {
                }
                int done = checked.incrementAndGet();
                runOnUiThread(() -> status.setText("Verificando " + done + " de "
                        + candidates.size() + " • " + found.get() + " atualização(ões)"));
                if (pending.decrementAndGet() == 0) {
                    runOnUiThread(() -> {
                        progress.setVisibility(View.GONE);
                        scanButton.setEnabled(true);
                        scanButton.setAlpha(1f);
                        if (found.get() == 0) status.setText("Nenhuma atualização TRUSTED encontrada no catálogo Aptoide para os apps instalados.");
                        else status.setText(found.get() + " atualização(ões) encontrada(s). Toque em um app para atualizar.");
                    });
                }
            });
        }
    }

    private PackageInfo packageInfo(PackageManager pm, String pkg) throws Exception {
        if (Build.VERSION.SDK_INT >= 33)
            return pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0));
        return pm.getPackageInfo(pkg, 0);
    }

    private void addUpdate(String label, String pkg, String currentVersion, AppItem update) {
        TextView row = new TextView(this);
        row.setText(label + "\n" + pkg + "\nInstalada: " + currentVersion
                + "  →  Disponível: " + update.version + "\nTOQUE PARA ATUALIZAR");
        row.setTextSize(14);
        row.setTextColor(0xFF202124);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        row.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        list.addView(row, lp);
        row.setOnClickListener(v -> {
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra("name", update.name);
            i.putExtra("icon", update.icon);
            i.putExtra("path", update.path);
            i.putExtra("pkg", update.pkg);
            i.putExtra("note", update.note);
            startActivity(i);
        });
    }

    private void finishScan(String message) {
        progress.setVisibility(View.GONE);
        scanButton.setEnabled(true);
        scanButton.setAlpha(1f);
        status.setText(message);
    }

    @Override protected void onDestroy() {
        workers.shutdownNow();
        super.onDestroy();
    }
}
