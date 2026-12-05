package br.vozinteira.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.InputStream;

/**
 * Tela única: a interface e a ligação (WebRTC) rodam numa WebView servida em https://voz.local/.
 * A escuta de chamadas com o app fechado fica no serviço Escuta.
 */
public class MainActivity extends Activity {
    static final int PEDIDO_MICROFONE = 1, PEDIDO_NOTIFICACAO = 2, PEDIDO_CAPTURA = 3;
    static MainActivity atual;
    static volatile boolean visivel;

    WebView web;
    private PermissionRequest pedidoPendente;
    private String acaoInicial = "";

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        atual = this;
        Escuta.criarCanais(this);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        guardarAcao(getIntent());

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!"voz.local".equals(u.getHost())) return null;
                String caminho = u.getPath();
                if (caminho == null || caminho.equals("/") || caminho.isEmpty()) caminho = "/index.html";
                try {
                    InputStream in = getAssets().open(caminho.substring(1));
                    String tipo = caminho.endsWith(".html") ? "text/html" : caminho.endsWith(".js") ? "application/javascript" : "application/octet-stream";
                    return new WebResourceResponse(tipo, "utf-8", in);
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }

            /** Se o Android matar a página, guarda o que houve e abre de novo, em vez de fechar o app. */
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                boolean travou = Build.VERSION.SDK_INT >= 26 && d.didCrash();
                Escuta.prefs(MainActivity.this).edit()
                        .putLong("paginaMorreu", System.currentTimeMillis())
                        .putString("paginaMorreuPor", travou ? "travou" : "o Android fechou para liberar memória")
                        .apply();
                if (Escuta.emLigacao) Escuta.mudarLigacao(MainActivity.this, false, "");
                web = null;
                recreate();
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("voz.local".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sem navegador */ }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest p) {
                runOnUiThread(() -> {
                    if (temMicrofone()) p.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    else { pedidoPendente = p; pedirMicrofone(); }
                });
            }
        });
        // a página da ligação não perde prioridade quando a tela apaga
        if (Build.VERSION.SDK_INT >= 26) web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        web.addJavascriptInterface(new Ponte(this), "Android");
        setContentView(web);
        web.loadUrl("https://voz.local/index.html");

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIDO_NOTIFICACAO);
        }
        Escuta.iniciar(this);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        guardarAcao(i);
        // app já aberto: entrega a ação (atender) para a página na hora
        if (!acaoInicial.isEmpty()) js("window.acaoDoAndroid && window.acaoDoAndroid(" + JSONObject.quote(pegarAcao()) + ")");
    }

    private void guardarAcao(Intent i) {
        if (i == null || i.getStringExtra("acao") == null) return;
        try {
            acaoInicial = new JSONObject().put("acao", i.getStringExtra("acao")).put("cid", i.getStringExtra("cid")).toString();
        } catch (Exception e) { acaoInicial = ""; }
    }

    String pegarAcao() { String a = acaoInicial; acaoInicial = ""; return a; }

    boolean temMicrofone() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    void pedirMicrofone() {
        runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PEDIDO_MICROFONE));
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] resultados) {
        super.onRequestPermissionsResult(pedido, permissoes, resultados);
        if (pedido == PEDIDO_MICROFONE) {
            boolean ok = resultados.length > 0 && resultados[0] == PackageManager.PERMISSION_GRANTED;
            if (pedidoPendente != null) {
                if (ok) pedidoPendente.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else pedidoPendente.deny();
                pedidoPendente = null;
            }
            js("window.microfonePermitido && window.microfonePermitido(" + ok + ")");
        }
    }

    /** Pede ao Android para captar o som dos outros apps; a resposta vai para window.partilhaResposta. */
    void pedirCaptura() {
        runOnUiThread(() -> {
            try { startActivityForResult(Partilha.pedido(this), PEDIDO_CAPTURA); }
            catch (Exception e) { js("window.partilhaResposta && window.partilhaResposta(" + JSONObject.quote("Este celular não deixou: " + e.getMessage()) + ")"); }
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != PEDIDO_CAPTURA) return;
        String erro = resultado == RESULT_OK && dados != null ? Partilha.iniciar(this, resultado, dados) : "Você não autorizou.";
        js("window.partilhaResposta && window.partilhaResposta(" + JSONObject.quote(erro) + ")");
    }

    void js(String codigo) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(codigo, null); });
    }

    void manterTela(boolean ligada) {
        runOnUiThread(() -> {
            if (ligada) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        visivel = true;
        if (web == null) return;
        web.onResume();
        web.resumeTimers();
        js("window.aoVoltar && window.aoVoltar()");
    }

    @Override
    protected void onPause() {
        visivel = false;
        // em ligação, a página continua viva (o serviço segura o microfone)
        if (!Escuta.emLigacao && web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (atual == this) atual = null;
        visivel = false;
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.voltarAndroid ? String(window.voltarAndroid()) : 'false'", v -> {
            if (!"\"true\"".equals(v)) moveTaskToBack(true);
        });
    }

    AudioManager audio() { return (AudioManager) getSystemService(AUDIO_SERVICE); }
}
