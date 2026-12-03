package com.purelite.store;

import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Catálogo HappyMod consumido diretamente pelo app nativo.
 * Não incorpora o site em WebView. A coleta usa páginas públicas HTML do domínio oficial.
 */
public final class HappyModClient {
    public static final String HOME = "https://happymod.to/";
    public static final String UA = "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 PureLite/9.0";
    private static final int TIMEOUT = 18000;

    private HappyModClient() {}

    private static Document page(String url) throws IOException {
        return Jsoup.connect(url).userAgent(UA).timeout(TIMEOUT)
                .followRedirects(true).ignoreHttpErrors(false).get();
    }

    private static String absolute(Element e, String attr) {
        String v = e.absUrl(attr);
        if (v == null || v.isEmpty()) v = e.attr(attr);
        return v == null ? "" : v.trim();
    }

    private static boolean official(String url) {
        try {
            java.net.URL u = new java.net.URL(url);
            String h = u.getHost().toLowerCase(Locale.ROOT);
            return "https".equalsIgnoreCase(u.getProtocol())
                    && (h.equals("happymod.to") || h.endsWith(".happymod.to"));
        } catch (Exception e) { return false; }
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static boolean isListing(String url) {
        if (!official(url)) return false;
        String p;
        try { p = new java.net.URL(url).getPath().toLowerCase(Locale.ROOT); }
        catch (Exception e) { return false; }
        return p.contains("-mod/") || p.matches(".*/[^/]+-\\d+-\\d+/?");
    }

    private static String slug(String url) {
        try {
            String p = new java.net.URL(url).getPath();
            String s = p.substring(p.lastIndexOf('/', Math.max(0, p.length()-2)) + 1);
            s = s.replaceAll("[^A-Za-z0-9._-]", "");
            if (s.length() > 70) s = s.substring(0, 70);
            return s.isEmpty() ? "happymod.app" : "hm." + s;
        } catch (Exception e) { return "happymod.app"; }
    }

    private static String packageFrom(String text, String url) {
        Matcher m = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+){2,}").matcher(text);
        while (m.find()) {
            String s = m.group();
            if (!s.startsWith("https.") && !s.startsWith("www.")) return s;
        }
        return slug(url).replace('-', '.');
    }

    private static String imageFor(Element a) {
        Element img = a.selectFirst("img");
        if (img == null) return "";
        for (String attr : new String[]{"data-src","data-original","data-lazy-src","src"}) {
            String v = absolute(img, attr);
            if (!v.isEmpty() && !v.startsWith("data:")) return v;
        }
        return "";
    }

    private static List<AppItem> parseCards(Document doc) {
        Map<String, AppItem> found = new LinkedHashMap<>();
        Elements links = doc.select("a[href]");
        for (Element a : links) {
            String href = absolute(a, "href");
            if (!isListing(href)) continue;
            String name = clean(a.select("h1,h2,h3,h4,.title,.name,.app-name").text());
            if (name.isEmpty()) name = clean(a.attr("title"));
            if (name.isEmpty()) name = clean(a.text());
            if (name.isEmpty()) continue;
            String icon = imageFor(a);
            if (icon.isEmpty()) {
                Element parent = a.parent();
                if (parent != null) icon = imageFor(parent);
            }
            String pkg = packageFrom(clean(a.text() + " " + a.attr("title")), href);
            found.put(href, new AppItem(name, icon, href, pkg));
        }
        return new ArrayList<>(found.values());
    }

    public static List<AppItem> search(String query) throws IOException {
        return search(query, false);
    }

    public static List<AppItem> search(String query, boolean hideIncompat) throws IOException {
        String q = URLEncoder.encode(query, "UTF-8");
        Document d = page(HOME + "search.html?search=" + q);
        List<AppItem> out = parseCards(d);
        if (out.isEmpty()) {
            // Segunda forma observada em formulários do próprio domínio.
            d = page(HOME + "search.html?search=" + q + "&page=1");
            out = parseCards(d);
        }
        return out;
    }

    public static List<AppItem> home(boolean games) throws IOException {
        Document d = page(HOME);
        List<AppItem> all = parseCards(d);
        // A página inicial pode misturar apps e jogos; mantém cards reais do catálogo.
        return all;
    }

    public static String[] detail(AppItem item) throws IOException {
        String url = item.path.startsWith("http") ? item.path : HOME;
        Document d = page(url);
        String desc = clean(d.select("meta[name=description]").attr("content"));
        if (desc.isEmpty()) desc = clean(d.select("meta[property=og:description]").attr("content"));
        if (desc.isEmpty()) desc = clean(d.select(".description,.app-description,.detail-description,#description").text());
        String banner = d.select("meta[property=og:image]").attr("content");
        if (banner.isEmpty()) banner = d.select("img").stream()
                .map(e -> absolute(e, "src")).filter(s -> !s.isEmpty()).findFirst().orElse("");
        return new String[]{desc, banner};
    }

    public static List<VersionItem> versions(AppItem item) throws IOException {
        Document d = page(item.path);
        List<VersionItem> out = new ArrayList<>();
        for (Element a : d.select("a[href]")) {
            String href = absolute(a, "href");
            if (!official(href) || href.equals(item.path)) continue;
            String text = clean(a.text());
            String low = text.toLowerCase(Locale.ROOT);
            if (low.contains("download") || low.contains("apk") || low.contains("version")
                    || low.matches(".*\\bv?\\d+(?:\\.\\d+){1,4}\\b.*")) {
                if (href.toLowerCase(Locale.ROOT).contains(".apk")) {
                    out.add(new VersionItem(text.isEmpty() ? "APK" : text, href, -1, text));
                } else if (isListing(href) || href.contains("version") || href.contains("download")) {
                    out.add(new VersionItem(text.isEmpty() ? "Versão disponível" : text, href, -1, text));
                }
            }
        }
        if (out.isEmpty()) {
            String direct = findDownload(d);
            if (!direct.isEmpty()) out.add(new VersionItem("Versão disponível", direct, -1, "APK"));
        }
        return out;
    }

    private static String findDownload(Document d) {
        for (Element a : d.select("a[href]")) {
            String href = absolute(a, "href");
            String label = clean(a.text()).toLowerCase(Locale.ROOT);
            String low = href.toLowerCase(Locale.ROOT);
            if ((low.contains(".apk") || label.contains("download")) && official(href)) return href;
        }
        for (Element e : d.select("meta[content]")) {
            String c = e.attr("content");
            if (c.toLowerCase(Locale.ROOT).contains(".apk") && official(c)) return c;
        }
        return "";
    }

    public static String resolveDownload(String href) throws IOException {
        if (href == null || href.trim().isEmpty()) return null;
        if (!official(href)) return null;
        if (href.toLowerCase(Locale.ROOT).contains(".apk")) return href;
        Document d = page(href);
        String direct = findDownload(d);
        if (!direct.isEmpty()) return direct;
        // Botões de download podem apontar para uma página intermediária oficial.
        for (Element a : d.select("a[href]")) {
            String next = absolute(a, "href");
            String label = clean(a.text()).toLowerCase(Locale.ROOT);
            if (official(next) && label.contains("download")) {
                Document second = page(next);
                direct = findDownload(second);
                if (!direct.isEmpty()) return direct;
            }
        }
        return null;
    }

    public static String latestUrl(AppItem item) throws IOException {
        List<VersionItem> v = versions(item);
        return v.isEmpty() ? null : resolveDownload(v.get(0).href);
    }
}