package com.purelite.store;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import java.io.IOException;
import java.net.URLEncoder;
import java.net.URL;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Catálogo PlayMods consumido pela interface Android nativa do PureLite. */
public final class PlayModsClient {
    public static final String HOME = "https://www.playmods.io/";
    public static final String UA = "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36 PureLite/9.0";
    private static final int TIMEOUT = 14000;
    private PlayModsClient() {}

    private static Document page(String url) throws IOException {
        return Jsoup.connect(url).userAgent(UA).timeout(TIMEOUT).followRedirects(true).ignoreHttpErrors(false).get();
    }
    private static String clean(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }
    private static String abs(Element e, String attr) {
        if (e == null) return "";
        String v=e.absUrl(attr); if(v==null||v.isEmpty())v=e.attr(attr); return v==null?"":v.trim();
    }
    private static boolean catalogUrl(String value) {
        try {
            URL u=new URL(value); String h=u.getHost().toLowerCase(Locale.ROOT), p=u.getPath().toLowerCase(Locale.ROOT);
            return "https".equalsIgnoreCase(u.getProtocol()) && (h.equals("playmods.io")||h.equals("www.playmods.io"))
                    && (p.startsWith("/app/")||p.startsWith("/game/")||p.startsWith("/pt/app/")||p.startsWith("/pt/game/"));
        } catch(Exception e){return false;}
    }
    private static String image(Element a) {
        if(a==null)return "";
        Element img=a.selectFirst("img");
        if(img==null&&a.parent()!=null)img=a.parent().selectFirst("img");
        if(img==null)return "";
        for(String k:new String[]{"src","data-src","data-lazy-src","srcset"}){
            String v=img.attr(k);
            if(v.contains(","))v=v.substring(0,v.indexOf(',')).trim().split(" ")[0];
            if(v.startsWith("//"))v="https:"+v;
            if(v.startsWith("http"))return v;
        }
        return "";
    }
    private static String packageKey(String url) {
        try {
            String p=new URL(url).getPath(), s=p.substring(p.lastIndexOf('/')+1).replaceAll("[^A-Za-z0-9]+","_");
            if(s.length()>70)s=s.substring(0,70);
            return "playmods_"+s.toLowerCase(Locale.ROOT);
        } catch(Exception e){return "playmods_app";}
    }
    private static List<AppItem> parseCards(Document d) {
        Map<String,AppItem> result=new LinkedHashMap<>();
        for(Element a:d.select("a[href*='/app/'], a[href*='/game/']")){
            String href=abs(a,"href"); if(!catalogUrl(href))continue;
            String name=clean(a.select("h1,h2,h3,h4,.title,.name").text());
            if(name.isEmpty())name=clean(a.attr("title"));
            if(name.isEmpty())name=clean(a.text());
            name=name.replaceAll("(?i)\\bDownload Mod\\b","").trim();
            if(name.isEmpty()||name.length()>120)continue;
            result.put(href,new AppItem(name,image(a),href,packageKey(href)));
        }
        return new ArrayList<>(result.values());
    }
    public static List<AppItem> home(boolean games)throws IOException{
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
    public static List<AppItem> search(String query)throws IOException{return search(query,false);}
    public static List<AppItem> search(String query,boolean hideIncompat)throws IOException{
        String q=URLEncoder.encode(query,"UTF-8"), cat=categoryPath(query);
        if(!cat.isEmpty())try{List<AppItem>x=parseCards(page(HOME+cat));if(!x.isEmpty())return x;}catch(Exception ignored){}
        for(String u:new String[]{HOME+"search?q="+q,HOME+"search?query="+q,HOME+"?s="+q}){
            try{List<AppItem>x=parseCards(page(u));if(!x.isEmpty())return x;}catch(Exception ignored){}
        }
        String n=query.toLowerCase(Locale.ROOT); Map<String,AppItem> found=new LinkedHashMap<>();
        for(String c:new String[]{"apps","games"})for(AppItem a:parseCards(page(HOME+c)))
            if(a.name.toLowerCase(Locale.ROOT).contains(n)||a.path.toLowerCase(Locale.ROOT).contains(n))found.put(a.path,a);
        return new ArrayList<>(found.values());
    }
    public static String[] detail(AppItem item)throws IOException{
        if(!catalogUrl(item.path))throw new IOException("Página do PlayMods inválida");
        Document d=page(item.path);
        String desc=clean(d.select("meta[name=description]").attr("content"));
        if(desc.isEmpty())desc=clean(d.select("meta[property=og:description]").attr("content"));
        if(desc.isEmpty()){Element p=d.selectFirst("main p,article p,.description");if(p!=null)desc=clean(p.text());}
        String banner=d.select("meta[property=og:image]").attr("content");
        if(banner.isEmpty())banner=image(d.selectFirst("main a[href]"));
        return new String[]{desc,banner};
    }
    private static int sdkFrom(String text){
        Matcher m=Pattern.compile("(?i)Android\\s+(\\d+(?:\\.\\d+)?)\\s*\\+").matcher(text);
        if(!m.find())return -1; String v=m.group(1);
        if(v.startsWith("15"))return 35;if(v.startsWith("14"))return 34;if(v.startsWith("13"))return 33;
        if(v.startsWith("12"))return 31;if(v.startsWith("11"))return 30;if(v.startsWith("10"))return 29;
        if(v.startsWith("9"))return 28;if(v.startsWith("8"))return 26;if(v.startsWith("7"))return 24;
        if(v.startsWith("6"))return 23;if(v.startsWith("5"))return 21;return -1;
    }
    public static List<VersionItem> versions(AppItem item)throws IOException{
        if(!catalogUrl(item.path))throw new IOException("Página do PlayMods inválida");
        Document d=page(item.path);List<VersionItem> out=new ArrayList<>();
        for(Element a:d.select("a[href]")){
            String label=clean(a.text()).toLowerCase(Locale.ROOT);if(!label.contains("download"))continue;
            String href=abs(a,"href");if(!href.startsWith("https://"))continue;
            Element p=a.parent();String ctx=clean(p==null? a.text():p.text());
            if(ctx.length()<12&&p!=null&&p.parent()!=null)ctx=clean(p.parent().text());
            String version=ctx.length()>90?ctx.substring(0,90):ctx;
            out.add(new VersionItem(version.isEmpty()?"Versão disponível":version,href,sdkFrom(ctx),ctx));
        }
        return out;
    }
    private static boolean https(String url){try{return "https".equalsIgnoreCase(new URL(url).getProtocol());}catch(Exception e){return false;}}
    private static String downloadTarget(Document d){
        for(Element a:d.select("a[href]")){
            String href=abs(a,"href");
            if(clean(a.text()).toLowerCase(Locale.ROOT).contains("download")&&https(href))return href;
        }
        return "";
    }
    public static String resolveDownload(String href)throws IOException{
        if(href==null||!https(href))return null;
        if(href.toLowerCase(Locale.ROOT).matches(".*\\.(apk|xapk)(\\?.*)?$"))return href;
        if(!catalogUrl(href))return href;
        String target=downloadTarget(page(href));if(target.isEmpty())return null;
        if(!catalogUrl(target))return target;
        return downloadTarget(page(target)).isEmpty()?null:downloadTarget(page(target));
    }
    public static String latestUrl(AppItem item)throws IOException{
        List<VersionItem>v=versions(item);return v.isEmpty()?null:resolveDownload(v.get(0).href);
    }
}