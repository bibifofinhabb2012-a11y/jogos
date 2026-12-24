package br.tarotacessivel.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.graphics.Color;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.ComponentActivity;
import androidx.camera.view.PreviewView;
import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Tela única: a interface roda numa WebView servida em https://tarot.local/ (pasta web/).
 * As fotos dos baralhos feitos no app ficam em files/baralhos/ e são servidas em https://tarot.local/meus/.
 */
public class MainActivity extends ComponentActivity {
    static final int FOTO_CAMERA = 1, FOTOS_GALERIA = 2, ABRIR_BARALHO = 3, ESCOLHER_ARTE = 4, ESCOLHER_SOM = 5, RESTAURAR = 6, ABRIR_PDF = 7, ABRIR_DIARIO = 8, ESCOLHER_DA_PAGINA = 9, PEDIDO_CAMERA = 20, PEDIDO_OUTRA = 21;
    private android.webkit.ValueCallback<Uri[]> escolhaDaPagina;
    static final String AUTORIDADE = "br.tarotacessivel.app.arquivos";

    WebView web;
    /** Imagem da câmera por baixo da página, só no fotografar com a câmera na tela. */
    PreviewView previa;
    FrameLayout raiz;
    RodaAcoes roda;
    Sacudir sacudir;
    final Voz voz = new Voz(this);
    Baralhos baralhos;
    Sozinha sozinha;
    Perfis perfis;
    Atualizar atualizar;
    Copia copia;
    Cofre cofre;
    Remoto remoto;
    /** Chamada de som ou vídeo com o consulente em andamento: a página não pausa com o app escondido. */
    volatile boolean emChamada = false;
    private Runnable depoisDaPermissao, semPermissao;
    private String permissaoPedida = "";

    /** Para onde vai a próxima foto (guardado também no estado, caso o Android feche o app enquanto a câmera está aberta). */
    String fotoBaralho = "", fotoCarta = "", fotosLista = "[]";
    /** Respostas que chegaram antes da página carregar. */
    final List<String> pendentes = new ArrayList<>();
    boolean paginaPronta = false;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        if (estado != null) {
            fotoBaralho = estado.getString("fotoBaralho", "");
            fotoCarta = estado.getString("fotoCarta", "");
            fotosLista = estado.getString("fotosLista", "[]");
        }
        perfis = new Perfis(this);
        if (estado != null) {
            perfis.escolhaPerfil = estado.getString("escolhaPerfil", "");
            perfis.escolhaNome = estado.getString("escolhaNome", "");
        }
        sacudir = new Sacudir(this);
        baralhos = new Baralhos(this);
        sozinha = new Sozinha(this);
        atualizar = new Atualizar(this);
        copia = new Copia(this);
        cofre = new Cofre(this);
        remoto = new Remoto(this);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        float escala = getResources().getConfiguration().fontScale;
        if (ws.getTextZoom() == 100 && Math.abs(escala - 1f) > 0.01f) ws.setTextZoom(Math.round(escala * 100));
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!"tarot.local".equals(u.getHost())) return null;
                String caminho = u.getPath();
                if (caminho == null || caminho.equals("/") || caminho.isEmpty()) caminho = "/index.html";
                try {
                    InputStream in;
                    if (caminho.equals("/solo/foto.jpg")) {
                        in = new FileInputStream(sozinha.arquivo());
                    } else if (caminho.startsWith("/perfil/")) {
                        File f = perfis.arquivo(caminho.substring(8));
                        if (f == null || !f.exists()) throw new Exception("sem arquivo");
                        in = new FileInputStream(f);
                    } else if (caminho.startsWith("/meus/")) {
                        File f = baralhos.arquivo(caminho.substring(6));
                        if (f == null || !f.exists()) throw new Exception("sem arquivo");
                        in = new FileInputStream(f);
                    } else {
                        in = getAssets().open(caminho.substring(1));
                    }
                    WebResourceResponse r = new WebResourceResponse(tipo(caminho), "utf-8", in);
                    java.util.Map<String, String> cab = new java.util.HashMap<>();
                    cab.put("Cache-Control", "no-cache");
                    r.setResponseHeaders(cab);
                    return r;
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("tarot.local".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sem navegador */ }
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                paginaPronta = true;
                for (String p : pendentes) web.evaluateJavascript(p, null);
                pendentes.clear();
            }
        });
        // microfone e câmera para a chamada com o consulente (WebRTC na página): pede ao Android e libera para a página
        web.setWebChromeClient(new WebChromeClient() {
            // <input type="file"> da página (hoje: o zip do I Ching-VOX)
            @Override
            @SuppressWarnings("deprecation")
            public boolean onShowFileChooser(WebView w, android.webkit.ValueCallback<Uri[]> resposta, FileChooserParams p) {
                if (escolhaDaPagina != null) escolhaDaPagina.onReceiveValue(null);
                escolhaDaPagina = resposta;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, ESCOLHER_DA_PAGINA); }
                catch (Exception e) { escolhaDaPagina = null; return false; }
                return true;
            }
            @Override
            public void onPermissionRequest(PermissionRequest p) {
                runOnUiThread(() -> {
                    if (p.getOrigin() == null || !"tarot.local".equals(p.getOrigin().getHost())) { p.deny(); return; }
                    List<String> quer = new ArrayList<>();
                    for (String r : p.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) || PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) quer.add(r);
                    if (quer.isEmpty()) { p.deny(); return; }
                    boolean video = quer.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE);
                    Runnable liberar = () -> p.grant(quer.toArray(new String[0]));
                    comPermissao(Manifest.permission.RECORD_AUDIO, () -> {
                        if (video) comPermissao(Manifest.permission.CAMERA, liberar, p::deny);
                        else liberar.run();
                    }, p::deny);
                });
            }
        });
        web.addJavascriptInterface(new Ponte(this), "Android");
        FrameLayout raiz = new FrameLayout(this);
        previa = new PreviewView(this);
        previa.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previa.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previa.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        previa.setVisibility(View.GONE);
        raiz.setBackgroundColor(Color.BLACK);
        raiz.addView(previa, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.TOP));
        raiz.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(raiz);
        this.raiz = raiz;
        roda = new RodaAcoes(this, raiz);
        // Android 15 ou mais novo desenha atrás da barra de status e da de gestos (o Poco X7 Pro tem o furo da câmera
        // no topo): a página e a câmera ficam na área livre, e as faixas ficam com a cor do tema (barras()).
        // Antes do 15 (Moto G84, Android 14) o próprio Android já faz isso.
        if (Build.VERSION.SDK_INT >= 35) {
            raiz.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
        ouvirLeitor();
        web.loadUrl("https://tarot.local/index.html");
        receber(getIntent());
    }

    /** Cor das faixas de cima e de baixo (a do fundo do tema) e ícones das barras escuros quando o fundo é claro. */
    void barras(String cor) {
        runOnUiThread(() -> {
            try {
                int c = Color.parseColor(cor);
                if (raiz != null) raiz.setBackgroundColor(c);
                double luz = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                boolean claro = luz > 0.6;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.view.WindowInsetsController w = getWindow().getInsetsController();
                    int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    if (w != null) w.setSystemBarsAppearance(claro ? m : 0, m);
                } else {
                    getWindow().setStatusBarColor(c);
                    View d = getWindow().getDecorView();
                    int f = d.getSystemUiVisibility();
                    d.setSystemUiVisibility(claro ? (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR));
                }
            } catch (Exception e) { /* cor ruim */ }
        });
    }

    /** Mostra a câmera por baixo da página (a página fica transparente onde quiser mostrar a imagem). */
    void mostrarPrevia(boolean sim) {
        runOnUiThread(() -> {
            previa.setVisibility(sim ? View.VISIBLE : View.GONE);
            web.setBackgroundColor(sim ? Color.TRANSPARENT : Color.WHITE);
        });
    }

    /** Põe a imagem da câmera no lugar do visor da página (topo e altura em fração da altura da página). */
    void posicionarPrevia(float topo, float altura) {
        runOnUiThread(() -> {
            int h = web.getHeight();
            if (h <= 0) return;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) previa.getLayoutParams();
            lp.gravity = Gravity.TOP;
            lp.topMargin = Math.round(topo * h);
            lp.height = Math.max(1, Math.round(altura * h));
            previa.setLayoutParams(lp);
        });
    }

    static String tipo(String c) {
        c = c.toLowerCase();
        if (c.endsWith(".html")) return "text/html";
        if (c.endsWith(".js")) return "application/javascript";
        if (c.endsWith(".css")) return "text/css";
        if (c.endsWith(".jpg") || c.endsWith(".jpeg")) return "image/jpeg";
        if (c.endsWith(".png")) return "image/png";
        if (c.endsWith(".json")) return "application/json";
        if (c.endsWith(".svg")) return "image/svg+xml";
        if (c.endsWith(".webp")) return "image/webp";
        if (c.endsWith(".gif")) return "image/gif";
        if (c.endsWith(".mp3")) return "audio/mpeg";
        if (c.endsWith(".m4a") || c.endsWith(".aac")) return "audio/mp4";
        if (c.endsWith(".ogg") || c.endsWith(".opus")) return "audio/ogg";
        if (c.endsWith(".wav")) return "audio/wav";
        if (c.endsWith(".flac")) return "audio/flac";
        if (c.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    @Override
    protected void onSaveInstanceState(Bundle s) {
        super.onSaveInstanceState(s);
        s.putString("fotoBaralho", fotoBaralho);
        s.putString("fotoCarta", fotoCarta);
        s.putString("fotosLista", fotosLista);
        s.putString("escolhaPerfil", perfis.escolhaPerfil);
        s.putString("escolhaNome", perfis.escolhaNome);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        receber(i);
    }

    /** Baralho em .zip mandado por outro app (WhatsApp, arquivos). */
    private void receber(Intent i) {
        if (i == null) return;
        Uri u = null;
        if (Intent.ACTION_SEND.equals(i.getAction())) u = i.getParcelableExtra(Intent.EXTRA_STREAM);
        else if (Intent.ACTION_VIEW.equals(i.getAction())) u = i.getData();
        if (u != null) baralhos.importar(u);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sacudir.pausar();
        // escondido, a página não precisa desenhar animações
        if (web != null && !emChamada) web.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        perfis.gravarParar();
        // tela apagada ou app escondido: solta a câmera; a página reabre quando voltar
        sozinha.fechar();
        js("window.telaApagou && window.telaApagou()");
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        js("window.telaVoltou && window.telaVoltou()");
    }

    // ---------- Permissão da câmera ----------

    boolean temCamera() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    /** Roda depois de ter a permissão; sem ela, avisa a página. */
    void comCamera(Runnable r) {
        runOnUiThread(() -> {
            if (temCamera()) { r.run(); return; }
            depoisDaPermissao = r;
            requestPermissions(new String[]{Manifest.permission.CAMERA}, PEDIDO_CAMERA);
        });
    }

    /** Outra permissão (microfone): roda r se tiver ou quando der; senão, nao. */
    void comPermissao(String permissao, Runnable r, Runnable nao) {
        runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(permissao) == PackageManager.PERMISSION_GRANTED) { r.run(); return; }
            depoisDaPermissao = r; semPermissao = nao; permissaoPedida = permissao;
            requestPermissions(new String[]{permissao}, PEDIDO_OUTRA);
        });
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] resultados) {
        super.onRequestPermissionsResult(pedido, permissoes, resultados);
        if (pedido == PEDIDO_OUTRA) {
            Runnable r = depoisDaPermissao, n = semPermissao;
            depoisDaPermissao = null; semPermissao = null;
            boolean ok = Build.VERSION.SDK_INT < 23 || checkSelfPermission(permissaoPedida) == PackageManager.PERMISSION_GRANTED;
            if (ok && r != null) r.run(); else if (n != null) n.run();
            return;
        }
        if (pedido != PEDIDO_CAMERA) return;
        Runnable r = depoisDaPermissao;
        depoisDaPermissao = null;
        if (temCamera() && r != null) r.run();
        else js("window.semPermissaoCamera && window.semPermissaoCamera()");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        sacudir.retomar();
    }

    // ---------- Fotos das cartas ----------

    File arquivoCamera() {
        File pasta = new File(getCacheDir(), "camera");
        if (!pasta.exists()) pasta.mkdirs();
        return new File(pasta, "foto.jpg");
    }

    void fotografar(String baralho, String carta) {
        comCamera(() -> {
            fotoBaralho = baralho;
            fotoCarta = carta;
            File f = arquivoCamera();
            if (f.exists()) f.delete();
            Uri u = FileProvider.getUriForFile(this, AUTORIDADE, f);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, u)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("foto", u));
            try { startActivityForResult(i, FOTO_CAMERA); }
            catch (Exception e) { js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",'',\"Não achei o app de câmera.\")"); }
        });
    }

    /** lista: JSON com as cartas (em ordem) que vão receber as fotos escolhidas. */
    void escolherFotos(String baralho, String lista) {
        runOnUiThread(() -> {
            fotoBaralho = baralho;
            fotosLista = lista;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, FOTOS_GALERIA); }
            catch (Exception e) { js("window.fotosImportadas && window.fotosImportadas('[]',\"Não achei a galeria.\")"); }
        });
    }

    /** Escolher o .zip da cópia de segurança para restaurar. */
    void escolherCopia() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
            try { startActivityForResult(i, RESTAURAR); }
            catch (Exception e) { js("window.copiaRestaurada && window.copiaRestaurada(false,\"Não achei onde escolher o arquivo.\")"); }
        });
    }

    /** Escolher o .json da cópia do diário para importar. Resposta: window.diarioEscolhido(ok, erro). */
    void escolherDiario() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
            try { startActivityForResult(i, ABRIR_DIARIO); }
            catch (Exception e) { js("window.diarioEscolhido && window.diarioEscolhido(false,\"Não achei onde escolher o arquivo.\")"); }
        });
    }

    /** Baralho em PDF: escolher o arquivo; o PdfBaralho lê e acha as cartas. */
    final PdfBaralho pdfBaralho = new PdfBaralho(this);
    void escolherPdf() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf");
            try { startActivityForResult(i, ABRIR_PDF); }
            catch (Exception e) { js("window.pdfBaralhoLido && window.pdfBaralhoLido('',\"Não achei onde escolher o arquivo.\")"); }
        });
    }

    void abrirBaralho() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
            try { startActivityForResult(i, ABRIR_BARALHO); }
            catch (Exception e) { js("window.baralhoImportado && window.baralhoImportado('',\"Não achei onde escolher o arquivo.\")"); }
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido == ESCOLHER_DA_PAGINA) {
            if (escolhaDaPagina != null) escolhaDaPagina.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, dados));
            escolhaDaPagina = null;
        } else if (pedido == FOTO_CAMERA) {
            File f = arquivoCamera();
            if (resultado == RESULT_OK && f.exists() && f.length() > 0) {
                Fotos.daCamera(this, fotoBaralho, fotoCarta, f);
            } else {
                js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(fotoBaralho) + "," + JSONObject.quote(fotoCarta) + ",'','cancelada')");
            }
        } else if (pedido == FOTOS_GALERIA) {
            List<Uri> uris = new ArrayList<>();
            if (resultado == RESULT_OK && dados != null) {
                ClipData cd = dados.getClipData();
                if (cd != null) for (int k = 0; k < cd.getItemCount(); k++) uris.add(cd.getItemAt(k).getUri());
                else if (dados.getData() != null) uris.add(dados.getData());
            }
            Fotos.daGaleria(this, fotoBaralho, fotosLista, uris);
        } else if (pedido == ESCOLHER_ARTE) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) perfis.imagemChegou(dados.getData());
            else js("window.arteEscolhida && window.arteEscolhida(" + JSONObject.quote(perfis.escolhaNome) + ",'','cancelado')");
        } else if (pedido == ESCOLHER_SOM) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) perfis.somChegou(dados.getData());
            else js("window.somEscolhido && window.somEscolhido('','','cancelado'," + JSONObject.quote(perfis.escolhaNome) + ")");
        } else if (pedido == RESTAURAR) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) copia.restaurar(dados.getData());
            else js("window.copiaRestaurada && window.copiaRestaurada(false,'cancelado')");
        } else if (pedido == ABRIR_DIARIO) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) copia.diarioLer(dados.getData());
            else js("window.diarioEscolhido && window.diarioEscolhido(false,'cancelado')");
        } else if (pedido == ABRIR_PDF) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) pdfBaralho.chegou(dados.getData());
            else js("window.pdfBaralhoLido && window.pdfBaralhoLido('','cancelado')");
        } else if (pedido == ABRIR_BARALHO) {
            if (resultado == RESULT_OK && dados != null && dados.getData() != null) baralhos.importar(dados.getData());
            else js("window.baralhoImportado && window.baralhoImportado('','cancelado')");
        }
    }

    // ---------- Chamada com o consulente ----------

    private final Handler maos = new Handler(Looper.getMainLooper());
    /**
     * Ao abrir o microfone, a WebView põe o Android em "modo de comunicação", que manda o som para o
     * auricular (baixinho, no ouvido). Durante a chamada, o som fica como mídia: alto-falante ou fone.
     */
    private final Runnable guardaSom = new Runnable() {
        @Override public void run() {
            if (!emChamada) return;
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am.getMode() != AudioManager.MODE_NORMAL) am.setMode(AudioManager.MODE_NORMAL);
                if (Build.VERSION.SDK_INT >= 31) {
                    AudioDeviceInfo d = am.getCommunicationDevice();
                    if (d != null && d.getType() == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) am.clearCommunicationDevice();
                }
            } catch (Exception e) { /* tenta de novo */ }
            maos.postDelayed(this, 1500);
        }
    };

    void chamada(boolean sim) {
        boolean antes = emChamada;
        emChamada = sim;
        maos.removeCallbacks(guardaSom);
        if (sim) maos.postDelayed(guardaSom, 700);
        // aviso fixo enquanto a chamada dura: o sistema não fecha o app com a tela apagada
        if (sim && !antes) ChamadaServico.ligar(this);
        else if (!sim && antes) ChamadaServico.desligar(this);
    }

    @Override
    protected void onDestroy() {
        if (emChamada) ChamadaServico.desligar(this);
        if (remoto != null) remoto.desligar();
        voz.fechar();
        if (acessibilidade != null && ouvinteLeitor != null) acessibilidade.removeTouchExplorationStateChangeListener(ouvinteLeitor);
        super.onDestroy();
    }

    // ---------- Leitor de tela e economia de bateria (versão 1.16) ----------

    private android.view.accessibility.AccessibilityManager acessibilidade;
    private android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener ouvinteLeitor;

    /** TalkBack (ou outro leitor que explora pelo toque) ligado agora. */
    boolean leitorLigado() {
        try {
            if (acessibilidade == null) acessibilidade = (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            return acessibilidade != null && acessibilidade.isTouchExplorationEnabled();
        } catch (Exception e) { return true; }
    }

    private void ouvirLeitor() {
        try {
            if (acessibilidade == null) acessibilidade = (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            ouvinteLeitor = (ligado) -> js("window.leitorMudou && window.leitorMudou(" + ligado + ")");
            acessibilidade.addTouchExplorationStateChangeListener(ouvinteLeitor);
        } catch (Exception e) { }
    }

    /**
     * Economia: pede ao Android a tela a 60 quadros por segundo em vez de 120 (o Poco X7 Pro e outros têm 120).
     * O app não precisa de mais que 60, e a tela a 120 gasta mais e esquenta. Sem economia, o Android decide.
     */
    void telaEconomica(boolean sim) {
        runOnUiThread(() -> {
            try {
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                android.view.Display d = getWindowManager().getDefaultDisplay();
                int escolhido = 0;
                if (sim) {
                    android.view.Display.Mode atual = d.getMode();
                    float melhor = Float.MAX_VALUE;
                    for (android.view.Display.Mode m : d.getSupportedModes()) {
                        if (m.getPhysicalWidth() != atual.getPhysicalWidth() || m.getPhysicalHeight() != atual.getPhysicalHeight()) continue;
                        float dif = Math.abs(m.getRefreshRate() - 60f);
                        if (m.getRefreshRate() >= 58f && dif < melhor) { melhor = dif; escolhido = m.getModeId(); }
                    }
                }
                lp.preferredDisplayModeId = escolhido;
                lp.preferredRefreshRate = sim && escolhido != 0 ? 60f : 0f;
                // Android 14 ou mais novo: teto de 60, mesmo se o sistema quiser subir (o HyperOS sobe ao tocar na tela)
                if (Build.VERSION.SDK_INT >= 34) {
                    // por reflexão: o campo não está no SDK público de todas as versões (a compilação falhava sem isso)
                    try { android.view.WindowManager.LayoutParams.class.getField("preferredMaxDisplayRefreshRate").setFloat(lp, sim ? 60f : 0f); } catch (Throwable t) { }
                }
                getWindow().setAttributes(lp);
            } catch (Exception e) { }
        });
    }

    // ---------- Teclas de volume na mesa (1.28) ----------
    // Com a opção ligada nos Ajustes da mesa, a página pede (Ponte.teclasVolume) e, enquanto está na mesa,
    // volume para cima e para baixo viram ações do Ânima em vez de mudar o volume.
    volatile boolean teclasVolume = false;

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        int k = e.getKeyCode();
        if (teclasVolume && (k == android.view.KeyEvent.KEYCODE_VOLUME_UP || k == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                js("window.teclaVolume && window.teclaVolume('" + (k == android.view.KeyEvent.KEYCODE_VOLUME_UP ? "cima" : "baixo") + "')");
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---------- Utilidades ----------

    void js(String codigo) {
        runOnUiThread(() -> {
            if (web == null) return;
            if (paginaPronta) web.evaluateJavascript(codigo, null);
            else pendentes.add(codigo);
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.voltarAndroid ? String(window.voltarAndroid()) : 'false'", v -> {
            if (!"\"true\"".equals(v)) moveTaskToBack(true);
        });
    }
}
