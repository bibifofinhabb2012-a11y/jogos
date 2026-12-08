package br.tarotacessivel.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;

import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fotografar uma carta sem ajuda: a câmera de trás olha a mesa, acha a carta (o maior bloco de cor diferente
 * das bordas da imagem) e manda window.guiaCarta(json) umas 4 vezes por segundo. Quando a carta fica inteira,
 * no tamanho certo e parada por quase 1 segundo, tira a foto do próprio quadro da câmera, endireita pelos 4 cantos
 * (perspectiva) e guarda em cache/solo/foto.jpg. Resposta: window.soloFoto(json) ou window.soloErro(msg).
 */
class Sozinha {
    private final MainActivity tela;
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private final Handler mao = new Handler(Looper.getMainLooper());
    private ProcessCameraProvider provedor;
    private Camera cam;
    /** foto de verdade, na resolução máxima da câmera (a análise é só para achar a carta); null se o celular não aceitar as três juntas */
    private ImageCapture captura;
    private final ExecutorService filaFoto = Executors.newSingleThreadExecutor();
    private ImageReader leitorPrevia;
    private volatile boolean ligada = false, pausada = false, capturar = false, automatico = true;
    private long ultimoEnvio = 0, okDesde = 0, quadros = 0;
    private float[] ultimo = null;

    Sozinha(MainActivity tela) { this.tela = tela; }

    File arquivo() {
        File d = new File(tela.getCacheDir(), "solo");
        if (!d.exists()) d.mkdirs();
        return new File(d, "foto.jpg");
    }

    void abrir() { abrir(false); }

    /** visivel: a imagem da câmera aparece na tela e só tira a foto quando a pessoa toca em Fotografar. */
    void abrir(boolean visivel) {
        automatico = !visivel;
        tela.runOnUiThread(() -> {
            try {
                ProcessCameraProvider.getInstance(tela).addListener(() -> {
                    try {
                        provedor = ProcessCameraProvider.getInstance(tela).get();
                        provedor.unbindAll();
                        ImageAnalysis analise = new ImageAnalysis.Builder()
                                .setResolutionSelector(new ResolutionSelector.Builder()
                                        .setResolutionStrategy(new ResolutionStrategy(new Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                                        .build())
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                                .build();
                        analise.setAnalyzer(fila, this::analisar);
                        // prévia que ninguém vê: alguns celulares (Moto G84) só mandam quadros para a análise se houver prévia
                        Preview previa;
                        if (visivel) {
                            previa = new Preview.Builder().build();
                            previa.setSurfaceProvider(tela.previa.getSurfaceProvider());
                            tela.mostrarPrevia(true);
                        } else {
                            previa = previaInvisivel();
                            tela.mostrarPrevia(false);
                        }
                        ImageCapture cap = new ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .setResolutionSelector(new ResolutionSelector.Builder()
                                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY).build())
                                .build();
                        try {
                            cam = provedor.bindToLifecycle(tela, CameraSelector.DEFAULT_BACK_CAMERA, previa, analise, cap);
                            captura = cap;
                        } catch (Exception semTres) {
                            // celular que não aceita prévia, análise e foto ao mesmo tempo: a foto sai do quadro da análise
                            provedor.unbindAll();
                            cam = provedor.bindToLifecycle(tela, CameraSelector.DEFAULT_BACK_CAMERA, previa, analise);
                            captura = null;
                        }
                        ligada = true; pausada = false; capturar = false; okDesde = 0; ultimo = null; quadros = 0;
                        tela.js("window.soloPronta && window.soloPronta('')");
                        mao.postDelayed(() -> {
                            if (ligada && quadros == 0) tela.js("window.soloErro && window.soloErro('A câmera abriu mas não mandou imagem. Feche e abra de novo.')");
                        }, 5000);
                    } catch (Exception e) {
                        tela.js("window.soloPronta && window.soloPronta(" + JSONObject.quote("Não consegui abrir a câmera: " + e.getMessage()) + ")");
                    }
                }, ContextCompat.getMainExecutor(tela));
            } catch (Exception e) {
                tela.js("window.soloPronta && window.soloPronta(" + JSONObject.quote("Não consegui abrir a câmera: " + e.getMessage()) + ")");
            }
        });
    }

    private Preview previaInvisivel() {
        Preview p = new Preview.Builder().build();
        p.setSurfaceProvider(ContextCompat.getMainExecutor(tela), pedido -> {
            Size t = pedido.getResolution();
            ImageReader r = Build.VERSION.SDK_INT >= 29
                    ? ImageReader.newInstance(t.getWidth(), t.getHeight(), ImageFormat.PRIVATE, 3, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE)
                    : ImageReader.newInstance(t.getWidth(), t.getHeight(), ImageFormat.YUV_420_888, 3);
            r.setOnImageAvailableListener(leitor -> { Image i = leitor.acquireLatestImage(); if (i != null) i.close(); }, mao);
            soltarPrevia();
            leitorPrevia = r;
            pedido.provideSurface(r.getSurface(), ContextCompat.getMainExecutor(tela), resultado -> { if (leitorPrevia != r) r.close(); });
        });
        return p;
    }

    private void soltarPrevia() {
        if (leitorPrevia != null) { try { leitorPrevia.close(); } catch (Exception e) { /* nada */ } leitorPrevia = null; }
    }

    void fechar() {
        ligada = false;
        tela.runOnUiThread(() -> {
            try { if (cam != null) cam.getCameraControl().enableTorch(false); } catch (Exception e) { /* nada */ }
            if (provedor != null) provedor.unbindAll();
            cam = null; captura = null;
            tela.mostrarPrevia(false);
            soltarPrevia();
        });
    }

    void continuar() { okDesde = 0; ultimo = null; capturar = false; pausada = false; }
    void tirarAgora() { capturar = true; pausada = false; }

    /** Foco e luz no ponto tocado (x e y de 0 a 1 na imagem da câmera na tela). */
    void foco(float x, float y) {
        tela.runOnUiThread(() -> {
            try {
                if (cam == null || tela.previa.getWidth() == 0) return;
                MeteringPoint p = tela.previa.getMeteringPointFactory().createPoint(x * tela.previa.getWidth(), y * tela.previa.getHeight());
                cam.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(p).build());
            } catch (Exception e) { /* sem foco por toque */ }
        });
    }

    boolean lanterna(boolean ligar) {
        if (cam == null || !cam.getCameraInfo().hasFlashUnit()) return false;
        tela.runOnUiThread(() -> cam.getCameraControl().enableTorch(ligar));
        return true;
    }

    // ---------- Análise ----------

    private void analisar(ImageProxy img) {
        try {
            quadros++;
            if (!ligada || pausada) return;
            int rot = img.getImageInfo().getRotationDegrees();
            int W = img.getWidth(), H = img.getHeight();
            // grade pequena (lado maior ~200) com Y, U e V, já girada para a posição em que a pessoa segura o celular
            int passo = Math.max(1, Math.max(W, H) / 200);
            int gw = W / passo, gh = H / passo;
            ImageProxy.PlaneProxy[] pl = img.getPlanes();
            ByteBuffer by = pl[0].getBuffer(), bu = pl[1].getBuffer(), bv = pl[2].getBuffer();
            int ry = pl[0].getRowStride(), py = pl[0].getPixelStride(), ru = pl[1].getRowStride(), pu = pl[1].getPixelStride(), rv = pl[2].getRowStride(), pv = pl[2].getPixelStride();
            boolean deitar = rot == 90 || rot == 270;
            int ow = deitar ? gh : gw, oh = deitar ? gw : gh;
            int[] Y = new int[ow * oh], U = new int[ow * oh], V = new int[ow * oh];
            for (int j = 0; j < gh; j++) for (int i = 0; i < gw; i++) {
                int x = i * passo, y = j * passo;
                int yy = by.get(y * ry + x * py) & 255;
                int uu = bu.get((y / 2) * ru + (x / 2) * pu) & 255;
                int vv = bv.get((y / 2) * rv + (x / 2) * pv) & 255;
                int ox, oy;
                if (rot == 90) { ox = gh - 1 - j; oy = i; }
                else if (rot == 180) { ox = gw - 1 - i; oy = gh - 1 - j; }
                else if (rot == 270) { ox = j; oy = gw - 1 - i; }
                else { ox = i; oy = j; }
                int k = oy * ow + ox;
                Y[k] = yy; U[k] = uu; V[k] = vv;
            }
            Achado a = achar(Y, U, V, ow, oh);
            JSONObject g = guia(a, ow, oh);
            long agora = System.currentTimeMillis();
            boolean ok = "ok".equals(g.optString("estado"));
            if (ok) {
                float[] c = {(a.x0 + a.x1) / 2f / ow, (a.y0 + a.y1) / 2f / oh, (a.x1 - a.x0) / (float) ow};
                boolean parado = ultimo != null && Math.abs(c[0] - ultimo[0]) < 0.03 && Math.abs(c[1] - ultimo[1]) < 0.03 && Math.abs(c[2] - ultimo[2]) < 0.04;
                if (!parado || okDesde == 0) okDesde = agora;
                ultimo = c;
            } else { okDesde = 0; ultimo = null; }
            boolean pronto = automatico && ok && okDesde > 0 && agora - okDesde > 900;
            if (pronto || capturar) {
                pausada = true;
                capturar = false;
                g.put("estado", "foto");
                tela.js("window.guiaCarta && window.guiaCarta(" + JSONObject.quote(g.toString()) + ")");
                fotografar(img, rot, a, ow, oh);
                return;
            }
            if (agora - ultimoEnvio >= 250) {
                ultimoEnvio = agora;
                tela.js("window.guiaCarta && window.guiaCarta(" + JSONObject.quote(g.toString()) + ")");
            }
        } catch (Exception e) {
            tela.js("window.soloErro && window.soloErro(" + JSONObject.quote("Erro na câmera: " + e.getMessage()) + ")");
        } finally {
            img.close();
        }
    }

    static class Achado {
        boolean achou;
        int x0, y0, x1, y1, n;
        float fill;
        int[] cantos; // TL x,y, TR, BR, BL (na grade)
    }

    /** O maior bloco de pontos diferentes da cor das bordas da imagem (a mesa). */
    static Achado achar(int[] Y, int[] U, int[] V, int w, int h) {
        Achado a = new Achado();
        int nb = 0;
        int[] by = new int[2 * (w + h) * 2], bu = new int[by.length], bv = new int[by.length];
        for (int x = 0; x < w; x++) for (int y : new int[]{0, 1, h - 2, h - 1}) { int k = y * w + x; by[nb] = Y[k]; bu[nb] = U[k]; bv[nb++] = V[k]; }
        for (int y = 2; y < h - 2; y++) for (int x : new int[]{0, 1, w - 2, w - 1}) { int k = y * w + x; if (nb < by.length) { by[nb] = Y[k]; bu[nb] = U[k]; bv[nb++] = V[k]; } }
        int fy = mediana(by, nb), fu = mediana(bu, nb), fv = mediana(bv, nb);
        boolean[] m = new boolean[w * h];
        for (int k = 0; k < w * h; k++) {
            int d = Math.abs(Y[k] - fy) + 2 * (Math.abs(U[k] - fu) + Math.abs(V[k] - fv));
            m[k] = d > 45;
        }
        // maior pedaço ligado
        int[] rot = new int[w * h];
        int[] fila = new int[w * h];
        int melhor = 0, melhorRot = 0, atual = 0;
        for (int s = 0; s < w * h; s++) {
            if (!m[s] || rot[s] != 0) continue;
            atual++;
            int ini = 0, fim = 0, cont = 0;
            fila[fim++] = s; rot[s] = atual;
            while (ini < fim) {
                int k = fila[ini++]; cont++;
                int x = k % w, y = k / w;
                if (x > 0 && m[k - 1] && rot[k - 1] == 0) { rot[k - 1] = atual; fila[fim++] = k - 1; }
                if (x < w - 1 && m[k + 1] && rot[k + 1] == 0) { rot[k + 1] = atual; fila[fim++] = k + 1; }
                if (y > 0 && m[k - w] && rot[k - w] == 0) { rot[k - w] = atual; fila[fim++] = k - w; }
                if (y < h - 1 && m[k + w] && rot[k + w] == 0) { rot[k + w] = atual; fila[fim++] = k + w; }
            }
            if (cont > melhor) { melhor = cont; melhorRot = atual; }
        }
        if (melhor < w * h * 0.03) return a;
        a.achou = true; a.n = melhor;
        a.x0 = w; a.y0 = h; a.x1 = 0; a.y1 = 0;
        int sMin = Integer.MAX_VALUE, sMax = Integer.MIN_VALUE, dMin = Integer.MAX_VALUE, dMax = Integer.MIN_VALUE;
        int[] c = new int[8];
        for (int k = 0; k < w * h; k++) {
            if (rot[k] != melhorRot) continue;
            int x = k % w, y = k / w;
            if (x < a.x0) a.x0 = x; if (x > a.x1) a.x1 = x; if (y < a.y0) a.y0 = y; if (y > a.y1) a.y1 = y;
            int s = x + y, d = x - y;
            if (s < sMin) { sMin = s; c[0] = x; c[1] = y; }        // cima, esquerda
            if (d > dMax) { dMax = d; c[2] = x; c[3] = y; }        // cima, direita
            if (s > sMax) { sMax = s; c[4] = x; c[5] = y; }        // baixo, direita
            if (d < dMin) { dMin = d; c[6] = x; c[7] = y; }        // baixo, esquerda
        }
        a.cantos = c;
        a.fill = melhor / (float) ((a.x1 - a.x0 + 1) * (a.y1 - a.y0 + 1));
        return a;
    }

    static int mediana(int[] v, int n) {
        int[] c = Arrays.copyOf(v, n);
        Arrays.sort(c);
        return n == 0 ? 0 : c[n / 2];
    }

    /** estado: nada, cortada, perto, longe, centro, torta, ok. dx, dy: onde está o meio da carta (-1 a 1). */
    static JSONObject guia(Achado a, int w, int h) throws Exception {
        JSONObject g = new JSONObject();
        if (!a.achou) return g.put("estado", "nada");
        float cx = (a.x0 + a.x1) / 2f / w, cy = (a.y0 + a.y1) / 2f / h;
        float area = (a.x1 - a.x0 + 1) * (a.y1 - a.y0 + 1) / (float) (w * h);
        g.put("dx", Math.round((cx - 0.5f) * 200) / 100f).put("dy", Math.round((cy - 0.5f) * 200) / 100f)
                .put("area", Math.round(area * 100) / 100f).put("fill", Math.round(a.fill * 100) / 100f);
        JSONArray lados = new JSONArray();
        if (a.x0 <= 1) lados.put("esquerda");
        if (a.x1 >= w - 2) lados.put("direita");
        if (a.y0 <= 1) lados.put("cima");
        if (a.y1 >= h - 2) lados.put("baixo");
        g.put("lados", lados);
        boolean deitada = (a.x1 - a.x0) > (a.y1 - a.y0) * 1.15f;
        g.put("deitada", deitada);
        if (lados.length() >= 3 || area > 0.82f) return g.put("estado", "perto");
        if (lados.length() > 0) return g.put("estado", "cortada");
        if (area < 0.2f) return g.put("estado", "longe");
        if (Math.abs(cx - 0.5f) > 0.13f || Math.abs(cy - 0.5f) > 0.13f) return g.put("estado", "centro");
        if (a.fill < 0.62f) return g.put("estado", "torta");
        return g.put("estado", "ok");
    }

    // ---------- Foto ----------

    /** Folga em volta da carta, em fração do tamanho dela, de cada lado (para não cortar nada da carta). */
    static final float FOLGA = 0.035f;
    /** Desligado (o padrão): a foto fica como saiu da câmera, sem recorte; os cantos achados ficam guardados para editar. */
    static volatile boolean endireitar = false;

    private void fotografar(ImageProxy img, int rot, Achado a, int gw, int gh) {
        Bitmap reserva;
        float[] cantosAnalise = null;
        try {
            // o quadro da análise fica de reserva (se a foto de verdade falhar) e os cantos achados nele também
            reserva = Fotos.girar(paraBitmap(img), rot);
            if (a.achou && a.cantos != null) {
                cantosAnalise = new float[8];
                for (int k = 0; k < 4; k++) { cantosAnalise[2 * k] = (a.cantos[2 * k] + 0.5f) / gw; cantosAnalise[2 * k + 1] = (a.cantos[2 * k + 1] + 0.5f) / gh; }
            }
        } catch (Exception e) {
            pausada = false;
            tela.js("window.soloErro && window.soloErro(" + JSONObject.quote("Não consegui tirar a foto: " + e.getMessage()) + ")");
            return;
        }
        final float[] cantosReserva = cantosAnalise;
        ImageCapture cap = captura;
        if (cap == null) { montar(reserva, cantosReserva, false); return; }
        try {
            cap.takePicture(filaFoto, new ImageCapture.OnImageCapturedCallback() {
                @Override public void onCaptureSuccess(ImageProxy foto) {
                    Bitmap b = null;
                    try {
                        ByteBuffer buf = foto.getPlanes()[0].getBuffer();
                        byte[] jpg = new byte[buf.remaining()];
                        buf.get(jpg);
                        int giro = foto.getImageInfo().getRotationDegrees();
                        b = Fotos.girar(Fotos.abrir(new java.io.ByteArrayInputStream(jpg), Fotos.ORIGINAL), giro);
                    } catch (Exception e) { b = null; }
                    finally { foto.close(); }
                    if (b == null) { montar(reserva, cantosReserva, false); return; }
                    // acha a carta de novo na foto grande (a mão pode ter mexido um pouco desde a análise)
                    float[] c = Fotos.acharCantos(b);
                    montar(b, c != null ? c : cantosReserva, true);
                }
                @Override public void onError(ImageCaptureException e) { montar(reserva, cantosReserva, false); }
            });
        } catch (Exception e) { montar(reserva, cantosReserva, false); }
    }

    /**
     * Guarda a foto inteira (cache/solo/inteira.jpg, para editar depois sem perder nada) e a carta endireitada pelos
     * cantos, com folga em volta (cache/solo/foto.jpg). Avisa a página por window.soloFoto.
     */
    private void montar(Bitmap b, float[] cantos, boolean grande) {
        try {
            File d = arquivo().getParentFile();
            try (OutputStream out = new FileOutputStream(new File(d, "inteira.jpg"))) { b.compress(Bitmap.CompressFormat.JPEG, 93, out); }
            Bitmap carta = cantos != null && endireitar ? Fotos.endireitar(b, cantos, FOLGA, Fotos.ORIGINAL) : null;
            boolean endireitada = carta != null;
            if (carta == null) carta = b;
            try (OutputStream out = new FileOutputStream(arquivo())) { carta.compress(Bitmap.CompressFormat.JPEG, 93, out); }
            JSONObject o = new JSONObject().put("w", carta.getWidth()).put("h", carta.getHeight()).put("endireitada", endireitada)
                    .put("inteiraW", b.getWidth()).put("inteiraH", b.getHeight()).put("grande", grande);
            if (cantos != null) { JSONArray c = new JSONArray(); for (float x : cantos) c.put(Math.round(x * 10000) / 10000.0); o.put("cantos", c); }
            try (OutputStream out = new FileOutputStream(new File(d, "info.json"))) { out.write(o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            tela.js("window.soloFoto && window.soloFoto(" + JSONObject.quote(o.toString()) + ")");
        } catch (Exception e) {
            pausada = false;
            tela.js("window.soloErro && window.soloErro(" + JSONObject.quote("Não consegui tirar a foto: " + e.getMessage()) + ")");
        }
    }

    /** cantos na ordem TL, TR, BR, BL; distância entre o canto i e o j. */
    static float dist(float[] p, int i, int j) {
        float dx = p[2 * i] - p[2 * j], dy = p[2 * i + 1] - p[2 * j + 1];
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /** YUV_420_888 → NV21 → JPEG → Bitmap. */
    static Bitmap paraBitmap(ImageProxy img) {
        int w = img.getWidth(), h = img.getHeight();
        byte[] nv21 = new byte[w * h * 3 / 2];
        ImageProxy.PlaneProxy[] pl = img.getPlanes();
        ByteBuffer by = pl[0].getBuffer(), bu = pl[1].getBuffer(), bv = pl[2].getBuffer();
        int ry = pl[0].getRowStride(), py = pl[0].getPixelStride();
        int k = 0;
        for (int y = 0; y < h; y++) {
            if (py == 1) { by.position(y * ry); by.get(nv21, k, w); k += w; }
            else for (int x = 0; x < w; x++) nv21[k++] = by.get(y * ry + x * py);
        }
        int ru = pl[1].getRowStride(), pu = pl[1].getPixelStride(), rv = pl[2].getRowStride(), pv = pl[2].getPixelStride();
        for (int y = 0; y < h / 2; y++) for (int x = 0; x < w / 2; x++) {
            nv21[k++] = bv.get(y * rv + x * pv);
            nv21[k++] = bu.get(y * ru + x * pu);
        }
        YuvImage yuv = new YuvImage(nv21, ImageFormat.NV21, w, h, null);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        yuv.compressToJpeg(new Rect(0, 0, w, h), 95, out);
        byte[] j = out.toByteArray();
        return BitmapFactory.decodeByteArray(j, 0, j.length);
    }
}
