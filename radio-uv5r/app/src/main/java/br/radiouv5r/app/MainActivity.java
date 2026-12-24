package br.radiouv5r.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.hoho.android.usbserial.driver.UsbSerialDriver;
import com.hoho.android.usbserial.driver.UsbSerialPort;
import com.hoho.android.usbserial.driver.UsbSerialProber;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Rádio Acessível: a página de web/ num WebView. A página fala com o cabo por Cabo.pedir(id, ação, json)
 * e recebe a resposta em caboVolta(id, ok, dado).
 */
public class MainActivity extends Activity {
    private static final int ARQUIVO = 11;
    private static final String PERMISSAO = "br.radiouv5r.app.USB";
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService cabo = Executors.newSingleThreadExecutor(); // uma conversa por vez, em ordem
    private WebView web;
    private UsbSerialPort porta;
    private ValueCallback<Uri[]> escolha;
    private Atualizar atualizador;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        web.setBackgroundColor(Color.rgb(16, 20, 24));
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> volta, FileChooserParams p) {
                if (escolha != null) escolha.onReceiveValue(null);
                escolha = volta;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i, ARQUIVO);
                return true;
            }
        });
        web.addJavascriptInterface(new Ponte(), "Cabo");
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 35) {
            web.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
        web.loadUrl("file:///android_asset/index.html");
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = ouvinte;
        h.postDelayed(atualizador::verificar, 2500);
    }

    private final Atualizar.Ouvinte ouvinte = new Atualizar.Ouvinte() {
        @Override public void verificada(JSONObject j, String erro) {
            // sem versão publicada ou sem internet: não incomoda
            if (j == null || j.optInt("versionCode") <= j.optInt("instalada")) return;
            avisarPagina(obj("versao", j.optString("versionName"), "novidades", j.optString("novidades")));
        }
        @Override public void progresso(int pct) { avisarPagina(obj("progresso", pct)); }
        @Override public void baixada(boolean ok, String erro) {
            if (ok) atualizador.instalar(); else avisarPagina(obj("erro", erro));
        }
        @Override public void resultado(String tipo, String erro) {
            if (!"perguntar".equals(tipo)) avisarPagina(obj("erro", "permissao".equals(tipo) ? "permita instalar e toque de novo no botão." : "não instalou. " + erro));
        }
    };

    private static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception e) { /* nada */ }
        return o;
    }
    private void avisarPagina(JSONObject o) { h.post(() -> web.evaluateJavascript("window.atualizacao && atualizacao(" + o + ")", null)); }

    @Override protected void onResume() { super.onResume(); Atualizar.telaAberta = this; Atualizar.ouvinte = ouvinte; }

    @Override
    protected void onDestroy() {
        cabo.execute(this::fecharPorta);
        cabo.shutdown();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.appVoltar ? appVoltar() : false", r -> { if (!"true".equals(r)) super.onBackPressed(); });
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dado) {
        if (pedido != ARQUIVO || escolha == null) return;
        Uri u = resultado == RESULT_OK && dado != null ? dado.getData() : null;
        escolha.onReceiveValue(u == null ? null : new Uri[]{u});
        escolha = null;
    }

    // ------------------------------------------------------------------ cabo

    private void fecharPorta() {
        if (porta == null) return;
        try { porta.close(); } catch (IOException e) { /* o cabo já saiu */ }
        porta = null;
    }

    private void abrirPorta(int baud) throws Exception {
        fecharPorta();
        UsbManager um = (UsbManager) getSystemService(USB_SERVICE);
        List<UsbSerialDriver> achados = UsbSerialProber.getDefaultProber().findAllDrivers(um);
        if (achados.isEmpty()) throw new Exception("Não achei o cabo. Ligue o cabo no celular com o adaptador OTG e, se o Android tiver o ajuste OTG, deixe ligado.");
        UsbSerialDriver driver = achados.get(0);
        UsbDevice d = driver.getDevice();
        if (!um.hasPermission(d)) {
            int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
            um.requestPermission(d, PendingIntent.getBroadcast(this, 0, new Intent(PERMISSAO).setPackage(getPackageName()), flags));
            for (int i = 0; i < 300 && !um.hasPermission(d); i++) Thread.sleep(100);
            if (!um.hasPermission(d)) throw new Exception("Sem permissão para usar o cabo. Toque em Ler o rádio de novo e aceite.");
        }
        UsbDeviceConnection con = um.openDevice(d);
        if (con == null) throw new Exception("Não consegui abrir o cabo. Tire e ponha de novo.");
        porta = driver.getPorts().get(0);
        porta.open(con);
        porta.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);
        porta.setDTR(true);
        porta.setRTS(true);
    }

    private final byte[] sobra = new byte[4096];
    private int quantaSobra = 0;

    private byte[] ler(int n, int ms) throws IOException {
        if (porta == null) throw new IOException("O cabo não está aberto.");
        long fim = System.currentTimeMillis() + ms;
        byte[] bloco = new byte[1024];
        while (quantaSobra < n && System.currentTimeMillis() < fim) {
            int lidos = porta.read(bloco, 100);
            int cabe = Math.min(lidos, sobra.length - quantaSobra);
            System.arraycopy(bloco, 0, sobra, quantaSobra, cabe);
            quantaSobra += cabe;
        }
        int k = Math.min(n, quantaSobra);
        byte[] r = new byte[k];
        System.arraycopy(sobra, 0, r, 0, k);
        System.arraycopy(sobra, k, sobra, 0, quantaSobra - k);
        quantaSobra -= k;
        return r;
    }

    private String fazer(String acao, JSONObject a) throws Exception {
        switch (acao) {
            case "abrir": quantaSobra = 0; abrirPorta(a.getInt("baud")); return "";
            case "escrever":
                if (porta == null) throw new IOException("O cabo não está aberto.");
                porta.write(Base64.decode(a.getString("d"), Base64.DEFAULT), 2000);
                return "";
            case "ler": return Base64.encodeToString(ler(a.getInt("n"), a.getInt("ms")), Base64.NO_WRAP);
            case "limpar": quantaSobra = 0; ler(1, 50); quantaSobra = 0; return "";
            case "fechar": fecharPorta(); return "";
            default: throw new Exception("Pedido desconhecido: " + acao);
        }
    }

    /** Backup vai para Downloads; a página avisa o nome. */
    private void salvarArquivo(String nome, String conteudo) throws Exception {
        byte[] b = conteudo.getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, nome);
            v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("sem acesso a Downloads");
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(b); }
        } else {
            try (OutputStream o = new FileOutputStream(new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), nome))) { o.write(b); }
        }
    }

    class Ponte {
        @JavascriptInterface
        public void pedir(String id, String acao, String args) {
            // a tela fica acesa enquanto conversa com o rádio
            if (acao.equals("abrir")) h.post(() -> getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            if (acao.equals("fechar")) h.post(() -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            cabo.execute(() -> {
                String js;
                try {
                    js = "caboVolta(" + JSONObject.quote(id) + ",true," + JSONObject.quote(fazer(acao, new JSONObject(args))) + ")";
                } catch (Exception e) {
                    String m = e.getMessage() == null ? e.toString() : e.getMessage();
                    js = "caboVolta(" + JSONObject.quote(id) + ",false," + JSONObject.quote(m) + ")";
                }
                String pronto = js;
                h.post(() -> web.evaluateJavascript(pronto, null));
            });
        }

        @JavascriptInterface
        public boolean salvar(String nome, String conteudo) {
            try { salvarArquivo(nome.replaceAll("[^A-Za-z0-9._-]", "-"), conteudo); return true; }
            catch (Exception e) { return false; }
        }

        @JavascriptInterface
        public void atualizar() { atualizador.baixar(); }

        @JavascriptInterface
        public void tema(String t) {
            h.post(() -> {
                boolean claro = "claro".equals(t);
                int fundo = claro ? Color.rgb(244, 241, 234) : "contraste".equals(t) ? Color.BLACK : Color.rgb(16, 20, 24);
                web.setBackgroundColor(fundo);
                getWindow().getDecorView().setBackgroundColor(fundo);
                if (Build.VERSION.SDK_INT >= 30) {
                    int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    WindowInsetsController c = getWindow().getInsetsController();
                    if (c != null) c.setSystemBarsAppearance(claro ? m : 0, m);
                }
                if (Build.VERSION.SDK_INT < 35) {
                    getWindow().setStatusBarColor(fundo);
                    getWindow().setNavigationBarColor(fundo);
                }
            });
        }
    }
}
