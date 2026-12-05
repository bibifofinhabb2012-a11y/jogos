package br.cenafalada.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Size;
import android.view.OrientationEventListener;
import android.view.Surface;

import androidx.camera.camera2.interop.Camera2CameraControl;
import androidx.camera.camera2.interop.CaptureRequestOptions;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.SurfaceOrientedMeteringPointFactory;
import androidx.camera.core.ExposureState;
import androidx.camera.core.ZoomState;
import android.hardware.camera2.CaptureRequest;
import android.util.Range;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import org.json.JSONObject;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Câmera (CameraX): grava vídeo com som e, ao mesmo tempo, olha uns quadros por segundo para guiar
 * o enquadramento sem internet: rostos (ML Kit), luz e inclinação do celular.
 * A página recebe window.guia(json) a cada ~0,4 s e decide o que falar ou vibrar.
 */
final class Gravador implements SensorEventListener {
    private final MainActivity tela;
    private ProcessCameraProvider provedor;
    private VideoCapture<Recorder> captura;
    private ImageAnalysis analise;
    private Recording gravacao;
    private File arquivo;
    private boolean frente;
    private long inicioGravacao;
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private FaceDetector rostos;
    private OrientationEventListener orientacao;
    private SensorManager sensores;
    private volatile float ax, ay, az;
    private volatile long ultimaAnalise;
    private Camera cam;
    /** ajustes da câmera (lanterna, zoom, exposicao, foco, brancos, forca) reaplicados a cada vez que a câmera liga */
    private final JSONObject ajustes = new JSONObject();
    /** estes exigem religar a câmera */
    private boolean estabilizar, sessenta, espelhar;
    private volatile boolean lanternaAuto, lanternaAcesa;
    private volatile float rostoX = -1, rostoY = -1;
    /** último quadro visto pela câmera, já de pé, para "descrever o que a câmera vê" */
    volatile Bitmap ultimoQuadro;

    Gravador(MainActivity tela) { this.tela = tela; }

    /** Liga a câmera (sem gravar ainda). Resposta: window.cameraPronta(erro), erro vazio se deu certo. */
    void abrir(boolean usarFrente, String qualidade) {
        frente = usarFrente;
        tela.runOnUiThread(() -> {
            try {
                ProcessCameraProvider.getInstance(tela).addListener(() -> {
                    try {
                        provedor = ProcessCameraProvider.getInstance(tela).get();
                        ligar(qualidade);
                        tela.js("window.cameraPronta && window.cameraPronta('')");
                    } catch (Exception e) {
                        tela.js("window.cameraPronta && window.cameraPronta(" + JSONObject.quote("Não consegui abrir a câmera: " + e.getMessage()) + ")");
                    }
                }, ContextCompat.getMainExecutor(tela));
            } catch (Exception e) {
                tela.js("window.cameraPronta && window.cameraPronta(" + JSONObject.quote("Não consegui abrir a câmera: " + e.getMessage()) + ")");
            }
        });
    }

    private void ligar(String qualidade) {
        provedor.unbindAll();
        Quality q = "4k".equals(qualidade) ? Quality.UHD : "720".equals(qualidade) ? Quality.HD : Quality.FHD;
        Recorder rec = new Recorder.Builder()
                .setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                .build();
        VideoCapture.Builder<Recorder> vb = new VideoCapture.Builder<>(rec);
        if (estabilizar) vb.setVideoStabilizationEnabled(true);
        if (sessenta) vb.setTargetFrameRate(new Range<>(60, 60));
        vb.setMirrorMode(espelhar ? androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY : androidx.camera.core.MirrorMode.MIRROR_MODE_OFF);
        captura = vb.build();
        analise = new ImageAnalysis.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setResolutionStrategy(new ResolutionStrategy(new Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                        .build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build();
        if (rostos == null) {
            rostos = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                    .setMinFaceSize(0.08f)
                    .build());
        }
        analise.setAnalyzer(fila, this::analisar);
        CameraSelector sel = frente ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            cam = provedor.bindToLifecycle(tela, sel, captura, analise);
        } catch (Exception e) {
            if (estabilizar || sessenta) {
                // o aparelho não aguentou com 60 quadros ou estabilização: tenta sem
                estabilizar = sessenta = false;
                tela.js("window.cameraAviso && window.cameraAviso('Este celular não aceitou 60 quadros ou estabilização junto com o resto; voltei ao normal.')");
                ligar(qualidade);
                return;
            }
            // alguns aparelhos não aguentam gravar e analisar juntos: grava sem guia
            provedor.unbindAll();
            analise = null;
            cam = provedor.bindToLifecycle(tela, sel, captura);
            tela.js("window.semGuia && window.semGuia()");
        }
        lanternaAcesa = false;
        aplicarTudo();
        acompanharGiro();
        if (sensores == null) {
            sensores = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
            Sensor s = sensores == null ? null : sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s != null) sensores.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
        }
    }

    /** O vídeo sai de pé ou deitado conforme o celular estava quando começou a gravar. */
    private void acompanharGiro() {
        if (orientacao != null) return;
        orientacao = new OrientationEventListener(tela) {
            @Override public void onOrientationChanged(int graus) {
                if (graus == ORIENTATION_UNKNOWN || gravacao != null) return;
                int r = graus >= 45 && graus < 135 ? Surface.ROTATION_270 : graus >= 135 && graus < 225 ? Surface.ROTATION_180
                        : graus >= 225 && graus < 315 ? Surface.ROTATION_90 : Surface.ROTATION_0;
                if (captura != null) captura.setTargetRotation(r);
                if (analise != null) analise.setTargetRotation(r);
            }
        };
        if (orientacao.canDetectOrientation()) orientacao.enable();
    }

    @SuppressLint("MissingPermission")
    String gravar() {
        if (captura == null) return "A câmera não está aberta.";
        if (gravacao != null) return "Já está gravando.";
        File pasta = new File(tela.getExternalFilesDir(null), "gravacoes");
        if (!pasta.exists() && !pasta.mkdirs()) pasta = tela.getFilesDir();
        arquivo = new File(pasta, "cena-" + System.currentTimeMillis() + ".mp4");
        try {
            gravacao = captura.getOutput()
                    .prepareRecording(tela, new FileOutputOptions.Builder(arquivo).build())
                    .withAudioEnabled()
                    .start(ContextCompat.getMainExecutor(tela), this::evento);
            inicioGravacao = System.currentTimeMillis();
            if (orientacao != null) orientacao.disable();
            return "";
        } catch (Exception e) {
            gravacao = null;
            return "Não consegui começar a gravar: " + e.getMessage();
        }
    }

    private void evento(VideoRecordEvent ev) {
        if (ev instanceof VideoRecordEvent.Start) tela.js("window.gravacaoComecou && window.gravacaoComecou()");
        else if (ev instanceof VideoRecordEvent.Finalize) {
            VideoRecordEvent.Finalize f = (VideoRecordEvent.Finalize) ev;
            gravacao = null;
            if (orientacao != null && orientacao.canDetectOrientation()) orientacao.enable();
            File a = arquivo;
            String erro = "";
            if (f.hasError() && f.getError() != VideoRecordEvent.Finalize.ERROR_NONE) {
                // alguns erros (pouco espaço, duração) ainda deixam um arquivo usável
                erro = "Erro " + f.getError() + (f.getCause() != null ? ": " + f.getCause().getMessage() : "");
            }
            JSONObject o = new JSONObject();
            try {
                if (a != null && a.exists() && a.length() > 0) {
                    o = Midia.info(tela, android.net.Uri.fromFile(a));
                    o.put("uri", a.getAbsolutePath()).put("nome", a.getName());
                }
                if (porBloqueio) { o.put("bloqueio", true); erro = ""; }
                o.put("erro", erro);
            } catch (Exception e) {
                try { o.put("erro", erro.isEmpty() ? "O arquivo gravado não abriu: " + e.getMessage() : erro); } catch (Exception ignorado) { /* nada */ }
            }
            porBloqueio = false;
            tela.js("window.gravacaoTerminou && window.gravacaoTerminou(" + JSONObject.quote(o.toString()) + ")");
        }
    }

    void pausar() { if (gravacao != null) gravacao.pause(); }

    void continuar() { if (gravacao != null) gravacao.resume(); }

    void parar() { if (gravacao != null) gravacao.stop(); }

    long tempo() { return gravacao == null ? 0 : System.currentTimeMillis() - inicioGravacao; }

    private volatile boolean porBloqueio;

    /** Tela bloqueada: para a gravação (o clipe é guardado e marcado) e solta a câmera. */
    void fecharPorBloqueio() {
        if (gravacao != null) porBloqueio = true;
        fechar();
    }

    void fechar() {
        tela.runOnUiThread(() -> {
            if (gravacao != null) { gravacao.stop(); gravacao = null; }
            if (provedor != null) provedor.unbindAll();
            captura = null; analise = null; ultimoQuadro = null; cam = null;
            if (orientacao != null) { orientacao.disable(); orientacao = null; }
            if (sensores != null) { sensores.unregisterListener(this); sensores = null; }
        });
    }

    // ---------- Guia de enquadramento ----------

    private void analisar(ImageProxy img) {
        try {
            long agora = System.currentTimeMillis();
            if (agora - ultimaAnalise < 400) return;
            ultimaAnalise = agora;
            int rot = img.getImageInfo().getRotationDegrees();
            Bitmap b = img.toBitmap();
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            }
            ultimoQuadro = b;
            JSONObject g = new JSONObject();
            int luz = Analise.luz(b);
            g.put("luz", luz);
            if (lanternaAuto && !lanternaAcesa && luz < 40 && cam != null && cam.getCameraInfo().hasFlashUnit()) {
                lanternaAcesa = true;
                tela.runOnUiThread(() -> { if (cam != null) cam.getCameraControl().enableTorch(true); });
                tela.js("window.cameraAviso && window.cameraAviso('Escuro: liguei a lanterna.')");
            }
            List<Face> fs = Tasks.await(rostos.process(InputImage.fromBitmap(b, 0)));
            g.put("rostos", fs.size());
            Face maior = null;
            for (Face f : fs) if (maior == null || area(f.getBoundingBox()) > area(maior.getBoundingBox())) maior = f;
            if (maior != null) {
                Rect r = maior.getBoundingBox();
                rostoX = r.exactCenterX() / b.getWidth(); rostoY = r.exactCenterY() / b.getHeight();
                g.put("x", r.exactCenterX() / b.getWidth()).put("y", r.exactCenterY() / b.getHeight())
                        .put("tamanho", (double) r.width() / b.getWidth());
                Float sorriso = maior.getSmilingProbability();
                if (sorriso != null) g.put("sorriso", sorriso);
            }
            // inclinação: ângulo da gravidade em relação ao lado de pé ou deitado mais próximo
            double graus = Math.toDegrees(Math.atan2(ax, ay));
            double desvio = graus - 90 * Math.round(graus / 90);
            g.put("desvio", Math.round(desvio)).put("deitado", Math.abs(az) > 8.0)
                    .put("frente", frente).put("gravando", gravacao != null).put("tempo", tempo());
            tela.js("window.guia && window.guia(" + g + ")");
        } catch (Exception e) {
            // quadro ruim: espera o próximo
        } finally {
            img.close();
        }
    }

    // ---------- Ajustes da câmera ----------

    /** O que esta câmera oferece: {flash, forcaMax, zoomMin, zoomMax, evMin, evMax, estabilizacao, sessenta, frente}. */
    String opcoes() {
        JSONObject o = new JSONObject();
        try {
            Camera c = cam;
            if (c == null) return "{}";
            androidx.camera.core.CameraInfo ci = c.getCameraInfo();
            o.put("flash", ci.hasFlashUnit()).put("frente", frente);
            o.put("forcaMax", ci.isTorchStrengthSupported() ? ci.getMaxTorchStrengthLevel() : 0);
            ZoomState z = ci.getZoomState().getValue();
            if (z != null) o.put("zoomMin", z.getMinZoomRatio()).put("zoomMax", z.getMaxZoomRatio());
            ExposureState ex = ci.getExposureState();
            if (ex.isExposureCompensationSupported()) {
                float passo = ex.getExposureCompensationStep().floatValue();
                o.put("evMin", ex.getExposureCompensationRange().getLower() * passo).put("evMax", ex.getExposureCompensationRange().getUpper() * passo);
            }
            boolean est = false;
            try { est = Recorder.getVideoCapabilities(ci).isStabilizationSupported(); } catch (Throwable t) { /* versão antiga */ }
            o.put("estabilizacao", est);
            boolean s60 = false;
            for (Range<Integer> r : ci.getSupportedFrameRateRanges()) if (r.getUpper() >= 60) s60 = true;
            o.put("sessenta", s60).put("foco", true).put("brancos", true).put("gravacao", true);
        } catch (Exception e) { /* parcial */ }
        return o.toString();
    }

    /** Ajustes que pedem religar a câmera. Valem na próxima abertura. */
    void configurar(String json) {
        try {
            JSONObject o = new JSONObject(json);
            estabilizar = o.optBoolean("estabilizacao");
            sessenta = o.optBoolean("sessenta");
            espelhar = o.optBoolean("espelhar");
        } catch (Exception e) { /* nada */ }
    }

    void ajustar(String nome, String valor) {
        tela.runOnUiThread(() -> {
            try { ajustes.put(nome, valor); } catch (Exception e) { /* nada */ }
            aplicar(nome, valor);
        });
    }

    private void aplicarTudo() {
        java.util.Iterator<String> k = ajustes.keys();
        while (k.hasNext()) { String n = k.next(); aplicar(n, ajustes.optString(n)); }
    }

    @SuppressWarnings("unchecked")
    @androidx.annotation.OptIn(markerClass = androidx.camera.camera2.interop.ExperimentalCamera2Interop.class)
    private void aplicar(String nome, String valor) {
        Camera c = cam;
        if (c == null) return;
        androidx.camera.core.CameraControl cc = c.getCameraControl();
        try {
            switch (nome) {
                case "lanterna":
                    lanternaAuto = "auto".equals(valor);
                    if (!c.getCameraInfo().hasFlashUnit()) break;
                    lanternaAcesa = "ligada".equals(valor);
                    cc.enableTorch(lanternaAcesa);
                    break;
                case "forca":
                    if (c.getCameraInfo().isTorchStrengthSupported())
                        cc.setTorchStrengthLevel(Math.max(1, Math.min(c.getCameraInfo().getMaxTorchStrengthLevel(), Integer.parseInt(valor))));
                    break;
                case "zoom": cc.setZoomRatio(Float.parseFloat(valor)); break;
                case "exposicao": {
                    ExposureState ex = c.getCameraInfo().getExposureState();
                    if (!ex.isExposureCompensationSupported()) break;
                    int idx = Math.round(Float.parseFloat(valor) / ex.getExposureCompensationStep().floatValue());
                    Range<Integer> r = ex.getExposureCompensationRange();
                    cc.setExposureCompensationIndex(Math.max(r.getLower(), Math.min(r.getUpper(), idx)));
                    break;
                }
                case "foco": {
                    if ("auto".equals(valor)) { cc.cancelFocusAndMetering(); break; }
                    float x = 0.5f, y = 0.5f;
                    if ("rosto".equals(valor) && rostoX >= 0) { x = rostoX; y = rostoY; }
                    MeteringPoint pt = new SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(x, y);
                    FocusMeteringAction.Builder fb = new FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AF | FocusMeteringAction.FLAG_AE | FocusMeteringAction.FLAG_AWB);
                    if ("travar".equals(valor)) fb.disableAutoCancel();
                    else fb.setAutoCancelDuration(5, java.util.concurrent.TimeUnit.SECONDS);
                    cc.startFocusAndMetering(fb.build());
                    break;
                }
                case "brancos": {
                    int modo;
                    switch (valor) {
                        case "incandescente": modo = CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT; break;
                        case "fluorescente": modo = CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT; break;
                        case "dia": modo = CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT; break;
                        case "nublado": modo = CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT; break;
                        default: modo = CaptureRequest.CONTROL_AWB_MODE_AUTO; break;
                    }
                    Camera2CameraControl.from(cc).addCaptureRequestOptions(new CaptureRequestOptions.Builder()
                            .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, modo).build());
                    break;
                }
                default: break;
            }
        } catch (Exception e) { /* ajuste não aceito por este aparelho */ }
    }

    private static int area(Rect r) { return r.width() * r.height(); }

    @Override public void onSensorChanged(SensorEvent e) { ax = e.values[0]; ay = e.values[1]; az = e.values[2]; }

    @Override public void onAccuracyChanged(Sensor s, int a) { }
}
