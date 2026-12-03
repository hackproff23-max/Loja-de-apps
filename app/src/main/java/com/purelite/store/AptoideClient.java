package com.purelite.store;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Cliente nativo da API Web Services v7 da Aptoide. */
public final class AptoideClient {
    private static final String API = "https://ws75.aptoide.com/api/7/";
    private static final int TIMEOUT = 10000;
    private static final int PAGE_SIZE = 50;
    private static final Map<String, Cache> CACHE = new LinkedHashMap<String, Cache>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Cache> e) { return size() > 80; }
    };
    private static final class Cache {
        final List<AppItem> items; final long time;
        Cache(List<AppItem> v) { items = v; time = System.currentTimeMillis(); }
    }

    private AptoideClient() {}

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
    }

    private static JSONObject request(String endpoint, String query, int offset) throws Exception {
        String key = endpoint + "|" + query + "|" + offset;
        synchronized (CACHE) {
            Cache c = CACHE.get(key);
            if (c != null && System.currentTimeMillis() - c.time < 180000) {
                JSONObject cached = new JSONObject();
                JSONArray arr = new JSONArray();
                for (AppItem a : c.items) {
                    JSONObject o = new JSONObject();
                    o.put("name", a.name); o.put("icon", a.icon); o.put("path", a.path);
                    o.put("package", a.pkg); o.put("note", a.note); arr.put(o);
                }
                cached.put("datalist", new JSONObject().put("list", arr).put("count", arr.length()));
                return cached;
            }
        }
        String url = API + endpoint + "/query=" + enc(query)
                + "/limit=" + PAGE_SIZE + "/offset=" + offset
                + "/mature=false/language=pt_BR";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(TIMEOUT);
        c.setReadTimeout(TIMEOUT);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "LojaDeApps/1.0 Android");
        int status = c.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? c.getInputStream() : c.getErrorStream();
        StringBuilder body = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line; while ((line = r.readLine()) != null) body.append(line);
        } finally { c.disconnect(); }
        if (status < 200 || status >= 300) throw new java.io.IOException("Aptoide HTTP " + status);
        JSONObject json = new JSONObject(body.toString());
        JSONObject info = json.optJSONObject("info");
        if (info != null && !"OK".equalsIgnoreCase(info.optString("status", "OK")))
            throw new java.io.IOException("Aptoide não conseguiu carregar o catálogo.");
        return json;
    }

    private static List<AppItem> parse(JSONObject json) {
        List<AppItem> out = new ArrayList<>();
        JSONObject data = json.optJSONObject("datalist");
        JSONArray list = data == null ? null : data.optJSONArray("list");
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject a = list.optJSONObject(i);
            if (a == null) continue;
            JSONObject file = a.optJSONObject("file");
            if (file == null) continue;
            String name = a.optString("name", "").trim();
            String pkg = a.optString("package", "").trim();
            String icon = a.optString("icon", "");
            String apk = file.optString("path", "");
            if (name.isEmpty() || pkg.isEmpty() || !apk.startsWith("https://")) continue;
            JSONObject store = a.optJSONObject("store");
            String storeName = store == null ? "Aptoide" : store.optString("name", "Aptoide");
            JSONObject malware = file.optJSONObject("malware");
            String trust = malware == null ? "Não informado" : malware.optString("rank", "Não informado");
            String version = file.optString("vername", "");
            String note = "Versão " + (version.isEmpty() ? "atual" : version)
                    + " • Loja: " + storeName + " • Segurança: " + trust;
            out.add(new AppItem(name, icon, apk, pkg, note));
        }
        return out;
    }

    public static List<AppItem> search(String query) throws Exception {
        return search(query, false);
    }

    public static List<AppItem> search(String query, boolean ignored) throws Exception {
        if (query == null || query.trim().length() < 2) return new ArrayList<>();
        JSONObject json = request("apps/search", query.trim(), 0);
        List<AppItem> items = parse(json);
        synchronized (CACHE) { CACHE.put("apps/search|" + query.trim() + "|0", new Cache(items)); }
        return items;
    }

    public static List<AppItem> home(boolean games) throws Exception {
        return search(games ? "popular games" : "popular apps", true);
    }

    public static String[] detail(AppItem item) {
        return new String[] {
            "Catálogo Aptoide. " + item.note + "\n\nO arquivo é fornecido pela loja indicada. Confira o nome do pacote e a classificação de segurança antes de instalar.",
            ""
        };
    }

    public static List<VersionItem> versions(AppItem item) {
        List<VersionItem> out = new ArrayList<>();
        out.add(new VersionItem("Aptoide • versão disponível", item.path, -1, item.note, "APTOIDE"));
        return out;
    }

    public static String resolveDownload(String href) {
        return href != null && href.startsWith("https://") ? href : null;
    }

    public static String latestUrl(AppItem item) {
        return resolveDownload(item.path);
    }
}
