package br.brinca.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Message;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Os sites e a configuração das páginas escondidas (a que lê os resultados e a do vídeo): só o site em uso e os servidores
 * de mídia dele carregam; o resto (anúncios, rastreio, janelas que se abrem sozinhas) é barrado, a não ser que a pessoa
 * desligue o bloqueio nos ajustes. Tudo vem de web/site.json.
 */
class Nav {
    static class Cfg {
        String id, nome, base, busca, extrair, mp4Baixa, mp4Alta;
        int pag0 = 1;
        final List<String> hosts = new ArrayList<>(), cookies = new ArrayList<>();
        String cookieTexto() { return String.join("; ", cookies); }
    }

    static final List<Cfg> sites = new ArrayList<>();
    /** Sites que a pessoa cadastrou pelo app (Ajustes > Adicionar site). Só tocam link colado, não têm busca. */
    static final List<Cfg> extras = new ArrayList<>();
    /** Sites de um link colado que não bateu com nenhum cadastrado: vale só enquanto o vídeo está tocando. */
    static final Map<String, Cfg> temporarios = new HashMap<>();
    static Cfg atual;
    static volatile boolean bloquear = true;

    static void carregarConfig(Context c) {
        if (sites.isEmpty()) {
            try {
                JSONArray a = new JSONObject(lerAsset(c, "site.json")).getJSONArray("sites");
                for (int i = 0; i < a.length(); i++) {
                    JSONObject j = a.getJSONObject(i);
                    Cfg s = new Cfg();
                    s.id = j.getString("id"); s.nome = j.getString("nome"); s.base = j.getString("base");
                    s.busca = j.getString("busca"); s.extrair = j.getString("extrair"); s.pag0 = j.optInt("pag0", 1);
                    s.mp4Baixa = j.optString("mp4Baixa", null); s.mp4Alta = j.optString("mp4Alta", null);
                    JSONArray h = j.optJSONArray("hosts"); if (h != null) for (int k = 0; k < h.length(); k++) s.hosts.add(h.getString(k));
                    JSONArray ck = j.optJSONArray("cookies"); if (ck != null) for (int k = 0; k < ck.length(); k++) s.cookies.add(ck.getString(k));
                    sites.add(s);
                }
            } catch (Exception e) { Reg.a("site.json: " + e); }
        }
        carregarExtras(c);
        usar(Dados.site(c));
        bloquear = Dados.bloquear(c);
    }

    static void carregarExtras(Context c) {
        extras.clear();
        extras.addAll(Dados.sitesExtras(c));
    }

    static Cfg porId(String id) {
        for (Cfg s : sites) if (s.id.equals(id)) return s;
        for (Cfg s : extras) if (s.id.equals(id)) return s;
        if (temporarios.containsKey(id)) return temporarios.get(id);
        return sites.isEmpty() ? null : sites.get(0);
    }
    static void usar(String id) { atual = porId(id); }

    /** Registra um site encontrado por um link colado que não bate com nenhum cadastrado. */
    static void registrarTemporario(Cfg c) { temporarios.put(c.id, c); }

    /** Procura pelo host (do link colado) entre os sites de fábrica e os cadastrados pela pessoa. */
    static Cfg porHost(String host) {
        if (host == null) return null;
        for (Cfg s : sites) for (String h : s.hosts) if (host.equals(h) || host.endsWith("." + h)) return s;
        for (Cfg s : extras) for (String h : s.hosts) if (host.equals(h) || host.endsWith("." + h)) return s;
        return null;
    }

    /** Relê site.json (depois que os arquivos foram atualizados) e os sites cadastrados pela pessoa. */
    static void recarregar(Context c) { String id = atual == null ? Dados.site(c) : atual.id; sites.clear(); carregarConfig(c); usar(id); }
    static Cfg proximo(Cfg s) { return sites.get((sites.indexOf(s) + 1) % sites.size()); }

    /** Arquivo de leitura dos sites: a versão baixada (se valer) ou a que veio no app. */
    static String lerAsset(Context c, String nome) {
        try { return Remoto.ler(c, nome); }
        catch (Exception e) { Reg.a("arquivo " + nome + ": " + e); return ""; }
    }

    static boolean permitido(String host) {
        if (host == null || atual == null) return false;
        for (String h : atual.hosts) if (host.equals(h) || host.endsWith("." + h)) return true;
        return false;
    }

    /** O aviso de maioridade já vem marcado quando o site usa cookie: a pessoa confirmou os 18 anos na primeira abertura. */
    static void marcarMaioridade() {
        if (atual == null || atual.cookies.isEmpty()) return;
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        String dominio = atual.base.replaceFirst("^https://www\\.", ".").replaceFirst("^https://", ".");
        for (String ck : atual.cookies) cm.setCookie(dominio, ck + "; Path=/; Secure");
        cm.flush();
    }

    interface Pronta { void pagina(WebView w, String url); }

    static WebView criar(Context c, Object ponte, Pronta aoTerminar) {
        WebView w = new WebView(c);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false);
        w.addJavascriptInterface(ponte, "Brinca");
        w.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView v, boolean d, boolean g, Message m) { Reg.a("janela nova barrada"); return false; }
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage m) { return true; }
        });
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String h = r.getUrl().getHost();
                if (!"https".equals(r.getUrl().getScheme())) { Reg.bloqueou(r.getUrl().getScheme()); return true; }
                if (bloquear && !permitido(h)) { Reg.bloqueou(h); return true; }
                return false;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String h = r.getUrl().getHost();
                if (!bloquear || permitido(h)) return null;
                Reg.bloqueou(h);
                return new WebResourceResponse("text/plain", "utf-8", 204, "Bloqueado", new java.util.HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) { Reg.a("carregando " + url); }
            @Override public void onPageFinished(WebView v, String url) { if (aoTerminar != null) aoTerminar.pagina(v, url); }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame()) Reg.a("erro de rede na página: " + e.getDescription() + " (" + e.getErrorCode() + ")");
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                if (r.isForMainFrame()) Reg.a("o site respondeu " + e.getStatusCode() + " para " + r.getUrl());
            }
        });
        return w;
    }
}
