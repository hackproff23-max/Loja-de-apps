package com.purelite.store;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** Leitura do HTML do APKPure. Se o site mudar o layout, ajustar aqui. */
public class ApkPureClient {
    public static final String BASE = "https://apkpure.com";
    public static final String UA =
            "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    private static final Set<String> BLOCKED = new HashSet<>(Arrays.asList(
            "search", "games", "app", "apps", "game", "category", "topic", "topics",
            "tag", "tags", "region", "about", "privacy-policy", "terms", "user", "article"));

    private static Document get(String url) throws IOException {
        return Jsoup.connect(url).userAgent(UA).timeout(15000).followRedirects(true).get();
    }

    public static List<AppItem> search(String q) throws IOException {
        return parse(get(BASE + "/search?q=" + URLEncoder.encode(q, "UTF-8")));
    }

    public static List<AppItem> home(boolean games) throws IOException {
        return parse(get(BASE + (games ? "/games" : "/app")));
    }

    /** Retorna {descricao, imagemBanner}. */
    public static String[] detail(AppItem item) throws IOException {
        Document d = get(BASE + item.path);
        String desc = meta(d, "og:description");
        if (desc.isEmpty()) desc = meta(d, "description");
        String img = meta(d, "og:image");
        return new String[]{desc, img};
    }

    private static String meta(Document d, String key) {
        Element e = d.selectFirst("meta[property=" + key + "]");
        if (e == null) e = d.selectFirst("meta[name=" + key + "]");
        return e == null ? "" : e.attr("content").trim();
    }

    private static List<AppItem> parse(Document d) {
        LinkedHashMap<String, AppItem> out = new LinkedHashMap<>();
        for (Element a : d.select("a[href]")) {
            String href = a.attr("href").trim();
            if (href.startsWith(BASE)) href = href.substring(BASE.length());
            int q = href.indexOf('?');
            if (q >= 0) href = href.substring(0, q);
            if (!href.startsWith("/")) continue;
            String[] seg = href.substring(1).split("/");
            if (seg.length != 2) continue;
            if (BLOCKED.contains(seg[0])) continue;
            String pkg = seg[1];
            if (!pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) continue;
            Element img = a.selectFirst("img");
            if (img == null) continue;
            String name = a.attr("title").trim();
            if (name.isEmpty()) {
                Element t = a.selectFirst(".p1, .name, p, h2, h3");
                if (t != null) name = t.text().trim();
            }
            if (name.isEmpty()) name = img.attr("alt").trim();
            if (name.isEmpty()) name = a.text().trim();
            if (name.isEmpty()) continue;
            String icon = img.attr("data-src");
            if (icon.isEmpty()) icon = img.attr("src");
            if (icon.startsWith("//")) icon = "https:" + icon;
            if (!out.containsKey(href)) out.put(href, new AppItem(name, icon, href, pkg));
        }
        return new ArrayList<>(out.values());
    }
}
