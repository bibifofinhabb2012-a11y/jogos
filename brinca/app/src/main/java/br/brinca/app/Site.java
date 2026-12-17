package br.brinca.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Lê a página de resultados do site numa página escondida e entrega a lista pronta. */
class Site {
    interface Resposta {
        void ok(List<Item> itens, boolean temProxima);
        void erro(String motivo);
    }

    private final Context ctx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private WebView web;
    private String js = "";
    private int geracao = 0;   // cada busca nova cancela a anterior
    private Resposta resp;
    private int tentativas;
    private long inicio;

    Site(Context c) { ctx = c; }

    public class Ponte {
        @JavascriptInterface public void estado(String j) { /* só o player usa */ }
        @JavascriptInterface public void acabou() { }
        @JavascriptInterface public void log(String t) { Reg.a("página: " + t); }
    }

    void iniciar(android.view.ViewGroup pai) {
        Nav.carregarConfig(ctx);
        js = Nav.lerAsset(ctx, "extrair.js");
        web = Nav.criar(ctx, new Ponte(), (w, url) -> h.post(() -> injetar()));
        pai.addView(web, new android.view.ViewGroup.LayoutParams(2, 2));
        web.setAlpha(0f);
    }

    void buscar(String termo, int pagina, Resposta r) {
        final int g = ++geracao;
        resp = r; tentativas = 0; inicio = System.currentTimeMillis();
        Nav.marcarMaioridade();
        String url;
        try { url = Nav.base + String.format(Nav.busca, URLEncoder.encode(termo, "UTF-8"), pagina); }
        catch (Exception e) { r.erro("Não consegui montar o endereço da busca: " + e); return; }
        Reg.a("busca '" + termo + "' página " + pagina);
        web.stopLoading();
        web.loadUrl(url);
        h.postDelayed(() -> { if (g == geracao && resp != null) falhou("Demorou mais de 25 segundos. Sem internet, ou o site não respondeu."); }, 25000);
    }

    void cancelar() { geracao++; resp = null; if (web != null) web.stopLoading(); }

    private void injetar() {
        if (resp == null) return;
        final int g = geracao;
        web.evaluateJavascript(js, v -> h.postDelayed(() -> sondar(g), 300));
    }

    private void sondar(int g) {
        if (g != geracao || resp == null) return;
        tentativas++;
        web.evaluateJavascript("window.__extrair ? window.__extrair() : null", v -> {
            if (g != geracao || resp == null) return;
            try {
                Object o = new JSONTokener(v).nextValue();
                if (!(o instanceof String)) { repetir(g, "a leitura da página não respondeu"); return; }
                JSONObject j = new JSONObject((String) o);
                String est = j.optString("estado");
                if (est.equals("ok")) {
                    JSONArray a = j.getJSONArray("itens");
                    List<Item> itens = new ArrayList<>();
                    for (int i = 0; i < a.length(); i++) itens.add(Item.de(a.getJSONObject(i)));
                    Resposta r = resp; resp = null;
                    Reg.a(itens.size() + " resultados em " + (System.currentTimeMillis() - inicio) + " ms");
                    r.ok(itens, j.optBoolean("proxima"));
                } else if (est.equals("vazio") && tentativas > 4) {
                    falhou("A página abriu mas não achei vídeos. Pode não haver resultados, ou o site mudou. Título da página: "
                            + j.optString("titulo") + ". Começo do texto: " + j.optString("trecho"));
                } else repetir(g, est);
            } catch (Exception e) { repetir(g, "resposta ilegível: " + e); }
        });
    }

    private void repetir(int g, String porque) {
        if (tentativas > 40) { falhou("Esperei 20 segundos pelos resultados e eles não apareceram (" + porque + ")."); return; }
        h.postDelayed(() -> sondar(g), 500);
    }

    private void falhou(String m) {
        Resposta r = resp; resp = null; geracao++;
        Reg.a("falha na busca: " + m);
        if (r != null) r.erro(m);
    }
}
