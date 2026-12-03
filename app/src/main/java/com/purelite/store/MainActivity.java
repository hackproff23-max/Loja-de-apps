package com.purelite.store;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    // {título da fileira, busca}. Busca vazia = lista de tendências.
    private static final String[][] GAMES = {
            {"Recomendado para você", ""},
            {"Ação", "action game"},
            {"Corrida", "racing game"},
            {"Esportes", "sports game"},
            {"Puzzle", "puzzle game"},
            {"Estratégia", "strategy game"},
            {"Aventura", "adventure game"},
            {"Simulação", "simulation game"},
            {"RPG", "rpg game"},
    };
    private static final String[][] APPS = {
            {"Recomendado para você", ""},
            {"Redes sociais", "social"},
            {"Ferramentas", "tools"},
            {"Fotos e vídeo", "photo video"},
            {"Música e áudio", "music player"},
            {"Comunicação", "messenger"},
            {"Produtividade", "productivity"},
            {"Navegadores", "browser"},
            {"Personalização", "launcher"},
    };

    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private AppAdapter results;
    private TextView status, titleList, tabGamesText, tabAppsText;
    private View loading, tabGamesLine, tabAppsLine, listMain;
    private LinearLayout sections;
    private EditText search;
    private TextView loadMore;
    private String activeQuery = "";
    private int nextOffset = 0;
    private boolean loadingMore = false;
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
        sections = findViewById(R.id.sections);
        titleList = findViewById(R.id.title_list);
        tabGamesText = findViewById(R.id.tab_games_text);
        tabAppsText = findViewById(R.id.tab_apps_text);
        tabGamesLine = findViewById(R.id.tab_games_line);
        tabAppsLine = findViewById(R.id.tab_apps_line);

        RecyclerView rm = findViewById(R.id.list_main);
        listMain = rm;
        rm.setLayoutManager(new LinearLayoutManager(this));
        results = new AppAdapter(R.layout.item_row);
        rm.setAdapter(results);
        loadMore = findViewById(R.id.load_more);
        loadMore.setOnClickListener(v -> loadMoreResults());

        findViewById(R.id.updates).setOnClickListener(v -> startActivity(new android.content.Intent(this, UpdatesActivity.class)));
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

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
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

    /** Monta a tela inicial: uma fileira por categoria, cada uma aparece quando carrega. */
    private void loadHome() {
        searching = false;
        final int my = ++token;
        sections.removeAllViews();
        sections.setVisibility(View.VISIBLE);
        titleList.setVisibility(View.GONE);
        listMain.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        loading.setVisibility(View.VISIBLE);
        final String[][] plan = games ? GAMES : APPS;
        final boolean g = games;
        final java.util.concurrent.atomic.AtomicInteger pending =
                new java.util.concurrent.atomic.AtomicInteger(plan.length);
        final java.util.concurrent.atomic.AtomicInteger added =
                new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicReference<String> lastError =
                new java.util.concurrent.atomic.AtomicReference<>(null);

        // Cada categoria carrega em paralelo. A primeira fileira aparece sem esperar as demais.
        for (String[] sec : plan) {
            final String title = sec[0];
            final String query = sec[1];
            pool.execute(() -> {
                try {
                    List<AppItem> list = query.isEmpty()
                            ? AptoideClient.home(g)
                            : AptoideClient.search(query, true);
                    if (!list.isEmpty()) {
                        ui.post(() -> {
                            if (my == token) {
                                addSection(title, list);
                                added.incrementAndGet();
                            }
                        });
                    }
                } catch (Exception e) {
                    lastError.set(e.getMessage());
                } finally {
                    ui.post(() -> {
                        if (my != token) return;
                        if (pending.decrementAndGet() == 0) {
                            loading.setVisibility(View.INVISIBLE);
                            if (added.get() == 0) {
                                String error = lastError.get();
                                status.setText(error != null && !error.isEmpty()
                                        ? "Falha ao carregar: " + error
                                        : "Nenhum aplicativo encontrado nesta categoria.");
                                status.setVisibility(View.VISIBLE);
                            }
                        }
                    });
                }
            });
        }
    }

    private void addSection(String title, List<AppItem> list) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Color.parseColor("#212121"));
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(dp(12), dp(14), dp(12), dp(8));
        sections.addView(t, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        RecyclerView rv = new RecyclerView(this);
        rv.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rv.setClipToPadding(false);
        rv.setPadding(dp(8), 0, dp(8), 0);
        rv.setNestedScrollingEnabled(false);
        AppAdapter ad = new AppAdapter(R.layout.item_card);
        rv.setAdapter(ad);
        ad.set(list);
        sections.addView(rv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void runSearch(String q) {
        searching = true;
        activeQuery = q;
        nextOffset = 0;
        loadingMore = false;
        loadMore.setVisibility(View.GONE);
        final int my = ++token;
        sections.setVisibility(View.GONE);
        titleList.setVisibility(View.VISIBLE);
        listMain.setVisibility(View.VISIBLE);
        results.set(new java.util.ArrayList<>());
        status.setVisibility(View.GONE);
        loading.setVisibility(View.VISIBLE);
        pool.execute(() -> {
            try {
                List<AppItem> res = AptoideClient.search(q);
                ui.post(() -> {
                    if (my != token) return;
                    loading.setVisibility(View.INVISIBLE);
                    results.set(res);
                    nextOffset = res.size();
                    loadMore.setVisibility(res.size() >= 50 ? View.VISIBLE : View.GONE);
                    if (res.isEmpty()) {
                        status.setText("Nenhum resultado. Tente outro nome.");
                        status.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (my != token) return;
                    loading.setVisibility(View.INVISIBLE);
                    String message = e.getMessage();
                    status.setText(message == null || message.trim().isEmpty()
                            ? "Falha ao carregar os resultados."
                            : "Falha ao carregar: " + message);
                    status.setVisibility(View.VISIBLE);
                });
            }
        });
    }


    private void loadMoreResults() {
        if (loadingMore || activeQuery.isEmpty()) return;
        loadingMore = true;
        loadMore.setEnabled(false);
        loadMore.setText("Carregando...");
        final int my = token;
        final int offset = nextOffset;
        pool.execute(() -> {
            try {
                List<AppItem> page = AptoideClient.search(activeQuery, offset);
                ui.post(() -> {
                    if (my != token) return;
                    results.addAll(page);
                    nextOffset += page.size();
                    loadMore.setVisibility(page.size() >= 50 ? View.VISIBLE : View.GONE);
                    loadMore.setText("CARREGAR MAIS");
                    loadMore.setEnabled(true);
                    loadingMore = false;
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (my != token) return;
                    loadMore.setText("TENTAR NOVAMENTE");
                    loadMore.setEnabled(true);
                    loadingMore = false;
                    status.setText("Não foi possível carregar mais resultados: " + e.getMessage());
                    status.setVisibility(View.VISIBLE);
                });
            }
        });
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
