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
import java.util.List;

/**
 * Configuração das duas páginas escondidas (a que lê os resultados e a do vídeo): só o site e os servidores de mídia dele
 * podem carregar; o resto (anúncios, rastreio, janelas que se abrem sozinhas) é barrado. Os endereços ficam em web/site.json.
 */
class Nav {
    static String base = "https://www.pornhub.com", busca = "/video/search?search=%s&page=%d", video = "/view_video.php?viewkey=%s";
    static final List<String> hosts = new ArrayList<>();
    static final List<String> cookies = new ArrayList<>();

    static void carregarConfig(Context c) {
        try {
            InputStream in = c.getAssets().open("site.json");
            byte[] b = new byte[in.available()]; in.read(b); in.close();
            JSONObject j = new JSONObject(new String(b, "UTF-8"));
            base = j.optString("base", base); busca = j.optString("busca", busca); video = j.optString("video", video);
            hosts.clear(); cookies.clear();
            JSONArray h = j.optJSONArray("hosts"); if (h != null) for (int i = 0; i < h.length(); i++) hosts.add(h.getString(i));
            JSONArray k = j.optJSONArray("cookies"); if (k != null) for (int i = 0; i < k.length(); i++) cookies.add(k.getString(i));
        } catch (Exception e) { Reg.a("site.json: " + e); }
    }

    static String lerAsset(Context c, String nome) {
        try {
            InputStream in = c.getAssets().open(nome);
            byte[] b = new byte[in.available()]; in.read(b); in.close();
            return new String(b, "UTF-8");
        } catch (Exception e) { Reg.a("asset " + nome + ": " + e); return ""; }
    }

    static boolean permitido(String host) {
        if (host == null) return false;
        for (String h : hosts) if (host.equals(h) || host.endsWith("." + h)) return true;
        return false;
    }

    /** O aviso de maioridade já vem marcado: a pessoa confirmou os 18 anos na primeira abertura do app. */
    static void marcarMaioridade() {
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        String dominio = base.replaceFirst("^https://www\\.", ".");
        for (String ck : cookies) cm.setCookie(dominio, ck + "; Path=/; Secure");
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
                if (!"https".equals(r.getUrl().getScheme()) || !permitido(h)) { Reg.bloqueou(h == null ? r.getUrl().getScheme() : h); return true; }
                return false;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String h = r.getUrl().getHost();
                if (permitido(h)) return null;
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
