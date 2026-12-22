package br.cenafalada.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.pedro.common.ConnectChecker;
import com.pedro.encoder.input.gl.render.filters.BaseFilterRender;
import com.pedro.encoder.input.gl.render.filters.BrightnessFilterRender;
import com.pedro.encoder.input.gl.render.filters.GreyScaleFilterRender;
import com.pedro.encoder.input.gl.render.filters.NoFilterRender;
import com.pedro.encoder.input.gl.render.filters.SaturationFilterRender;
import com.pedro.encoder.input.gl.render.filters.SepiaFilterRender;
import com.pedro.encoder.input.gl.render.filters.TemperatureFilterRender;
import com.pedro.encoder.input.sources.audio.MicrophoneSource;
import com.pedro.encoder.input.sources.video.Camera2Source;
import com.pedro.encoder.input.video.CameraHelper;
import com.pedro.library.base.recording.RecordController;
import com.pedro.library.multiple.MultiStream;
import com.pedro.library.util.BitrateAdapter;
import com.pedro.library.util.streamclient.StreamBaseClient;
import com.pedro.library.multiple.MultiType;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Live: a mesma câmera e o mesmo microfone mandados para uma ou mais redes ao mesmo tempo (RTMP/RTMPS),
 * com cópia gravada no celular, guia de enquadramento durante a live, reconexão e ajuste da qualidade.
 * Avisos para a página: window.aoVivoEvento(json), window.aoVivoTaxa(kbps), window.guia(json),
 * window.aoVivoTerminou(json da cópia ou {}).
 */
final class AoVivo implements SensorEventListener {
    private final MainActivity tela;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private MultiStream s;
    private Camera2Source camera;
    private MicrophoneSource mic;
    private BitrateAdapter adaptador;
    private String[] nomes = new String[0];
    private String[] urls = new String[0];
    private String[] estados = new String[0];
    private long[] taxas = new long[0];
    private int taxaAtual, taxaMax;
    private long inicio;
    private boolean frente, analisando;
    /** a página quer a imagem da live na tela */
    private boolean imagemPedida;
    private JSONObject ajustes = new JSONObject();
    private volatile boolean lanternaAuto, lanternaAcesa;
    private File copia;
    private FaceDetector rostos;
    private SensorManager sensores;
    private volatile float ax, ay, az;

    AoVivo(MainActivity tela) { this.tela = tela; }

    boolean ativo() { return s != null; }

    /**
     * pedido: {destinos:[{nome, url}], emPe, qualidade ("480"|"720"|"1080"), frente, copia, filtro}
     */
    void comecar(String json) {
        h.post(() -> {
            try {
                if (s != null) throw new Exception("A live já está no ar.");
                JSONObject p = new JSONObject(json);
                JSONArray ds = p.getJSONArray("destinos");
                if (ds.length() == 0) throw new Exception("Escolha pelo menos uma rede.");
                int n = ds.length();
                nomes = new String[n]; urls = new String[n]; estados = new String[n]; taxas = new long[n];
                ConnectChecker[] checkers = new ConnectChecker[n];
                for (int i = 0; i < n; i++) {
                    JSONObject d = ds.getJSONObject(i);
                    nomes[i] = d.getString("nome"); urls[i] = d.getString("url"); estados[i] = "esperando";
                    checkers[i] = checker(i);
                }
                camera = new Camera2Source(tela);
                mic = new MicrophoneSource();
                s = new MultiStream(tela, checkers, null, null, null, camera, mic);
                int w, hh;
                switch (p.optString("qualidade", "720")) {
                    case "480": w = 854; hh = 480; taxaMax = 1_200_000; break;
                    case "1080": w = 1920; hh = 1080; taxaMax = 4_500_000; break;
                    default: w = 1280; hh = 720; taxaMax = 2_500_000; break;
                }
                frente = p.optBoolean("frente");
                if (frente && camera.getCameraFacing() != CameraHelper.Facing.FRONT) camera.switchCamera();
                boolean emPe = p.optBoolean("emPe", true);
                if (!s.prepareVideo(w, hh, taxaMax, 30, 2, emPe ? 90 : 0))
                    throw new Exception("Este celular não aceitou gravar vídeo nesse tamanho. Tente uma qualidade menor.");
                if (emPe) tela.palco.tamanhoLive(hh, w); else tela.palco.tamanhoLive(w, hh);
                if (!s.prepareAudio(44100, true, 128_000))
                    throw new Exception("Não consegui abrir o microfone. Outro app deve estar usando: feche e tente de novo, ou confira a permissão do microfone nas configurações.");
                taxaAtual = taxaMax;
                adaptador = new BitrateAdapter(b -> {
                    taxaAtual = b;
                    if (s != null) s.setVideoBitrateOnFly(b);
                    tela.js("window.aoVivoTaxa && window.aoVivoTaxa(" + (b / 1000) + ")");
                });
                adaptador.setMaxBitrate(taxaMax);
                filtro(p.optString("filtro", "nenhum"));
                inicio = System.currentTimeMillis();
                for (int i = 0; i < n; i++) {
                    StreamBaseClient c = s.getStreamClient(MultiType.RTMP, i);
                    c.setReTries(30);
                    s.startStream(MultiType.RTMP, i, urls[i]);
                }
                if (imagemPedida) h.postDelayed(() -> tentarImagem(0), 500);
                if (p.optBoolean("copia", true)) {
                    File pasta = tela.getExternalFilesDir(null);
                    copia = new File(pasta, "live-" + System.currentTimeMillis() + ".mp4");
                    try {
                        s.startRecord(copia.getAbsolutePath(), null, new RecordController.Listener() {
                            @Override public void onStatusChange(RecordController.Status st) { }
                        });
                    } catch (Exception e) { copia = null; aviso("", "copia", "Não consegui guardar a cópia no celular; a live segue."); }
                }
                ligarGuia();
                JSONObject aj = p.optJSONObject("ajustes");
                ajustes = aj != null ? aj : new JSONObject();
                h.postDelayed(this::aplicarTudo, 2500);
            } catch (Exception e) {
                String m = String.valueOf(e.getMessage());
                soltar();
                aviso("", "erro", m);
            }
        });
    }

    private ConnectChecker checker(int i) {
        return new ConnectChecker() {
            @Override public void onConnectionStarted(String url) { mudar(i, "conectando", ""); }
            @Override public void onConnectionSuccess() {
                mudar(i, "no ar", "");
            }
            @Override public void onConnectionFailed(String motivo) {
                h.post(() -> {
                    if (s == null) return;
                    StreamBaseClient c = s.getStreamClient(MultiType.RTMP, i);
                    if (c.reTry(5000, motivo)) mudar(i, "reconectando", motivo);
                    else { mudar(i, "caiu", motivo); pararSeNinguem(); }
                });
            }
            @Override public void onNewBitrate(long b) {
                if (i < taxas.length) taxas[i] = b;
                h.post(() -> {
                    if (s == null || adaptador == null) return;
                    adaptador.adaptBitrate(b, s.getStreamClient(MultiType.RTMP, i).hasCongestion());
                });
            }
            @Override public void onDisconnect() { if (!"caiu".equals(estados[i]) && !"chave recusada".equals(estados[i])) mudar(i, "desconectado", ""); }
            @Override public void onAuthError() {
                mudar(i, "chave recusada", "");
                h.post(() -> { if (s != null) { try { s.getStreamClient(MultiType.RTMP, i).setReTries(0); s.stopStream(MultiType.RTMP, i); } catch (Exception e) { /* nada */ } pararSeNinguem(); } });
            }
            @Override public void onAuthSuccess() { }
        };
    }

    private void mudar(int i, String estado, String motivo) {
        if (i >= estados.length) return;
        boolean repetido = estado.equals(estados[i]) && !"reconectando".equals(estado);
        estados[i] = estado;
        if (repetido) return;
        aviso(nomes[i], estado, motivo);
    }

    private void aviso(String nome, String estado, String motivo) {
        try {
            JSONObject o = new JSONObject().put("rede", nome).put("estado", estado).put("motivo", motivo == null ? "" : motivo);
            tela.js("window.aoVivoEvento && window.aoVivoEvento(" + o + ")");
        } catch (Exception e) { /* nada */ }
    }

    private void pararSeNinguem() {
        for (String e : estados) if (!"caiu".equals(e) && !"chave recusada".equals(e)) return;
        aviso("", "todas caíram", "");
        parar();
    }

    /** Estado para "Como está a live". */
    String estado() {
        try {
            JSONObject o = new JSONObject().put("ativo", s != null);
            if (s == null) return o.toString();
            o.put("tempo", System.currentTimeMillis() - inicio).put("taxa", taxaAtual / 1000).put("taxaMax", taxaMax / 1000)
                    .put("mudo", mic != null && mic.isMuted()).put("copia", copia != null);
            JSONArray ds = new JSONArray();
            for (int i = 0; i < nomes.length; i++) {
                StreamBaseClient c = s.getStreamClient(MultiType.RTMP, i);
                ds.put(new JSONObject().put("rede", nomes[i]).put("estado", estados[i]).put("enviando", taxas[i] / 1000)
                        .put("perdidos", c.getDroppedVideoFrames()));
            }
            o.put("destinos", ds);
            return o.toString();
        } catch (Exception e) { return "{\"ativo\":false}"; }
    }

    void mudo(boolean m) { h.post(() -> { if (mic != null) { if (m) mic.mute(); else mic.unMute(); } }); }

    void trocarCamera() {
        h.post(() -> {
            if (camera == null) return;
            camera.switchCamera();
            frente = camera.getCameraFacing() == CameraHelper.Facing.FRONT;
            lanternaAcesa = false;
            h.postDelayed(this::aplicarTudo, 1500);
        });
    }

    // ---------- Ajustes da câmera na live ----------

    private android.hardware.camera2.CameraCharacteristics caracteristicas() {
        try {
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) tela.getSystemService(Context.CAMERA_SERVICE);
            return cm.getCameraCharacteristics(camera.getCurrentCameraId());
        } catch (Exception e) { return null; }
    }

    String opcoes() {
        JSONObject o = new JSONObject();
        try {
            if (camera == null) return "{}";
            android.hardware.camera2.CameraCharacteristics c = caracteristicas();
            o.put("frente", frente).put("foco", true).put("brancos", true).put("gravacao", false).put("forcaMax", 0).put("sessenta", false);
            if (c != null) {
                Boolean fl = c.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                o.put("flash", fl != null && fl);
                android.util.Range<Integer> r = c.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
                android.util.Rational passo = c.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
                if (r != null && passo != null && r.getUpper() > r.getLower())
                    o.put("evMin", r.getLower() * passo.floatValue()).put("evMax", r.getUpper() * passo.floatValue());
                int[] est = c.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
                boolean temEst = false;
                if (est != null) for (int m : est) if (m != android.hardware.camera2.CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF) temEst = true;
                o.put("estabilizacao", temEst);
            }
            android.util.Range<Float> z = camera.getZoomRange();
            o.put("zoomMin", z.getLower()).put("zoomMax", z.getUpper());
        } catch (Exception e) { /* parcial */ }
        return o.toString();
    }

    void ajustar(String nome, String valor) {
        h.post(() -> {
            try { ajustes.put(nome, valor); } catch (Exception e) { /* nada */ }
            aplicar(nome, valor);
        });
    }

    private void aplicarTudo() {
        java.util.Iterator<String> k = ajustes.keys();
        while (k.hasNext()) { String n = k.next(); aplicar(n, ajustes.optString(n)); }
    }

    private void aplicar(String nome, String valor) {
        if (camera == null || !camera.isRunning()) return;
        try {
            switch (nome) {
                case "lanterna":
                    lanternaAuto = "auto".equals(valor);
                    lanternaAcesa = "ligada".equals(valor);
                    if (lanternaAcesa) camera.enableLantern(); else camera.disableLantern();
                    break;
                case "zoom": camera.setZoom(Float.parseFloat(valor)); break;
                case "exposicao": {
                    android.hardware.camera2.CameraCharacteristics c = caracteristicas();
                    android.util.Rational passo = c == null ? null : c.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
                    if (passo == null || passo.floatValue() <= 0) break;
                    camera.setExposure(Math.round(Float.parseFloat(valor) / passo.floatValue()));
                    break;
                }
                case "foco":
                    if ("auto".equals(valor)) camera.enableAutoFocus(); else camera.disableAutoFocus();
                    break;
                case "brancos": {
                    int modo;
                    switch (valor) {
                        case "incandescente": modo = android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT; break;
                        case "fluorescente": modo = android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT; break;
                        case "dia": modo = android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT; break;
                        case "nublado": modo = android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT; break;
                        default: modo = android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_AUTO; break;
                    }
                    camera.enableAutoWhiteBalance(modo);
                    break;
                }
                case "estabilizacao":
                    if ("sim".equals(valor)) camera.enableVideoStabilization(); else camera.disableVideoStabilization();
                    break;
                default: break;
            }
        } catch (Exception e) { /* ajuste não aceito por este aparelho */ }
    }

    boolean lanterna() {
        if (camera == null) return false;
        try {
            if (camera.isLanternEnabled()) { camera.disableLantern(); return false; }
            camera.enableLantern();
            return camera.isLanternEnabled();
        } catch (Exception e) { return false; }
    }

    void filtro(String nome) {
        h.post(() -> {
            if (s == null) return;
            BaseFilterRender f;
            switch (nome) {
                case "pb": f = new GreyScaleFilterRender(); break;
                case "sepia": f = new SepiaFilterRender(); break;
                case "quente": { TemperatureFilterRender t = new TemperatureFilterRender(); t.setTemperature(0.4f); f = t; break; }
                case "frio": { TemperatureFilterRender t = new TemperatureFilterRender(); t.setTemperature(-0.4f); f = t; break; }
                case "vivo": { SaturationFilterRender t = new SaturationFilterRender(); t.setSaturation(0.5f); f = t; break; }
                case "suave": { SaturationFilterRender t = new SaturationFilterRender(); t.setSaturation(-0.4f); f = t; break; }
                case "claro": { BrightnessFilterRender t = new BrightnessFilterRender(); t.setBrightness(0.15f); f = t; break; }
                default: f = new NoFilterRender(); break;
            }
            try { s.getGlInterface().setFilter(f); } catch (Exception e) { /* sem filtro */ }
        });
    }

    // ---------- Imagem da live na tela ----------

    /** Liga ou desliga a imagem da live no quadro. Espera o quadro estar pronto (até uns 5 s). */
    void mostrarImagem(boolean sim) {
        imagemPedida = sim;
        h.post(() -> tentarImagem(0));
    }

    private void tentarImagem(int vez) {
        if (s == null) return;
        try {
            if (!imagemPedida) { if (s.isOnPreview()) s.stopPreview(); return; }
            if (s.isOnPreview()) return;
            android.view.TextureView v = tela.palco.live;
            if (v.isAvailable() && v.getSurfaceTexture() != null) s.startPreview(v.getSurfaceTexture(), Math.max(2, v.getWidth()), Math.max(2, v.getHeight()));
            else if (vez < 25) h.postDelayed(() -> tentarImagem(vez + 1), 200);
        } catch (Exception e) { /* a live segue sem imagem na tela */ }
    }

    void focarEm(float x, float y) {
        if (camera == null) return;
        try {
            android.view.View v = tela.palco.live;
            long t = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent ev = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x * v.getWidth(), y * v.getHeight(), 0);
            camera.tapToFocus(v, ev);
            ev.recycle();
        } catch (Exception e) { /* sem foco por toque */ }
    }

    float zoomAgora() {
        try { return camera == null ? 1f : camera.getZoom(); } catch (Exception e) { return 1f; }
    }

    void parar() {
        h.post(() -> {
            if (s == null) return;
            String caminho = copia != null ? copia.getAbsolutePath() : null;
            try { if (s.isRecording()) s.stopRecord(); } catch (Exception e) { /* nada */ }
            soltar();
            final long dur = System.currentTimeMillis() - inicio;
            // espera o arquivo fechar antes de ler a duração
            h.postDelayed(() -> {
                JSONObject o = new JSONObject();
                try {
                    o.put("tempo", dur);
                    if (caminho != null && new File(caminho).length() > 0) {
                        o = Midia.info(tela, Midia.uri(caminho));
                        o.put("tempo", dur).put("uri", caminho).put("nome", new File(caminho).getName());
                    }
                } catch (Exception e) { /* cópia ilegível */ }
                tela.js("window.aoVivoTerminou && window.aoVivoTerminou(" + o + ")");
            }, 800);
        });
    }

    private void soltar() {
        analisando = false;
        if (sensores != null) { sensores.unregisterListener(this); sensores = null; }
        if (s != null) {
            try { if (s.isOnPreview()) s.stopPreview(); } catch (Exception e) { /* nada */ }
            for (int i = 0; i < nomes.length; i++) {
                try { s.getStreamClient(MultiType.RTMP, i).setReTries(0); } catch (Exception e) { /* nada */ }
            }
            for (int i = 0; i < nomes.length; i++) {
                try { s.stopStream(MultiType.RTMP, i); } catch (Exception e) { /* nada */ }
            }
            try { if (s.isStreaming()) s.stopStream(); } catch (Exception e) { /* nada */ }
            try { s.release(); } catch (Exception e) { /* nada */ }
        }
        s = null; camera = null; mic = null; adaptador = null;
        tela.gravador.ultimoQuadro = null;
    }

    // ---------- Guia de enquadramento durante a live ----------

    private void ligarGuia() {
        if (rostos == null) rostos = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build());
        sensores = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
        if (sensores != null) {
            Sensor a = sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (a != null) sensores.registerListener(this, a, SensorManager.SENSOR_DELAY_UI);
        }
        analisando = true;
        h.postDelayed(this::pedirQuadro, 1500);
    }

    private void pedirQuadro() {
        if (!analisando || s == null) return;
        try {
            s.getGlInterface().takePhoto(b -> fila.execute(() -> analisar(b)));
        } catch (Exception e) { /* tenta de novo */ }
        h.postDelayed(this::pedirQuadro, 600);
    }

    private void analisar(Bitmap original) {
        try {
            if (original == null) return;
            Bitmap b = Midia.reduzir(original, 640);
            tela.gravador.ultimoQuadro = b;
            JSONObject g = new JSONObject();
            int luz = Analise.luz(b);
            g.put("luz", luz);
            if (lanternaAuto && !lanternaAcesa && luz < 40 && !frente) {
                lanternaAcesa = true;
                h.post(() -> { if (camera != null) camera.enableLantern(); });
                tela.js("window.cameraAviso && window.cameraAviso('Escuro: liguei a lanterna.')");
            }
            List<Face> fs = Tasks.await(rostos.process(InputImage.fromBitmap(b, 0)));
            g.put("rostos", fs.size());
            Face maior = null;
            for (Face f : fs) if (maior == null || area(f.getBoundingBox()) > area(maior.getBoundingBox())) maior = f;
            if (maior != null) {
                Rect r = maior.getBoundingBox();
                g.put("x", r.exactCenterX() / b.getWidth()).put("y", r.exactCenterY() / b.getHeight())
                        .put("tamanho", (double) r.width() / b.getWidth());
                Float sorriso = maior.getSmilingProbability();
                if (sorriso != null) g.put("sorriso", sorriso);
            }
            double graus = Math.toDegrees(Math.atan2(ax, ay));
            double desvio = graus - 90 * Math.round(graus / 90);
            g.put("desvio", Math.round(desvio)).put("deitado", Math.abs(az) > 8.0)
                    .put("frente", frente).put("gravando", true).put("aoVivo", true)
                    .put("tempo", System.currentTimeMillis() - inicio);
            tela.js("window.guia && window.guia(" + g + ")");
        } catch (Exception e) {
            // quadro ruim: espera o próximo
        }
    }

    private static int area(Rect r) { return r.width() * r.height(); }

    @Override public void onSensorChanged(SensorEvent e) { ax = e.values[0]; ay = e.values[1]; az = e.values[2]; }

    @Override public void onAccuracyChanged(Sensor sensor, int a) { }
}
