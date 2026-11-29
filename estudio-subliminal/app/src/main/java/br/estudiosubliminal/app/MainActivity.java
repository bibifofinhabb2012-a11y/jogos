package br.estudiosubliminal.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.InputStream;

/**
 * Tela única: a interface roda numa WebView, servida pelo próprio app no endereço
 * https://estudio.local/ (assim a página tem uma origem de verdade e pode guardar
 * músicas e vozes no IndexedDB). A ponte "Android" faz a voz, a codificação e o salvamento.
 */
public class MainActivity extends Activity {
    static final String ENDERECO = "https://estudio.local/";
    static final int PEDIDO_ARQUIVO = 1;
    static final int PEDIDO_ARMAZENAMENTO = 2;

    WebView web;
    Fala fala;
    Exportador exportador;
    volatile boolean exportando;
    private ValueCallback<Uri[]> escolha;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        fala = new Fala(this);
        exportador = new Exportador(this);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!"estudio.local".equals(u.getHost())) return null;
                String caminho = u.getPath();
                if (caminho == null || caminho.equals("/") || caminho.isEmpty()) caminho = "/index.html";
                try {
                    InputStream in = getAssets().open(caminho.substring(1));
                    String tipo = caminho.endsWith(".html") ? "text/html"
                            : caminho.endsWith(".js") ? "application/javascript"
                            : caminho.endsWith(".css") ? "text/css" : "application/octet-stream";
                    return new WebResourceResponse(tipo, "utf-8", in);
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("estudio.local".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sem navegador */ }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (escolha != null) escolha.onReceiveValue(null);
                escolha = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(i, "Escolha os arquivos de áudio"), PEDIDO_ARQUIVO);
                } catch (Exception e) {
                    escolha = null;
                    cb.onReceiveValue(null);
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Ponte(this), "Android");
        setContentView(web);
        web.loadUrl(ENDERECO + "index.html");
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido == PEDIDO_ARQUIVO && escolha != null) {
            Uri[] uris = null;
            if (resultado == RESULT_OK && dados != null && dados.getClipData() != null) {
                // vários arquivos escolhidos de uma vez
                android.content.ClipData cd = dados.getClipData();
                uris = new Uri[cd.getItemCount()];
                for (int k = 0; k < uris.length; k++) uris[k] = cd.getItemAt(k).getUri();
            } else {
                uris = WebChromeClient.FileChooserParams.parseResult(resultado, dados);
            }
            escolha.onReceiveValue(uris);
            escolha = null;
        }
    }

    /** No Android 9 e anteriores, salvar na pasta Música pede permissão. */
    boolean podeSalvar() {
        if (Build.VERSION.SDK_INT >= 29) return true;
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    void pedirArmazenamento() {
        runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, PEDIDO_ARMAZENAMENTO));
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] resultados) {
        super.onRequestPermissionsResult(pedido, permissoes, resultados);
        if (pedido == PEDIDO_ARMAZENAMENTO) {
            boolean ok = resultados.length > 0 && resultados[0] == PackageManager.PERMISSION_GRANTED;
            js("window.armazenamentoPermitido && window.armazenamentoPermitido(" + ok + ")");
        }
    }

    /** Roda um trecho de JavaScript na página, de qualquer linha de execução. */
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
        web.onResume();
        web.resumeTimers();
    }

    @Override
    protected void onPause() {
        // durante a exportação a página continua trabalhando mesmo se a tela mudar
        if (!exportando) {
            web.evaluateJavascript("window.aoSair && window.aoSair()", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        fala.desligar();
        exportador.cancelar();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.voltarAndroid ? String(window.voltarAndroid()) : 'false'", v -> {
            if (!"\"true\"".equals(v)) moveTaskToBack(true);
        });
    }
}
