package br.cenafalada.app;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.ComponentActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;

/**
 * Tela única: a interface roda numa WebView servida em https://cena.local/ (pasta web/).
 * Câmera, tocador, descrição de imagens e exportação ficam no Java (Gravador, Tocador, Quadros, Exportador).
 */
public class MainActivity extends ComponentActivity {
    static final int PEDIDO_PERMISSOES = 1, PEDIDO_GALERIA = 2, ESCOLHER_VIDEOS = 10, ESCOLHER_MUSICA = 11, ESCOLHER_FUNDO = 12, ESCOLHER_FOTO = 13, ESCOLHER_MONTAGEM = 14, ESCOLHER_SLIDES = 15, ESCOLHER_SOM_DO_VIDEO = 16, ESCOLHER_AUDIO = 17;

    WebView web;
    Gravador gravador;
    Webcam webcam;
    /** A mesma ponte da página: o Cena Falada do computador chama os métodos da câmera por ela (Webcam, modo estúdio). */
    Ponte ponte;
    Audio audio;
    EstudioAudio estudio;
    AoVivo aoVivo;
    Comentarios comentarios;
    Voz voz;
    Tocador tocador;
    Exportador exportador;
    Palco palco;
    Atualizar atualizar;
    private String videoRecebido = "";

    /** A tela do cursor (TelaCursorNativo) manda as ações do clipe pra página por aqui. */
    static MainActivity atual;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        atual = this;
        vigiarFone();
        gravador = new Gravador(this);
        webcam = new Webcam(this);
        audio = new Audio(this);
        estudio = new EstudioAudio(this);
        aoVivo = new AoVivo(this);
        comentarios = new Comentarios(this);
        voz = new Voz(this);
        tocador = new Tocador(this);
        exportador = new Exportador(this);
        atualizar = new Atualizar(this);
        receber(getIntent());

        palco = new Palco(this);
        web = new WebView(this);
        // a página fica por cima do quadro de imagem; ela mesma pinta o fundo quando não há imagem
        web.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        WebSettings ws = web.getSettings();
        // letra do tamanho escolhido nas configurações do Android (se a WebView já não fizer sozinha)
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
                if (!"cena.local".equals(u.getHost())) return null;
                String caminho = u.getPath();
                if (caminho == null || caminho.equals("/") || caminho.isEmpty()) caminho = "/index.html";
                try {
                    InputStream in = getAssets().open(caminho.substring(1));
                    String tipo = caminho.endsWith(".html") ? "text/html" : caminho.endsWith(".js") ? "application/javascript"
                            : caminho.endsWith(".css") ? "text/css" : "application/octet-stream";
                    return new WebResourceResponse(tipo, "utf-8", in);
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("cena.local".equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sem navegador */ }
                return true;
            }
        });
        ponte = new Ponte(this);
        web.addJavascriptInterface(ponte, "Android");
        palco.raiz.addView(web, new android.widget.FrameLayout.LayoutParams(-1, -1));
        pecas = new PecasVisuais(this, palco.raiz, web);
        roda = new RodaAcoes(this, palco.raiz);
        setContentView(palco.raiz);
        // Android 15 desenha atrás da barra de status e da barra de gestos (o Poco X7 Pro tem o furo da câmera no topo):
        // a página e o quadro de imagem ficam dentro da área livre; a faixa de cima e a de baixo ficam com a cor do tema
        // Só no Android 15 ou mais novo: antes dele o próprio Android já deixa o app fora das barras (Moto G84, Android 14).
        if (Build.VERSION.SDK_INT >= 35) {
            palco.raiz.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
        web.loadUrl("https://cena.local/index.html");
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        receber(i);
        if (!videoRecebido.isEmpty()) js("window.videoRecebido && window.videoRecebido(" + JSONObject.quote(pegarVideoRecebido()) + ")");
    }

    /** Vídeo mandado por outro app ("Compartilhar com Linear Video"). */
    private void receber(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (u == null) return;
        try {
            JSONObject o = Midia.info(this, u);
            o.put("uri", u.toString()).put("nome", Midia.nome(this, u));
            videoRecebido = new JSONArray().put(o).toString();
        } catch (Exception e) { videoRecebido = ""; }
    }

    String pegarVideoRecebido() { String v = videoRecebido; videoRecebido = ""; return v; }

    // ---------- Permissões ----------

    boolean temPermissoes() {
        return Build.VERSION.SDK_INT < 23 || (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
    }

    void pedirPermissoes() {
        runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, PEDIDO_PERMISSOES));
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] resultados) {
        super.onRequestPermissionsResult(pedido, permissoes, resultados);
        if (pedido == PEDIDO_PERMISSOES) js("window.permissoesRespondidas && window.permissoesRespondidas(" + temPermissoes() + ")");
        if (pedido == PEDIDO_GALERIA) Galeria.listar(this, galeriaLimite, true);
    }

    // ---------- Galeria (lista de fotos para o seletor com descrição) ----------

    private int galeriaLimite = 300;

    String[] permissoesGaleria() {
        if (Build.VERSION.SDK_INT >= 34) return new String[]{Manifest.permission.READ_MEDIA_IMAGES, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"};
        if (Build.VERSION.SDK_INT >= 33) return new String[]{Manifest.permission.READ_MEDIA_IMAGES};
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    /** Alguma permissão de fotos vale (no Android 14 em diante, "só as escolhidas" também conta). */
    boolean temGaleria() {
        if (Build.VERSION.SDK_INT < 23) return true;
        for (String p : permissoesGaleria()) if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }

    /** Lista as fotos mais recentes; pede a permissão antes se faltar. Resposta: window.galeriaListada(json, erro). */
    void listarGaleria(int limite) {
        galeriaLimite = limite;
        if (temGaleria()) { Galeria.listar(this, limite, false); return; }
        runOnUiThread(() -> requestPermissions(permissoesGaleria(), PEDIDO_GALERIA));
    }

    // ---------- Escolher arquivos ----------

    /** tipo: "video" (vários), "musica" ou "fundo" (uma foto ou um vídeo). */
    void escolher(String tipo) {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            int pedido;
            if ("video".equals(tipo)) { i.setType("video/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); pedido = ESCOLHER_VIDEOS; }
            else if ("foto".equals(tipo)) { i.setType("image/*"); pedido = ESCOLHER_FOTO; }
            else if ("montagem".equals(tipo)) { i.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); pedido = ESCOLHER_MONTAGEM; }
            else if ("slides".equals(tipo)) { i.setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); pedido = ESCOLHER_SLIDES; }
            else if ("somDoVideo".equals(tipo)) { i.setType("video/*"); pedido = ESCOLHER_SOM_DO_VIDEO; }
            else if ("audio".equals(tipo)) { i.setType("audio/*"); pedido = ESCOLHER_AUDIO; }
            else if ("fundo".equals(tipo)) { i.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"}); pedido = ESCOLHER_FUNDO; }
            else { i.setType("audio/*"); pedido = ESCOLHER_MUSICA; }
            try { startActivityForResult(i, pedido); }
            catch (Exception e) { js("window.arquivosEscolhidos && window.arquivosEscolhidos(" + JSONObject.quote(tipo) + ",'[]')"); }
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != ESCOLHER_VIDEOS && pedido != ESCOLHER_MUSICA && pedido != ESCOLHER_FUNDO && pedido != ESCOLHER_FOTO && pedido != ESCOLHER_MONTAGEM
                && pedido != ESCOLHER_SLIDES && pedido != ESCOLHER_SOM_DO_VIDEO && pedido != ESCOLHER_AUDIO) return;
        String tipo = pedido == ESCOLHER_VIDEOS ? "video" : pedido == ESCOLHER_MONTAGEM ? "montagem" : pedido == ESCOLHER_FUNDO ? "fundo" : pedido == ESCOLHER_FOTO ? "foto"
                : pedido == ESCOLHER_SLIDES ? "slides" : pedido == ESCOLHER_SOM_DO_VIDEO ? "somDoVideo" : pedido == ESCOLHER_AUDIO ? "audio" : "musica";
        JSONArray lista = new JSONArray();
        if (resultado == RESULT_OK && dados != null) {
            java.util.List<Uri> uris = new java.util.ArrayList<>();
            ClipData cd = dados.getClipData();
            if (cd != null) for (int k = 0; k < cd.getItemCount(); k++) uris.add(cd.getItemAt(k).getUri());
            else if (dados.getData() != null) uris.add(dados.getData());
            for (Uri u : uris) {
                try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* só desta vez */ }
                try {
                    String mime = getContentResolver().getType(u);
                    JSONObject o;
                    if (mime != null && mime.startsWith("image/")) {
                        android.graphics.BitmapFactory.Options op = new android.graphics.BitmapFactory.Options();
                        op.inJustDecodeBounds = true;
                        try (InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, op); }
                        o = new JSONObject().put("imagem", true).put("largura", op.outWidth).put("altura", op.outHeight);
                    } else o = Midia.info(this, u);
                    o.put("uri", u.toString()).put("nome", Midia.nome(this, u));
                    lista.put(o);
                } catch (Exception e) { /* arquivo ilegível */ }
            }
        }
        js("window.arquivosEscolhidos && window.arquivosEscolhidos(" + JSONObject.quote(tipo) + "," + JSONObject.quote(lista.toString()) + ")");
    }

    // ---------- Utilidades ----------

    void js(String codigo) {
        // modo estúdio: os avisos da câmera vão para o computador, não para a página do celular
        if (webcam != null && webcam.encaminhar(codigo)) return;
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(codigo, null); });
    }

    /** Fone com fio, Bluetooth ou USB ligado agora. */
    boolean temFone() {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return false;
        for (android.media.AudioDeviceInfo d : am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case android.media.AudioDeviceInfo.TYPE_USB_HEADSET:
                case android.media.AudioDeviceInfo.TYPE_BLE_HEADSET:
                case android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER:
                    return true;
                default: break;
            }
        }
        return false;
    }

    private void vigiarFone() {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        am.registerAudioDeviceCallback(new android.media.AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] d) { js("window.foneMudou && window.foneMudou(" + temFone() + ")"); }
            @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] d) { js("window.foneMudou && window.foneMudou(" + temFone() + ")"); }
        }, null);
    }

    void luzDaTela(boolean ligada) {
        runOnUiThread(() -> {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = ligada ? 1f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        });
    }

    /** Tela quase apagada (a imagem continua indo para o computador): economiza bateria na webcam. */
    void escurecer(boolean sim) {
        runOnUiThread(() -> {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = sim ? 0.01f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            getWindow().setAttributes(lp);
        });
    }

    void manterTela(boolean ligada) {
        runOnUiThread(() -> {
            if (ligada) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    /** Letra do Android mudou com o app aberto. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (web != null) web.getSettings().setTextZoom(Math.round(c.fontScale * 100));
        js("window.telaGirou && window.telaGirou()");
    }

    /** Ícones da barra de status e de gestos escuros (tema claro) ou claros (temas escuros). */
    void barrasClaras(boolean fundoClaro) {
        runOnUiThread(() -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.view.WindowInsetsController c = getWindow().getInsetsController();
                    if (c == null) return;
                    int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(fundoClaro ? m : 0, m);
                } else {
                    android.view.View d = getWindow().getDecorView();
                    int f = d.getSystemUiVisibility();
                    f = fundoClaro ? (f | android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                    d.setSystemUiVisibility(f);
                }
            } catch (Exception e) { /* nada */ }
        });
    }

    /**
     * Economia de bateria (2.8): a tela do Poco X7 Pro vai a 120 Hz; pede 60 Hz com a mesma resolução.
     * A gravação não muda: a taxa da tela não é a do vídeo. No Android 14+ também o teto (o HyperOS sobe ao tocar).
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
                if (Build.VERSION.SDK_INT >= 34) {
                    // por reflexão: o campo não está no SDK público (a 1.17 do Ânima não compilou sem isso)
                    try { android.view.WindowManager.LayoutParams.class.getField("preferredMaxDisplayRefreshRate").setFloat(lp, sim ? 60f : 0f); } catch (Throwable t) { }
                }
                getWindow().setAttributes(lp);
            } catch (Exception e) { /* nada */ }
        });
    }

    /** TalkBack (ou outro leitor de tela que explora pelo toque) ligado agora. */
    boolean leitorDeTela() {
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
    }

    @Override
    protected void onPause() {
        super.onPause();
        tocador.pausar();
        js("window.aoSair && window.aoSair()");
    }

    /** Tela bloqueada ou app escondido: fora da live, a câmera desliga (a página guarda o clipe, se gravava). */
    @Override
    protected void onStop() {
        super.onStop();
        if (!aoVivo.ativo()) {
            js("window.telaApagou && window.telaApagou()");
            gravador.fecharPorBloqueio(); // a câmera desliga aqui, mesmo que a página não responda
        }
        // com o app escondido o Android corta o microfone: a gravação de voz termina e fica guardada
        if (audio.gravandoVoz()) audio.parar(true);
        audio.pausarTocar();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        js("window.telaVoltou && window.telaVoltou()");
    }

    @Override
    protected void onDestroy() {
        gravador.fechar();
        webcam.desligar();
        audio.fechar();
        tocador.fechar();
        aoVivo.parar();
        comentarios.parar();
        voz.soltar();
        ServicoLive.desligar(this);
        if (atual == this) atual = null;
        super.onDestroy();
    }

    // ---------- Controle Bluetooth (disparador de câmera) ----------

    /** Teclas que a página quer receber agora (vazio = nenhuma; o celular trata como sempre). */
    private volatile java.util.Set<Integer> teclasControle = new java.util.HashSet<>();
    private volatile boolean aprendendo;
    private long ultimaTecla;

    void capturarControle(String lista) {
        java.util.Set<Integer> t = new java.util.HashSet<>();
        for (String p : lista.split(",")) { try { if (!p.trim().isEmpty()) t.add(Integer.parseInt(p.trim())); } catch (Exception e) { /* ignora */ } }
        teclasControle = t;
    }

    void aprenderBotao(boolean sim) { aprendendo = sim; }

    RodaAcoes roda;
    /** Prévia e linha do tempo do projeto como peças do TalkBack. */
    PecasVisuais pecas;
    /** Com o foco numa barra da página, os botões de volume andam a barra (roda de ações). */
    volatile boolean volumeDaRoda = false;

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_HOME || k == KeyEvent.KEYCODE_POWER) return super.dispatchKeyEvent(e);
        if (aprendendo) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                aprendendo = false;
                js("window.botaoAprendido && window.botaoAprendido(" + k + "," + JSONObject.quote(KeyEvent.keyCodeToString(k).replace("KEYCODE_", "")) + ")");
            }
            return true;
        }
        if (teclasControle.contains(k)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                long agora = System.currentTimeMillis();
                // alguns controles mandam dois códigos por toque (por exemplo volume e Enter): conta um só
                if (agora - ultimaTecla > 600) {
                    ultimaTecla = agora;
                    js("window.botaoControle && window.botaoControle(" + k + ")");
                }
            }
            return true;
        }
        if (pecas != null && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) && pecas.linhaFocada()) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) pecas.passo(k == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1);
            return true;
        }
        if (volumeDaRoda && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                js("window.rodaVolume && window.rodaVolume(" + (k == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1) + ")");
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.voltarAndroid ? String(window.voltarAndroid()) : 'false'", v -> {
            if (!"\"true\"".equals(v)) moveTaskToBack(true);
        });
    }
}
