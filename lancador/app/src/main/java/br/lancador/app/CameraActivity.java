package br.lancador.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.WindowManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Câmera ao vivo (1.5): a câmera de trás olha e fala, sem foto e sem botão de tirar foto.
 *  - Descrever: a IA conta o que está na frente, de novo a cada poucos segundos, só quando muda;
 *  - Ler texto: lê cartas, rótulos, telas, placas;
 *  - Procurar: a pessoa diz o que procura (chave, copo, porta) e a IA diz para onde virar; um bipe fica mais agudo quando acha;
 *  - Dinheiro: as notas de real;
 *  - Cor: a cor do meio da imagem, sem internet;
 *  - Luz: um som mais agudo quanto mais claro (achar a janela, ver se a lâmpada está acesa), sem internet;
 *  - Produto: o código de barras ou a embalagem; com o código, busca no Open Food Facts.
 * Usa a Camera2 do Android direto (sem bibliotecas).
 */
public class CameraActivity extends TelaBase {
    private static final int P_CAMERA = 1, P_VOZ = 2;
    static final String[][] MODOS = {
            {"descrever", "Descrever o que está na frente"}, {"texto", "Ler texto"}, {"procurar", "Procurar uma coisa"},
            {"dinheiro", "Dinheiro"}, {"cor", "Cor"}, {"luz", "Luz"}, {"codigo", "Produto e código de barras"}};

    private String modo = "descrever", objeto = "";
    private boolean aoVivo = true, lanterna = false, aberta = false;
    private volatile boolean rodando = false, ocupado = false;
    private CameraDevice cam;
    private CameraCaptureSession sessao;
    private ImageReader leitor;
    private HandlerThread linha;
    private Handler bg;
    private int giro = 90;
    private volatile byte[] ultimoNv21;
    private volatile int qw, qh;
    private String ultimaFala = "";
    private Thread laco;
    private AudioTrack som;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Câmera");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String m = getIntent().getStringExtra("modo");
        if (m != null && !m.isEmpty()) modo = m;
        String o = getIntent().getStringExtra("objeto");
        if (o != null) objeto = o;
        aoVivo = ModoIA.prefs(this).getBoolean("camera_ao_vivo", true);
        botaoBarra("Olhar agora", this::olharAgora);
        botaoBarra("Modo", this::escolherModo);
        botaoBarra("Voltar", this::finish);
        desenhar();
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) {
        if (dx != 0) { voltarDeslizando(dx); return true; }
        if (dy != 0) { mudarModo(dy); return true; }
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.CAMERA}, P_CAMERA);
        else abrirCamera();
    }

    @Override
    protected void onPause() {
        super.onPause();
        fecharCamera();
        Fala.calar();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (c == P_CAMERA && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) abrirCamera();
        else if (c == P_CAMERA) falar("Sem a permissão da câmera não dá para olhar.");
    }

    private String nomeDoModo(String m) { for (String[] x : MODOS) if (x[0].equals(m)) return x[1]; return m; }

    private void desenhar() {
        limpar();
        cabecalho(nomeDoModo(modo) + (modo.equals("procurar") && !objeto.isEmpty() ? ": " + objeto : ""));
        texto(explicacao());
        interruptor("Ao vivo", "olha de novo sozinho de tempos em tempos", aoVivo, v -> {
            aoVivo = v;
            ModoIA.prefs(this).edit().putBoolean("camera_ao_vivo", v).apply();
            reiniciarLaco();
        });
        interruptor("Lanterna", null, lanterna, v -> { lanterna = v; repetir(); });
        if (modo.equals("procurar")) entrada("O que procurar", objeto.isEmpty() ? "toque para dizer" : objeto, this::perguntarObjeto);
        if (!ultimaFala.isEmpty()) { cabecalho("Último"); texto(ultimaFala); }
        texto("Deslize para cima ou para baixo com dois dedos para trocar de modo.");
    }

    private String explicacao() {
        switch (modo) {
            case "texto": return "Aponte a câmera para o papel ou a tela, a uns 30 centímetros. Toque em Olhar agora para ler.";
            case "procurar": return "Vire o celular devagar pelo ambiente. Quando aparecer, o Lançador diz onde está e dá um bipe.";
            case "dinheiro": return "Ponha a nota na frente da câmera, aberta, com boa luz.";
            case "cor": return "Aponte para a roupa ou o objeto. A cor do meio da imagem é falada. Funciona sem internet.";
            case "luz": return "O som fica mais agudo quanto mais luz. Funciona sem internet.";
            case "codigo": return "Aponte para o código de barras ou para a frente da embalagem.";
            default: return "Segure o celular na altura do peito, com a câmera de trás para a frente. Fala o que tem e repete quando muda.";
        }
    }

    private void escolherModo() {
        List<Object[]> op = new ArrayList<>();
        for (String[] x : MODOS) op.add(acao(x[1], () -> trocarPara(x[0])));
        menu("Modo da câmera", op);
    }

    private void mudarModo(int lado) {
        int k = 0;
        for (int j = 0; j < MODOS.length; j++) if (MODOS[j][0].equals(modo)) k = j;
        k = (k + lado + MODOS.length) % MODOS.length;
        trocarPara(MODOS[k][0]);
    }

    private void trocarPara(String m) {
        modo = m;
        ultimaFala = "";
        desenhar();
        falar(nomeDoModo(m));
        if (m.equals("procurar") && objeto.isEmpty()) perguntarObjeto();
        reiniciarLaco();
    }

    private void perguntarObjeto() {
        android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "O que procurar?");
        try { startActivityForResult(i, P_VOZ); }
        catch (Exception e) { pedirTexto("O que procurar?", objeto, t -> { objeto = t; desenhar(); reiniciarLaco(); }); }
    }

    @Override
    protected void onActivityResult(int p, int r, android.content.Intent d) {
        super.onActivityResult(p, r, d);
        if (p != P_VOZ || r != RESULT_OK || d == null) return;
        ArrayList<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (l != null && !l.isEmpty()) { objeto = l.get(0); desenhar(); falar("Procurando " + objeto); }
    }

    // ---------------------------------------------------------------- Camera2

    private void abrirCamera() {
        if (aberta) return;
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            String id = null;
            for (String c : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = c; break; }
            }
            if (id == null) { falar("Não achei a câmera de trás."); return; }
            CameraCharacteristics ch = cm.getCameraCharacteristics(id);
            Integer o = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            giro = o == null ? 90 : o;
            StreamConfigurationMap mapa = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size tam = escolherTamanho(mapa == null ? null : mapa.getOutputSizes(ImageFormat.YUV_420_888));
            linha = new HandlerThread("camera");
            linha.start();
            bg = new Handler(linha.getLooper());
            leitor = ImageReader.newInstance(tam.getWidth(), tam.getHeight(), ImageFormat.YUV_420_888, 3);
            leitor.setOnImageAvailableListener(r -> {
                Image im = null;
                try { im = r.acquireLatestImage(); if (im != null) quadro(im); }
                catch (Exception e) { /* nada */ }
                finally { if (im != null) im.close(); }
            }, bg);
            aberta = true;
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { cam = d; criarSessao(); }
                @Override public void onDisconnected(CameraDevice d) { d.close(); cam = null; }
                @Override public void onError(CameraDevice d, int e) { d.close(); cam = null; runOnUiThread(() -> falar("A câmera deu erro " + e + ".")); }
            }, bg);
        } catch (SecurityException e) {
            falar("Sem a permissão da câmera.");
        } catch (Exception e) {
            falar("Não consegui abrir a câmera: " + e.getMessage());
        }
    }

    private static Size escolherTamanho(Size[] ss) {
        if (ss == null || ss.length == 0) return new Size(1280, 960);
        Size melhor = ss[0];
        long alvo = 1280L * 960;
        for (Size s : ss) if (Math.abs((long) s.getWidth() * s.getHeight() - alvo) < Math.abs((long) melhor.getWidth() * melhor.getHeight() - alvo)) melhor = s;
        return melhor;
    }

    @SuppressWarnings("deprecation")
    private void criarSessao() {
        try {
            cam.createCaptureSession(Collections.singletonList(leitor.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession s) { sessao = s; repetir(); runOnUiThread(() -> reiniciarLaco()); }
                @Override public void onConfigureFailed(CameraCaptureSession s) { runOnUiThread(() -> falar("A câmera não quis começar.")); }
            }, bg);
        } catch (Exception e) { runOnUiThread(() -> falar("A câmera não quis começar: " + e.getMessage())); }
    }

    private void repetir() {
        if (cam == null || sessao == null) return;
        try {
            CaptureRequest.Builder r = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            r.addTarget(leitor.getSurface());
            r.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            r.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            r.set(CaptureRequest.FLASH_MODE, lanterna ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            sessao.setRepeatingRequest(r.build(), null, bg);
        } catch (Exception e) { /* nada */ }
    }

    private void fecharCamera() {
        rodando = false;
        if (laco != null) laco.interrupt();
        laco = null;
        pararSom();
        try { if (sessao != null) sessao.close(); } catch (Exception e) { /* nada */ }
        try { if (cam != null) cam.close(); } catch (Exception e) { /* nada */ }
        try { if (leitor != null) leitor.close(); } catch (Exception e) { /* nada */ }
        if (linha != null) linha.quitSafely();
        sessao = null; cam = null; leitor = null; linha = null;
        aberta = false;
    }

    /** Cada quadro: guarda em NV21 (para a IA) e, nos modos sem internet, calcula ali mesmo. */
    private long ultimoLocal = 0;
    private void quadro(Image im) {
        qw = im.getWidth();
        qh = im.getHeight();
        ultimoNv21 = nv21(im);
        long agora = System.currentTimeMillis();
        if (modo.equals("luz") && agora - ultimoLocal > 120) { ultimoLocal = agora; tocarLuz(luz(ultimoNv21, qw, qh)); }
        else if (modo.equals("cor") && aoVivo && agora - ultimoLocal > 1500) { ultimoLocal = agora; dizer(cor(ultimoNv21, qw, qh), false); }
    }

    private static byte[] nv21(Image im) {
        int w = im.getWidth(), h = im.getHeight();
        byte[] out = new byte[w * h * 3 / 2];
        Image.Plane[] p = im.getPlanes();
        ByteBuffer y = p[0].getBuffer();
        int rs = p[0].getRowStride(), k = 0;
        for (int r = 0; r < h; r++) { y.position(r * rs); y.get(out, k, w); k += w; }
        ByteBuffer u = p[1].getBuffer(), v = p[2].getBuffer();
        int urs = p[1].getRowStride(), ups = p[1].getPixelStride();
        int vrs = p[2].getRowStride(), vps = p[2].getPixelStride();
        for (int r = 0; r < h / 2; r++) {
            for (int c = 0; c < w / 2; c++) {
                out[k++] = v.get(r * vrs + c * vps);
                out[k++] = u.get(r * urs + c * ups);
            }
        }
        return out;
    }

    /** O quadro de agora como imagem em pé (para a IA). */
    private Bitmap foto() {
        byte[] d = ultimoNv21;
        if (d == null) return null;
        int w = qw, h = qh;
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        new YuvImage(d, ImageFormat.NV21, w, h, null).compressToJpeg(new Rect(0, 0, w, h), 85, jpg);
        Bitmap b = BitmapFactory.decodeByteArray(jpg.toByteArray(), 0, jpg.size());
        if (b == null) return null;
        int rot = giro;
        try { rot = (giro - getWindowManager().getDefaultDisplay().getRotation() * 90 + 360) % 360; } catch (Exception e) { /* nada */ }
        if (rot != 0) { Matrix m = new Matrix(); m.postRotate(rot); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
        return b;
    }

    // ---------------------------------------------------------------- Laço ao vivo

    private void reiniciarLaco() {
        rodando = false;
        if (laco != null) laco.interrupt();
        pararSom();
        if (!aberta || sessao == null) return;
        if (modo.equals("luz") || modo.equals("cor")) return; // esses rodam em cada quadro
        rodando = true;
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(1200);
                boolean primeira = true;
                while (rodando && !Thread.currentThread().isInterrupted()) {
                    if (primeira || aoVivo) olhar(!primeira);
                    primeira = false;
                    if (!aoVivo) break;
                    Thread.sleep(intervalo());
                }
            } catch (InterruptedException e) { /* parou */ }
        });
        laco = t;
        t.start();
    }

    private long intervalo() {
        switch (modo) {
            case "procurar": return 2500;
            case "texto": return 9000;
            case "codigo": return 4000;
            default: return 5000;
        }
    }

    private void olharAgora() {
        if (modo.equals("luz")) { dizer("Luz " + Math.round(luz(ultimoNv21, qw, qh) * 100) + " por cento.", true); return; }
        if (modo.equals("cor")) { dizer(cor(ultimoNv21, qw, qh), true); return; }
        rodarFora(() -> olhar(false));
    }

    /** Manda o quadro para a IA no modo de agora e fala a resposta. repetindo: não repete o que já disse. */
    private void olhar(boolean repetindo) {
        if (ocupado) return;
        if (IA.chave(this).isEmpty()) { dizer("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves.", true); rodando = false; return; }
        Bitmap b = foto();
        if (b == null) return;
        ocupado = true;
        try {
            List<Object> partes = new ArrayList<>();
            partes.add(IA.reduzir(b, modo.equals("texto") ? 1600 : 1024));
            switch (modo) {
                case "procurar": {
                    partes.add("Procuro: " + (objeto.isEmpty() ? "qualquer coisa importante" : objeto));
                    JSONObject o = ModoIA.json(IA.perguntar(this, partes, INSTR_PROCURAR));
                    if (o.optBoolean("achou")) {
                        bipe(o.optString("onde"));
                        dizer(o.optString("fala"), true);
                    } else if (!repetindo) dizer(o.optString("fala", "Ainda não vejo."), true);
                    break;
                }
                case "codigo": {
                    JSONObject o = ModoIA.json(IA.perguntar(this, partes, INSTR_CODIGO));
                    String cod = o.optString("codigo").replaceAll("\\D", "");
                    String extra = cod.length() >= 8 ? produto(cod) : "";
                    String f = (o.optString("fala") + " " + extra).trim();
                    if (!f.isEmpty() && !(repetindo && parecido(f))) dizer(f, true);
                    break;
                }
                default: {
                    String instr = modo.equals("texto") ? INSTR_TEXTO : modo.equals("dinheiro") ? INSTR_DINHEIRO : INSTR_DESCREVER;
                    if (repetindo && !ultimaFala.isEmpty()) partes.add("O que você disse antes: " + ultimaFala + "\nSe a cena for praticamente a mesma, responda só: IGUAL");
                    String r = IA.perguntar(this, partes, instr).trim();
                    if (r.equalsIgnoreCase("IGUAL") || r.toUpperCase().startsWith("IGUAL")) break;
                    if (repetindo && parecido(r)) break;
                    dizer(r, true);
                }
            }
        } catch (Exception e) {
            if (!repetindo) dizer("Não deu: " + e.getMessage(), true);
        } finally { ocupado = false; }
    }

    private boolean parecido(String r) { return Acoes.simples(r).equals(Acoes.simples(ultimaFala)); }

    private void dizer(String t, boolean interromper) {
        if (t == null || t.trim().isEmpty()) return;
        if (t.equals(ultimaFala) && !interromper) return;
        ultimaFala = t;
        Fala.falar(this, t, interromper);
        runOnUiThread(() -> { if (!isFinishing()) desenhar(); });
    }

    static final String INSTR_DESCREVER = "Você é os olhos de uma pessoa cega, em português do Brasil, olhando pela câmera do celular dela. "
            + "Descreva em até 2 frases curtas o que está na frente: o mais importante primeiro (pessoas, obstáculos, degraus, portas, objetos, texto grande). "
            + "Diga onde estão (à esquerda, à direita, no meio, perto, longe). Sem introdução. Não suponha o gênero de pessoas que não dá para saber.";
    static final String INSTR_TEXTO = "Leia todo o texto da imagem, em ordem natural de leitura, para uma pessoa cega. Só o texto, sem comentários. "
            + "Se cortar, diga no fim: o texto continua para a esquerda, direita, cima ou baixo. Se não tiver texto, diga: não vejo texto, e uma dica curta de como apontar.";
    static final String INSTR_DINHEIRO = "Você identifica dinheiro para uma pessoa cega. Diga só o valor e a moeda das notas e moedas da imagem (ex.: uma nota de 50 reais), "
            + "e o total se houver mais de uma. Se não tiver dinheiro ou não der para ver, diga como apontar melhor, em uma frase.";
    static final String INSTR_PROCURAR = "Você ajuda uma pessoa cega a achar uma coisa pela câmera do celular. Responda SÓ com JSON: "
            + "{\"achou\":true,\"onde\":\"esquerda|direita|centro|cima|baixo\",\"perto\":true,\"fala\":\"frase curta como: a chave está à direita, perto, em cima da mesa\"} "
            + "ou {\"achou\":false,\"fala\":\"frase curta do que vê e para onde tentar virar\"}.";
    static final String INSTR_CODIGO = "Você identifica produtos para uma pessoa cega. Responda SÓ com JSON: {\"codigo\":\"números do código de barras se der para ler, senão vazio\","
            + "\"fala\":\"o que é o produto pela embalagem: marca, nome, sabor, tamanho, validade se aparecer, em até 2 frases\"}.";

    /** Busca o produto no Open Food Facts pelo código (só o código vai para a internet). */
    private static String produto(String cod) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("https://world.openfoodfacts.org/api/v2/product/" + cod + ".json?fields=product_name,brands,quantity").openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            h.setRequestProperty("User-Agent", "LancadorAcessivel/1.5 (Android)");
            if (h.getResponseCode() != 200) return "";
            java.io.InputStream in = h.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            JSONObject j = new JSONObject(o.toString("UTF-8"));
            JSONObject p = j.optJSONObject("product");
            if (j.optInt("status") != 1 || p == null) return "";
            String nome = (p.optString("product_name") + " " + p.optString("brands") + " " + p.optString("quantity")).trim();
            return nome.isEmpty() ? "" : "Pelo código: " + nome + ".";
        } catch (Exception e) { return ""; }
    }

    // ---------------------------------------------------------------- Sem internet: luz e cor

    private static float luz(byte[] d, int w, int h) {
        if (d == null) return 0;
        long s = 0; int n = 0;
        for (int y = 0; y < h; y += 8) for (int x = 0; x < w; x += 8) { s += d[y * w + x] & 0xff; n++; }
        return n == 0 ? 0 : s / (255f * n);
    }

    static String cor(byte[] d, int w, int h) {
        if (d == null) return "Ainda sem imagem.";
        long sy = 0, su = 0, sv = 0; int n = 0;
        int x0 = w * 2 / 5, x1 = w * 3 / 5, y0 = h * 2 / 5, y1 = h * 3 / 5;
        for (int y = y0; y < y1; y += 2) for (int x = x0; x < x1; x += 2) {
            sy += d[y * w + x] & 0xff;
            int k = w * h + (y / 2) * w + (x / 2) * 2;
            sv += d[k] & 0xff; su += d[k + 1] & 0xff; n++;
        }
        if (n == 0) return "";
        float Y = sy / (float) n, U = su / (float) n - 128, V = sv / (float) n - 128;
        int r = clamp(Y + 1.402f * V), g = clamp(Y - 0.344f * U - 0.714f * V), b = clamp(Y + 1.772f * U);
        return nomeDaCor(r, g, b);
    }

    private static int clamp(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    static String nomeDaCor(int r, int g, int b) {
        float[] hsv = new float[3];
        Color.RGBToHSV(r, g, b, hsv);
        float hue = hsv[0], sat = hsv[1], val = hsv[2];
        String tom = val < 0.3f ? " escuro" : val > 0.85f && sat < 0.5f ? " claro" : "";
        if (val < 0.12f) return "Preto";
        if (sat < 0.15f) return val > 0.85f ? "Branco" : val > 0.55f ? "Cinza claro" : val > 0.3f ? "Cinza" : "Cinza escuro";
        String nome;
        if (hue < 12 || hue >= 345) nome = sat < 0.5f && val > 0.6f ? "Rosa" : "Vermelho";
        else if (hue < 40) nome = val < 0.55f ? "Marrom" : "Laranja";
        else if (hue < 65) nome = val < 0.5f ? "Verde oliva" : "Amarelo";
        else if (hue < 160) nome = "Verde";
        else if (hue < 190) nome = "Verde água";
        else if (hue < 250) nome = "Azul";
        else if (hue < 290) nome = "Roxo";
        else nome = "Rosa";
        if (nome.equals("Marrom") || nome.equals("Verde oliva")) tom = "";
        return nome + tom;
    }

    // ---------------------------------------------------------------- Sons

    private void tocarLuz(float nivel) {
        int freq = 200 + Math.round(nivel * 1600);
        tom(freq, 80);
    }

    private void bipe(String onde) {
        int f = "centro".equals(onde) ? 1400 : "esquerda".equals(onde) || "direita".equals(onde) ? 900 : 700;
        tom(f, 120);
    }

    private synchronized void tom(int freq, int ms) {
        try {
            int taxa = 22050, n = taxa * ms / 1000;
            short[] s = new short[n];
            for (int k = 0; k < n; k++) {
                double env = Math.min(1, Math.min(k, n - k) / (taxa * 0.01));
                s[k] = (short) (Math.sin(2 * Math.PI * freq * k / taxa) * 9000 * env);
            }
            if (som != null) { try { som.release(); } catch (Exception e) { /* nada */ } }
            som = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(taxa).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
            som.write(s, 0, n);
            som.play();
        } catch (Exception e) { /* nada */ }
    }

    private synchronized void pararSom() {
        if (som != null) try { som.release(); } catch (Exception e) { /* nada */ }
        som = null;
    }

    static boolean temCamera(Context c) { return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY); }
}
