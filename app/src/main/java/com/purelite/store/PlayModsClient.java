package com.purelite.store;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.io.IOException;
import java.net.URLEncoder;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;

/** Catálogo PlayMods consumido pela interface Android nativa do PureLite. */
public final class PlayModsClient {
    public static final String HOME = "https://www.playmods.io/";
    public static final String UA = "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 PureLite/9.0";
    private static final int TIMEOUT = 5500;
    private static final long CACHE_MS = 3 * 60 * 1000L;
    private static final Map<String, CachedPage> PAGE_CACHE = new ConcurrentHashMap<>();
    private static final class CachedPage { final Document doc; final long time; CachedPage(Document d) { doc=d; time=System.currentTimeMillis(); } }
    private static final ExecutorService SEARCH_POOL = Executors.newFixedThreadPool(4);
    private PlayModsClient() {}

    private static Document page(String url) throws IOException {
        CachedPage cached = PAGE_CACHE.get(url);
        if (cached != null && System.currentTimeMillis() - cached.time < CACHE_MS) return cached.doc;

        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                org.jsoup.Connection.Response response = Jsoup.connect(url)
                        // Use a normal browser identity; some edge/CDN rules reject custom app UAs.
                        .userAgent("Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                        .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
                        .header("Cache-Control", "no-cache")
                        .referrer(HOME)
                        .timeout(15000)
                        .followRedirects(true)
                        .ignoreHttpErrors(true)
                        .execute();
                int status = response.statusCode();
                Document doc = response.parse();
                if (status == 403 || status == 429)
                    throw new IOException("PlayMods recusou a conexão (HTTP " + status + "). Tente novamente mais tarde.");
                if (status < 200 || status >= 400)
                    throw new IOException("PlayMods respondeu HTTP " + status + ".");
                PAGE_CACHE.put(url, new CachedPage(doc));
                return doc;
            } catch (IOException e) {
                last = e;
                if (attempt == 0 && !(e.getMessage() != null && e.getMessage().startsWith("PlayMods respondeu HTTP"))) {
                    try { Thread.sleep(350); } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Carregamento interrompido.", interrupted);
                    }
                }
            }
        }
        throw new IOException("Falha ao acessar PlayMods: " +
                (last == null || last.getMessage() == null ? "erro de rede desconhecido" : last.getMessage()), last);
    }
    private static String clean(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }
    private static String abs(Element e, String attr) {
        if(e==null)return "";
        String v=e.absUrl(attr);if(v==null||v.isEmpty())v=e.attr(attr);
        if(v.startsWith("//"))v="https:"+v;
        if(v.startsWith("/"))v=HOME.substring(0,HOME.length()-1)+v;
        return v==null?"":v.trim();
    }
    private static boolean catalogUrl(String value) {
        try {
            URL u=new URL(value);String h=u.getHost().toLowerCase(Locale.ROOT),p=u.getPath().toLowerCase(Locale.ROOT);
            return "https".equalsIgnoreCase(u.getProtocol())&&(h.equals("playmods.io")||h.equals("www.playmods.io"))
                    &&p.matches(".*/(app|game)/[^/]+/?");
        }catch(Exception e){return false;}
    }
    private static String srcset(String value){
        if(value==null||value.trim().isEmpty())return "";
        for(String candidate:value.split(",")){
            String u=candidate.trim().split("\\s+")[0];
            if(u.startsWith("http"))return u;
            if(u.startsWith("//"))return "https:"+u;
        }
        return "";
    }
    private static String image(Element a){
        if(a==null)return "";
        Element scope=a;
        for(int level=0;level<3&&scope!=null;level++,scope=scope.parent()){
            for(Element img:scope.select("img")){
                for(String k:new String[]{"data-src","data-original","data-lazy-src","data-original-src","data-image","src","data-srcset","srcset"}){
                    String raw=img.attr(k),v=k.contains("srcset")?srcset(raw):raw.trim();
                    if(v.startsWith("//"))v="https:"+v;
                    if(v.startsWith("http"))return v;
                    if(v.startsWith("/"))return HOME.substring(0,HOME.length()-1)+v;
                }
            }
            for(Element source:scope.select("picture source[srcset]")){
                String v=srcset(source.attr("srcset"));if(!v.isEmpty())return v;
            }
            for(Element styled:scope.select("[style*=background]")){
                java.util.regex.Matcher m=java.util.regex.Pattern.compile("url\\(['\\\"]?(.*?)['\\\"]?\\)").matcher(styled.attr("style"));
                if(m.find()){
                    String v=m.group(1);if(v.startsWith("//"))v="https:"+v;
                    if(v.startsWith("/"))v=HOME.substring(0,HOME.length()-1)+v;
                    if(v.startsWith("http"))return v;
                }
            }
        }
        return "";
    }
    private static String packageKey(String url){
        try{String p=new URL(url).getPath(),s=p.substring(p.lastIndexOf('/')+1).replaceAll("[^A-Za-z0-9]+","_");
            if(s.length()>70)s=s.substring(0,70);return "playmods_"+s.toLowerCase(Locale.ROOT);
        }catch(Exception e){return "playmods_app";}
    }
    private static String extractName(Element a) {
        // A estrutura atual mistura título, nota, descrição e botão dentro do mesmo link.
        for (String selector : new String[]{"h1,h2,h3,h4", "[class*=title]", "[class*=name]", "[itemprop=name]"}) {
            for (Element e : a.select(selector)) {
                String value = clean(e.text());
                if (value.length() >= 2 && value.length() <= 100
                        && !value.toLowerCase(Locale.ROOT).contains("download mod")
                        && !value.toLowerCase(Locale.ROOT).contains("baixar mod")) return value;
            }
        }
        // Fallback: o primeiro texto antes da nota/versão e da descrição do app.
        String raw = clean(a.text());
        if (raw.isEmpty()) raw = clean(a.attr("aria-label"));
        if (raw.isEmpty()) raw = clean(a.attr("title"));
        java.util.regex.Matcher rating = java.util.regex.Pattern
                .compile("^(.{2,90}?)(?:\\\\s+\\\\d(?:\\\\.\\\\d)?(?:\\\\s|$))").matcher(raw);
        if (rating.find()) return clean(rating.group(1));
        int download = raw.toLowerCase(Locale.ROOT).indexOf("download mod");
        if (download > 0) raw = raw.substring(0, download);
        int portuguese = raw.toLowerCase(Locale.ROOT).indexOf("baixar mod");
        if (portuguese > 0) raw = raw.substring(0, portuguese);
        // Se o card não tiver heading, usa o menor texto interno que pareça um título.
        String best = "";
        for (Element e : a.select("span,div,p,strong,b")) {
            String value = clean(e.ownText());
            if (value.length() >= 2 && value.length() <= 90
                    && (best.isEmpty() || value.length() < best.length())) best = value;
        }
        if (!best.isEmpty()) return best;
        // Último recurso: nunca descarta um card só porque a descrição veio junto.
        if (raw.length() > 90) raw = raw.substring(0, 90).trim();
        return clean(raw);
    }

    private static java.util.List<AppItem> parseCards(Document d) {
        Map<String, AppItem> out = new LinkedHashMap<>();
        for (Element a : d.select("a[href]")) {
            String href = abs(a, "href");
            if (!catalogUrl(href)) continue;
            String name = extractName(a);
            name = name.replaceAll("(?i)\\\\b(Download Mod|Baixar Mod|MOD APK)\\\\b", "").trim();
            if (name.isEmpty() || name.length() > 120) continue;
            String icon = image(a);
            // Não deixa uma imagem decorativa do card substituir a capa: prefere imagem com alt.
            if (icon.isEmpty()) {
                Element img = a.selectFirst("img");
                if (img != null) {
                    String candidate = img.attr("abs:src");
                    if (candidate.isEmpty()) candidate = img.attr("abs:data-src");
                    if (candidate.startsWith("http")) icon = candidate;
                }
            }
            out.put(href, new AppItem(name, icon, href, packageKey(href)));
        }
        return new ArrayList<>(out.values());
    }
    public static java.util.List<AppItem> home(boolean games)throws IOException{
        return parseCards(page(HOME+(games?"games":"apps")));
    }
    private static String categoryPath(String query){
        String q=query.toLowerCase(Locale.ROOT);
        if(q.contains("action"))return "games/action";
        if(q.contains("racing"))return "games/racing";
        if(q.contains("sports"))return "games/sports";
        if(q.contains("puzzle"))return "games/puzzle";
        if(q.contains("strategy"))return "games/strategy";
        if(q.contains("adventure"))return "games/adventure";
        if(q.contains("simulation"))return "games/simulation";
        if(q.contains("rpg"))return "games/rpg";
        if(q.contains("social"))return "apps/social";
        if(q.contains("tools")||q.contains("browser")||q.contains("launcher"))return "apps/tools";
        if(q.contains("photo"))return "apps/photography";
        if(q.contains("music"))return "apps/video-music";
        if(q.contains("messenger"))return "apps/communication";
        if(q.contains("productivity"))return "apps/business";
        return "";
    }
    private static String normalize(String s){
        return java.text.Normalizer.normalize(s==null?"":s,java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();
    }
    private static boolean matches(AppItem item,String query){
        String q=normalize(query),name=normalize(item.name),slug=normalize(item.path);
        if(q.isEmpty())return false;
        if(name.contains(q)||slug.contains(q))return true;
        for(String word:q.split("\\s+"))
            if(word.length()>1&&!name.contains(word)&&!slug.contains(word))return false;
        return true;
    }
    private static java.util.List<AppItem> filter(java.util.List<AppItem> source,String query){
        java.util.List<AppItem> out=new ArrayList<>();
        for(AppItem item:source)if(matches(item,query))out.add(item);
        return out;
    }
    public static java.util.List<AppItem> search(String query)throws IOException{return search(query,false);}
    public static java.util.List<AppItem> search(String query,boolean hideIncompat)throws IOException{
        if(query==null||query.trim().isEmpty())return new ArrayList<>();
        if(hideIncompat){
            String category=categoryPath(query);
            if(!category.isEmpty())return parseCards(page(HOME+category));
        }
        String q=URLEncoder.encode(query,"UTF-8");
        for(String url:new String[]{HOME+"search?q="+q,HOME+"search?query="+q}){
            try{
                java.util.List<AppItem> result=filter(parseCards(page(url)),query);
                if(!result.isEmpty())return result;
            }catch(Exception ignored){}
        }
        // O PlayMods divide o catálogo em várias páginas. Procurar só nas páginas 1 e 2
        // faz termos menos comuns (ex.: GBA) parecerem inexistentes.
        CompletionService<java.util.List<AppItem>> completed=new ExecutorCompletionService<>(SEARCH_POOL);
        int jobs=0;
        for(String section:new String[]{"games","apps"}) {
            for(int p=1;p<=21;p++) {
                final String url=HOME+section+(p==1?"":"/"+p);
                completed.submit(()->filter(parseCards(page(url)),query));
                jobs++;
            }
        }
        Map<String,AppItem> found=new LinkedHashMap<>();
        long deadline=System.currentTimeMillis()+25000L;
        for(int i=0;i<jobs;i++){
            long left=deadline-System.currentTimeMillis();
            if(left<=0)break;
            try{
                Future<java.util.List<AppItem>> f=completed.poll(left,TimeUnit.MILLISECONDS);
                if(f==null)break;
                for(AppItem item:f.get())found.put(item.path,item);
            }catch(Exception ignored){}
        }
        return new ArrayList<>(found.values());
    }
    public static String[] detail(AppItem item)throws IOException{
        if(!catalogUrl(item.path))throw new IOException("Página do PlayMods inválida");
        Document d=page(item.path);
        String desc=clean(d.select("meta[name=description]").attr("content"));
        if(desc.isEmpty())desc=clean(d.select("meta[property=og:description]").attr("content"));
        if(desc.isEmpty()){Element p=d.selectFirst("main p,article p,.description");if(p!=null)desc=clean(p.text());}
        String banner=d.select("meta[property=og:image]").attr("content");
        if(banner.startsWith("//"))banner="https:"+banner;
        if(banner.startsWith("/")&&!banner.startsWith("//"))banner=HOME.substring(0,HOME.length()-1)+banner;
        if(banner.isEmpty())banner=image(d.selectFirst("main"));
        return new String[]{desc,banner};
    }
    private static int sdkFrom(String text){
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)Android\\s+(\\d+(?:\\.\\d+)?)\\s*\\+").matcher(text);
        if(!m.find())return -1;String v=m.group(1);
        if(v.startsWith("15"))return 35;if(v.startsWith("14"))return 34;if(v.startsWith("13"))return 33;
        if(v.startsWith("12"))return 31;if(v.startsWith("11"))return 30;if(v.startsWith("10"))return 29;
        if(v.startsWith("9"))return 28;if(v.startsWith("8"))return 26;if(v.startsWith("7"))return 24;
        if(v.startsWith("6"))return 23;if(v.startsWith("5"))return 21;return -1;
    }
    private static boolean https(String url) {
        try { return "https".equalsIgnoreCase(new URL(url).getProtocol()); }
        catch (Exception e) { return false; }
    }

    private static String normalizeUrl(String raw, String base) {
        if (raw == null) return "";
        String value = raw.trim().replace("&amp;", "&").replace("\\/", "/");
        if (value.startsWith("//")) value = "https:" + value;
        try {
            java.net.URI b = new java.net.URI(base);
            java.net.URI u = b.resolve(value);
            return u.toString();
        } catch (Exception e) { return value; }
    }

    private static String scriptDownload(Document d, String base) {
        for (Element script : d.select("script")) {
            String body = script.data();
            if (body == null || body.isEmpty()) body = script.html();
            body = body.replace("\\/", "/");
            int from = 0;
            while ((from = body.indexOf("http", from)) >= 0) {
                int end = from;
                while (end < body.length()) {
                    char ch = body.charAt(end);
                    if (Character.isWhitespace(ch) || ch == '"' || ch == '\'' || ch == '<' || ch == '>') break;
                    end++;
                }
                String candidate = normalizeUrl(body.substring(from, end), base);
                String low = candidate.toLowerCase(Locale.ROOT);
                if (https(candidate) && (low.contains("download")
                        || low.matches(".*\\.(apk|xapk)(\\?.*)?$"))) return candidate;
                from = Math.max(end, from + 4);
            }
        }
        return "";
    }

    private static String downloadTarget(Document d, String base) {
        for (Element e : d.select("a[href],button[data-href],button[data-url],button[onclick],[data-download-url],[onclick]")) {
            String href = e.hasAttr("href") ? e.attr("href") : "";
            if (href.isEmpty()) href = e.attr("data-download-url");
            if (href.isEmpty()) href = e.attr("data-href");
            if (href.isEmpty()) href = e.attr("data-url");
            if (href.isEmpty()) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("(?i)(?:location\\.href|window\\.open)\\s*\\(?\\s*['\\\"]([^'\\\"]+)").matcher(e.attr("onclick"));
                if (m.find()) href = m.group(1);
            }
            String label = (clean(e.text()) + " " + e.attr("aria-label") + " "
                    + e.attr("title") + " " + href).toLowerCase(Locale.ROOT);
            if (!label.contains("download") && !label.contains("baixar")
                    && !label.contains(".apk") && !label.contains(".xapk")) continue;
            String candidate = normalizeUrl(href, base);
            if (https(candidate)) return candidate;
        }
        return scriptDownload(d, base);
    }

    public static java.util.List<VersionItem> versions(AppItem item) throws IOException {
        if (!catalogUrl(item.path)) throw new IOException("Página do PlayMods inválida");
        Document d = page(item.path);
        java.util.List<VersionItem> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Element a : d.select("a[href], [data-download-url], [data-href], [data-url]")) {
            String href = a.hasAttr("href") ? a.attr("href") : a.attr("data-download-url");
            if (href.isEmpty()) href = a.attr("data-href");
            if (href.isEmpty()) href = a.attr("data-url");
            String label = clean(a.text() + " " + a.attr("aria-label") + " " + a.attr("title")).toLowerCase(Locale.ROOT);
            String candidate = normalizeUrl(href, item.path);
            String low = candidate.toLowerCase(Locale.ROOT);
            boolean downloadLink = label.contains("download") || label.contains("baixar")
                    || low.contains("download") || low.matches(".*\\\\.(apk|xapk)(\\\\?.*)?$");
            if (!downloadLink || !https(candidate) || !seen.add(candidate)) continue;
            Element p = a.parent();
            String context = clean(p == null ? a.text() : p.text());
            if (context.length() < 12 && p != null && p.parent() != null) context = clean(p.parent().text());
            String version = context.length() > 100 ? context.substring(0, 100) : context;
            out.add(new VersionItem(version.isEmpty() ? "Versão disponível" : version,
                    candidate, sdkFrom(context), context));
        }
        if (out.isEmpty()) {
            // Algumas páginas montam o botão via JavaScript; deixa a página como alvo
            // para o resolvedor procurar a URL assinada no HTML e nos scripts.
            out.add(new VersionItem("MOD • versão mais recente disponível", item.path, -1, "", "MOD"));
        }

        // A Google Play não oferece histórico público de APKs antigos. Incluímos a
        // versão oficial atual como destino para a página oficial, sem inventar número.
        try {
            String q = URLEncoder.encode(item.name, "UTF-8");
            Document store = Jsoup.connect("https://play.google.com/store/search?q=" + q + "&c=apps&hl=pt_BR&gl=BR")
                    .userAgent("Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
                    .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                    .timeout(12000).followRedirects(true).get();
            String wanted = normalize(item.name);
            for (Element a : store.select("a[href*=/store/apps/details]")) {
                String title = clean(a.text());
                if (title.isEmpty()) title = clean(a.attr("aria-label"));
                if (title.isEmpty()) title = clean(a.attr("title"));
                String href = a.attr("href");
                if (!normalize(title).equals(wanted)) continue;
                java.util.regex.Matcher id = java.util.regex.Pattern.compile("[?&]id=([A-Za-z0-9_.]+)").matcher(href);
                if (!id.find()) continue;
                String official = "https://play.google.com/store/apps/details?id=" + id.group(1) + "&hl=pt_BR&gl=BR";
                out.add(new VersionItem("OFICIAL • versão atual na Google Play", official, -1,
                        "Instalação e atualização pela loja oficial do desenvolvedor.", "OFICIAL"));
                break;
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static String resolveDownload(String href) throws IOException {
        if (href == null || !https(href)) return null;
        String low = href.toLowerCase(Locale.ROOT);
        if (low.matches(".*\\\\.(apk|xapk)(\\\\?.*)?$")) return href;

        Document d = page(href);
        String target = downloadTarget(d, href);
        if (target.isEmpty()) return null;
        String targetLow = target.toLowerCase(Locale.ROOT);
        if (targetLow.matches(".*\\\\.(apk|xapk)(\\\\?.*)?$")) return target;
        if (targetLow.contains("/download")) return target;

        // O PlayMods pode interpor uma página de confirmação antes do endereço temporário.
        if (catalogUrl(target) || targetLow.contains("/download") || targetLow.contains("download=")) {
            try {
                Document next = page(target);
                String finalTarget = downloadTarget(next, target);
                if (!finalTarget.isEmpty()) return finalTarget;
            } catch (Exception ignored) { }
        }
        return target;
    }

    public static String latestUrl(AppItem item) throws IOException {
        java.util.List<VersionItem> list = versions(item);
        if (list.isEmpty()) return null;
        return resolveDownload(list.get(0).href);
    }

}