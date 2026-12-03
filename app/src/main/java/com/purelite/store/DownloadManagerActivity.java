package com.purelite.store;

import android.app.DownloadManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;

public class DownloadManagerActivity extends AppCompatActivity {
    private LinearLayout list;
    private TextView summary;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 900); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackgroundColor(0xFFF5F6F7);

        TextView title = new TextView(this);
        title.setText("Gerenciador de downloads");
        title.setTextSize(22);
        title.setTextColor(0xFF202124);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        summary = new TextView(this);
        summary.setText("Acompanhe seus downloads aqui.");
        summary.setTextSize(13);
        summary.setTextColor(0xFF666666);
        summary.setPadding(0,dp(6),0,dp(10));
        root.addView(summary);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }

    private int dp(int v) { return (int)(v*getResources().getDisplayMetrics().density+0.5f); }

    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(refreshTask); refreshTask.run(); }
    @Override protected void onPause() { handler.removeCallbacks(refreshTask); super.onPause(); }

    private void refresh() {
        android.content.SharedPreferences prefs = getSharedPreferences("managed_downloads", Context.MODE_PRIVATE);
        Map<String,?> all = prefs.getAll();
        ArrayList<Long> ids = new ArrayList<>();
        for (String key : all.keySet()) {
            if (key.startsWith("dl_") && key.endsWith("_pkg")) {
                try { ids.add(Long.parseLong(key.substring(3,key.length()-4))); } catch(Exception ignored) {}
            }
        }
        Collections.sort(ids, Comparator.reverseOrder());
        list.removeAllViews();
        int active=0, completed=0;
        DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
        for (long id : ids) {
            String pkg=prefs.getString("dl_"+id+"_pkg","");
            String name=prefs.getString("dl_"+id+"_title",pkg);
            String url=prefs.getString("dl_"+id+"_url","");
            long[] state=Installer.query(this,id);
            int st=(int)state[0];
            if(st==DownloadManager.STATUS_RUNNING || st==DownloadManager.STATUS_PENDING || st==DownloadManager.STATUS_PAUSED) active++;
            if(st==DownloadManager.STATUS_SUCCESSFUL) completed++;
            addRow(id,name,pkg,url,state);
        }
        summary.setText(ids.size()+" download(s) • "+active+" em andamento • "+completed+" concluído(s)");
        if(ids.isEmpty()) {
            TextView empty=new TextView(this);
            empty.setText("Nenhum download iniciado ainda. Quando você baixar um app ou jogo, ele aparecerá nesta tela.");
            empty.setTextColor(0xFF666666); empty.setTextSize(14); empty.setPadding(dp(8),dp(24),dp(8),dp(24));
            list.addView(empty);
        }
    }

    private void addRow(long id,String name,String pkg,String url,long[] q) {
        int st=(int)q[0];
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12),dp(12),dp(12),dp(12));
        card.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.bottomMargin=dp(9); list.addView(card,cp);

        TextView title=new TextView(this);
        title.setText(name); title.setTextColor(0xFF202124); title.setTextSize(15);
        title.setTypeface(null,android.graphics.Typeface.BOLD); card.addView(title);
        TextView detail=new TextView(this);
        detail.setText(pkg+"\n"+status(st,q[1],q[2]));
        detail.setTextColor(0xFF666666); detail.setTextSize(12); detail.setPadding(0,dp(4),0,dp(5));
        card.addView(detail);

        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        if(q[2]>0) { bar.setIndeterminate(false); bar.setProgress((int)Math.min(100,q[1]*100/q[2])); }
        else bar.setIndeterminate(st==DownloadManager.STATUS_RUNNING || st==DownloadManager.STATUS_PENDING);
        if(st==DownloadManager.STATUS_RUNNING || st==DownloadManager.STATUS_PENDING || st==DownloadManager.STATUS_PAUSED || st==DownloadManager.STATUS_SUCCESSFUL) card.addView(bar);

        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.END); actions.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(actions);
        if(st==DownloadManager.STATUS_RUNNING || st==DownloadManager.STATUS_PENDING || st==DownloadManager.STATUS_PAUSED) {
            Button cancel=button("CANCELAR");
            actions.addView(cancel);
            cancel.setOnClickListener(v->{ Installer.cancel(this,id); refresh(); });
        } else if(st==DownloadManager.STATUS_SUCCESSFUL) {
            Button install=button("INSTALAR");
            actions.addView(install);
            install.setOnClickListener(v->{
                File apk=Installer.fileFor(this,pkg);
                if(apk.exists()) Installer.install(this,apk);
                else detail.setText(pkg+"\nArquivo não encontrado. Remova e baixe novamente.");
            });
            Button remove=button("REMOVER");
            actions.addView(remove);
            remove.setOnClickListener(v->{ Installer.cancel(this,id); refresh(); });
        } else {
            Button retry=button("TENTAR NOVAMENTE");
            actions.addView(retry);
            retry.setOnClickListener(v->{
                if(url.isEmpty()) { detail.setText(pkg+"\nNão há link salvo para repetir este download."); return; }
                Installer.download(this,pkg,name,url); refresh();
            });
            Button remove=button("REMOVER");
            actions.addView(remove);
            remove.setOnClickListener(v->{ Installer.cancel(this,id); refresh(); });
        }
    }

    private Button button(String text) {
        Button b=new Button(this);
        b.setText(text); b.setTextSize(10); b.setMinHeight(dp(36));
        b.setPadding(dp(8),0,dp(8),0);
        return b;
    }

    private String status(int s,long got,long total) {
        String size=total>0 ? String.format(java.util.Locale.getDefault(),"%.1f / %.1f MB",got/1048576f,total/1048576f) : "Tamanho não informado";
        if(s==DownloadManager.STATUS_PENDING) return "Na fila • "+size;
        if(s==DownloadManager.STATUS_RUNNING) return "Baixando • "+size;
        if(s==DownloadManager.STATUS_PAUSED) return "Pausado pelo sistema • "+size;
        if(s==DownloadManager.STATUS_SUCCESSFUL) return "Concluído • "+size;
        if(s==DownloadManager.STATUS_FAILED) return "Falhou • toque em tentar novamente";
        return "Estado indisponível";
    }

    @Override protected void onDestroy() { handler.removeCallbacks(refreshTask); super.onDestroy(); }
}
