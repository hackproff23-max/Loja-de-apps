package com.purelite.store;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Fonte de dados: API pública JSON do Aptoide (ws75). Sem ler HTML.
 * Cada função tenta mais de um formato de endereço; se o Aptoide mudar a API, ajustar aqui.
 */
public class AptoideClient {
    public static final String API = "https://ws75.aptoide.com/api/7/";
    public static final String UA = "Mozilla/5.0 (Linux; Android 10; Mobile) PureLite/3.0";

    // ---------- rede ----------
    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        int code = c.getResponseCode();
        if (code != 200) throw new IOException("HTTP " + code + " em " + url);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    private static JSONArray listOf(String json) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject dl = root.optJSONObject("datalist");
            if (dl != null) {
                JSONArray a = dl.optJSONArray("list");
                if (a != null) return a;
            }
        } catch (Exception ignored) {
        }
        return new JSONArray();
    }

    private static JSONObject metaOf(String json) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject nodes = root.optJSONObject("nodes");
            if (nodes != null) {
                JSONObject meta = nodes.optJSONObject("meta");
                if (meta != null) {
                    JSONObject data = meta.optJSONObject("data");
                    if (data != null) return data;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Tenta cada endereço até algum devolver uma lista não vazia. */
    private static JSONArray firstList(String... urls) throws IOException {
        IOException last = null;
        for (String u : urls) {
            try {
                JSONArray a = listOf(get(u));
                if (a.length() > 0) return a;
            } catch (IOException e) {
                last = e;
            }
        }
        if (last != null) throw last;
        return new JSONArray();
    }

    private static JSONObject firstMeta(String... urls) throws IOException {
        IOException last = null;
        for (String u : urls) {
            try {
                JSONObject m = metaOf(get(u));
                if (m != null) return m;
            } catch (IOException e) {
                last = e;
            }
        }
        if (last != null) throw last;
        return null;
    }

    private static String https(String u) {
        if (u == null) return "";
        if (u.startsWith("http://")) return "https://" + u.substring(7);
        return u;
    }

    // ---------- listas ----------
    /** Busca digitada pelo usuário: mostra tudo e avisa o que é incompatível. */
    public static List<AppItem> search(String q) throws IOException {
        return search(q, false);
    }

    /** hideIncompat = true esconde o que não roda neste aparelho (usado nas fileiras da tela inicial). */
    public static List<AppItem> search(String q, boolean hideIncompat) throws IOException {
        String e = URLEncoder.encode(q, "UTF-8");
        JSONArray a = firstList(
                API + "apps/search/query=" + e + "/limit=60",
                API + "apps/search?query=" + e + "&limit=60");
        return items(a, hideIncompat);
    }

    public static List<AppItem> home(boolean games) throws IOException {
        String term = games ? "games" : "apps";
        JSONArray a = firstList(
                API + "apps/list/sort=trending/limit=40",
                API + "listApps/sort=trending/limit=40",
                API + "apps/search/query=" + term + "/limit=40",
                API + "apps/search?query=" + term + "&limit=40");
        return items(a, true);
    }

    private static List<AppItem> items(JSONArray a, boolean hideIncompat) {
        List<AppItem> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String pkg = o.optString("package");
            String name = o.optString("name");
            if (pkg.isEmpty() || name.isEmpty()) continue;
            if (isCritical(o)) continue;
            String note = incompatNote(o);
            if (hideIncompat && !note.isEmpty()) continue;
            out.add(new AppItem(name, https(o.optString("icon")), "/" + pkg, pkg, note));
        }
        return out;
    }

    private static boolean isCritical(JSONObject o) {
        JSONObject f = o.optJSONObject("file");
        if (f == null) return false;
        JSONObject mal = f.optJSONObject("malware");
        return mal != null && "CRITICAL".equalsIgnoreCase(mal.optString("rank"));
    }

    /** "" se a versão atual roda neste aparelho; senão o motivo. */
    private static String incompatNote(JSONObject o) {
        VersionItem v = version(o);
        if (v == null) return "";
        if (!Compat.sdkOk(v.minSdk)) return "Exige Android " + Compat.androidName(v.minSdk) + "+";
        if (!Compat.abiOk(v.text)) return "Arquitetura incompatível com o seu aparelho";
        return "";
    }

    // ---------- detalhe ----------
    /** Retorna {descricao, imagemBanner}. */
    public static String[] detail(AppItem item) throws IOException {
        JSONObject m = firstMeta(
                API + "app/get/package_name=" + item.pkg,
                API + "app/get?package_name=" + item.pkg);
        if (m == null) return new String[]{"", ""};
        String desc = "";
        JSONObject media = m.optJSONObject("media");
        if (media != null) desc = media.optString("description");
        if (desc.isEmpty()) desc = m.optString("description");
        String img = https(m.optString("graphic"));
        return new String[]{desc, img};
    }

    /** Versões disponíveis (a mais nova primeiro). O filtro de compatibilidade é feito na tela. */
    public static List<VersionItem> versions(AppItem item) throws IOException {
        List<VersionItem> out = new ArrayList<>();
        try {
            JSONArray a = firstList(
                    API + "listAppVersions/package_name=" + item.pkg + "/limit=30",
                    API + "listAppVersions?package_name=" + item.pkg + "&limit=30");
            for (int i = 0; i < a.length(); i++) {
                VersionItem v = version(a.optJSONObject(i));
                if (v != null) out.add(v);
            }
        } catch (IOException ignored) {
        }
        if (out.isEmpty()) { // plano B: só a versão atual
            JSONObject m = firstMeta(
                    API + "app/get/package_name=" + item.pkg,
                    API + "app/get?package_name=" + item.pkg);
            VersionItem v = version(m);
            if (v != null) out.add(v);
        }
        return out;
    }

    private static VersionItem version(JSONObject o) {
        if (o == null) return null;
        JSONObject f = o.optJSONObject("file");
        if (f == null) return null;
        String path = https(f.optString("path"));
        if (path.isEmpty()) return null;
        JSONObject mal = f.optJSONObject("malware");
        if (mal != null && "CRITICAL".equalsIgnoreCase(mal.optString("rank"))) return null;
        String name = f.optString("vername");
        if (name.isEmpty()) name = "v" + f.optString("vercode");
        int sdk = -1;
        StringBuilder cpus = new StringBuilder();
        JSONObject hw = f.optJSONObject("hardware");
        if (hw != null) {
            sdk = hw.optInt("sdk", -1);
            Object c = hw.opt("cpus");
            if (c instanceof JSONArray) {
                JSONArray ca = (JSONArray) c;
                for (int i = 0; i < ca.length(); i++) cpus.append(ca.optString(i)).append(' ');
            } else if (c instanceof String) {
                cpus.append((String) c);
            }
        }
        return new VersionItem(name, path, sdk, cpus.toString());
    }

    /** O Aptoide já entrega o link direto do APK. */
    public static String resolveDownload(String versionHref) {
        return versionHref;
    }

    /** Link do APK mais recente (quando a lista de versões não carregou). */
    public static String latestUrl(AppItem item) throws IOException {
        JSONObject m = firstMeta(
                API + "app/get/package_name=" + item.pkg,
                API + "app/get?package_name=" + item.pkg);
        VersionItem v = version(m);
        return v == null ? null : v.href;
    }
}
