package com.purelite.store;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private AppAdapter reco, main;
    private TextView status, titleReco, titleList, tabGamesText, tabAppsText;
    private View loading, tabGamesLine, tabAppsLine;
    private EditText search;
    private boolean games = true;
    private boolean searching = false;
    private int token = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        search = findViewById(R.id.search);
        status = findViewById(R.id.status);
        loading = findViewById(R.id.loading);
        titleReco = findViewById(R.id.title_reco);
        titleList = findViewById(R.id.title_list);
        tabGamesText = findViewById(R.id.tab_games_text);
        tabAppsText = findViewById(R.id.tab_apps_text);
        tabGamesLine = findViewById(R.id.tab_games_line);
        tabAppsLine = findViewById(R.id.tab_apps_line);

        RecyclerView rr = findViewById(R.id.list_reco);
        rr.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        reco = new AppAdapter(R.layout.item_card);
        rr.setAdapter(reco);

        RecyclerView rm = findViewById(R.id.list_main);
        rm.setLayoutManager(new LinearLayoutManager(this));
        main = new AppAdapter(R.layout.item_row);
        rm.setAdapter(main);

        findViewById(R.id.tab_games).setOnClickListener(v -> selectTab(true));
        findViewById(R.id.tab_apps).setOnClickListener(v -> selectTab(false));

        search.setOnEditorActionListener((v, actionId, e) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                String q = search.getText().toString().trim();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
                if (q.isEmpty()) loadHome(); else runSearch(q);
                return true;
            }
            return false;
        });

        loadHome();
    }

    private void selectTab(boolean g) {
        games = g;
        tabGamesText.setTextColor(g ? Color.WHITE : Color.parseColor("#B7DDBC"));
        tabAppsText.setTextColor(g ? Color.parseColor("#B7DDBC") : Color.WHITE);
        tabGamesLine.setVisibility(g ? View.VISIBLE : View.INVISIBLE);
        tabAppsLine.setVisibility(g ? View.INVISIBLE : View.VISIBLE);
        search.setText("");
        loadHome();
    }

    private void loadHome() {
        searching = false;
        final int my = ++token;
        begin();
        pool.execute(() -> {
            try {
                List<AppItem> all = ApkPureClient.home(games);
                ui.post(() -> {
                    if (my != token) return;
                    showHome(all);
                });
            } catch (Exception e) {
                ui.post(() -> fail(my, e));
            }
        });
    }

    private void runSearch(String q) {
        searching = true;
        final int my = ++token;
        begin();
        pool.execute(() -> {
            try {
                List<AppItem> res = ApkPureClient.search(q);
                ui.post(() -> {
                    if (my != token) return;
                    showResults(res);
                });
            } catch (Exception e) {
                ui.post(() -> fail(my, e));
            }
        });
    }

    private void begin() {
        loading.setVisibility(View.VISIBLE);
        status.setVisibility(View.GONE);
    }

    private void showHome(List<AppItem> all) {
        loading.setVisibility(View.INVISIBLE);
        titleReco.setVisibility(View.VISIBLE);
        findViewById(R.id.list_reco).setVisibility(View.VISIBLE);
        titleList.setText("Mais para explorar");
        int cut = Math.min(10, all.size());
        reco.set(new ArrayList<>(all.subList(0, cut)));
        main.set(new ArrayList<>(all.subList(cut, all.size())));
        if (all.isEmpty()) {
            status.setText("Nada encontrado. O site pode ter mudado o layout ou bloqueado o acesso.");
            status.setVisibility(View.VISIBLE);
        }
    }

    private void showResults(List<AppItem> res) {
        loading.setVisibility(View.INVISIBLE);
        titleReco.setVisibility(View.GONE);
        findViewById(R.id.list_reco).setVisibility(View.GONE);
        titleList.setText("Resultados");
        main.set(res);
        if (res.isEmpty()) {
            status.setText("Nenhum resultado. Tente outro nome.");
            status.setVisibility(View.VISIBLE);
        }
    }

    private void fail(int my, Exception e) {
        if (my != token) return;
        loading.setVisibility(View.INVISIBLE);
        status.setText("Não foi possível carregar. Verifique a internet e tente de novo.");
        status.setVisibility(View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (searching) {
            search.setText("");
            loadHome();
        } else {
            super.onBackPressed();
        }
    }
}
