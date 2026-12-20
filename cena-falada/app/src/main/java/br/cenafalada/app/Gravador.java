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
import android.graphics.ImageFormat;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.camera.core.CameraState;
import androidx.camera.core.Preview;
import androidx.camera.core.UseCase;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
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
    /** modo foto: no lugar do vídeo, tira fotos (ImageCapture) */
    private boolean modoFoto;
    /** modo webcam: sem gravar; cada imagem da análise (YUV, 16:9) vai para o computador pelo Webcam */
    private boolean modoWebcam;
    private androidx.camera.core.ImageCapture fotoCaptura;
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

    // ---------- câmera que abre mas não manda imagem ----------
    // Alguns aparelhos aceitam a combinação (vídeo + análise) e depois não entregam nenhum quadro.
    // A vigia confere 4,5 s depois de abrir; sem quadro, tenta jeitos mais simples e guarda o que deu certo:
    // modo 0: vídeo na qualidade pedida + análise RGBA; 1: vídeo 720p + análise YUV (o formato nativo);
    // 2: igual ao 1 com uma prévia invisível (alguns aparelhos só ligam a câmera de verdade com prévia).
    private volatile int quadros;
    private volatile String erroAnalise = "", erroCamera = "";
    private int modoSeguro = -1;
    private String qualidadeAtual = "1080";
    private ImageReader leitorPrevia;
    private final Handler mao = new Handler(Looper.getMainLooper());
    private final Runnable vigia = this::conferirQuadros;
    private Camera camVigiada;
    /** imagem da câmera na tela (para quem enxerga); desligada, nada vai para a tela */
    private boolean comImagem;
    /** este aparelho não aguentou a imagem na tela junto com a gravação e o guia */
    private boolean imagemRecusada;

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
        mao.removeCallbacks(vigia);
        soltarPrevia();
        if (camVigiada != null) { camVigiada.getCameraInfo().getCameraState().removeObservers(tela); camVigiada = null; }
        if (modoSeguro < 0) modoSeguro = tela.getSharedPreferences("camera", Context.MODE_PRIVATE).getInt("modoSeguro", 0);
        qualidadeAtual = qualidade;
        quadros = 0; erroAnalise = ""; erroCamera = ""; ultimoQuadro = null;
        Quality q = "4k".equals(qualidade) ? Quality.UHD : "720".equals(qualidade) ? Quality.HD : Quality.FHD;
        if (modoSeguro >= 1) q = Quality.HD;
        Recorder rec = new Recorder.Builder()
                .setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                .build();
        VideoCapture.Builder<Recorder> vb = new VideoCapture.Builder<>(rec);
        if (estabilizar) vb.setVideoStabilizationEnabled(true);
        if (sessenta) vb.setTargetFrameRate(new Range<>(60, 60));
        vb.setMirrorMode(espelhar ? androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY : androidx.camera.core.MirrorMode.MIRROR_MODE_OFF);
        captura = modoFoto || modoWebcam ? null : vb.build();
        fotoCaptura = null;
        if (modoFoto && !modoWebcam) {
            fotoCaptura = new androidx.camera.core.ImageCapture.Builder()
                    .setCaptureMode(androidx.camera.core.ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setFlashMode(flashDaFoto())
                    .build();
        }
        ResolutionSelector.Builder rs = new ResolutionSelector.Builder();
        if (modoWebcam) {
            Size alvo = "1080".equals(qualidade) ? new Size(1920, 1080) : "480".equals(qualidade) ? new Size(854, 480) : new Size(1280, 720);
            rs.setAspectRatioStrategy(androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
              .setResolutionStrategy(new ResolutionStrategy(alvo, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER));
        } else {
            rs.setResolutionStrategy(new ResolutionStrategy(new Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER));
        }
        analise = new ImageAnalysis.Builder()
                .setResolutionSelector(rs.build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(modoSeguro >= 1 || modoWebcam ? ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888 : ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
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
        boolean naTela = comImagem && !imagemRecusada;
        // na webcam, sempre com prévia (mesmo invisível): é a combinação mais garantida (prévia + análise)
        Preview previa = naTela ? previaNaTela() : modoSeguro >= 2 || modoWebcam ? previaInvisivel() : null;
        try {
            cam = provedor.bindToLifecycle(tela, sel, casos(previa, principal(), analise));
        } catch (Exception e) {
            if (naTela) {
                // três usos ao mesmo tempo foi demais: grava e guia sem a imagem na tela
                imagemRecusada = true;
                tela.js("window.imagemRecusada && window.imagemRecusada()");
                ligar(qualidade);
                return;
            }
            if (modoWebcam) throw new RuntimeException(e.getMessage(), e);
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
            cam = provedor.bindToLifecycle(tela, sel, casos(previa, principal(), null));
            tela.js("window.semGuia && window.semGuia()");
        }
        vigiarCamera();
        lanternaAcesa = false;
        aplicarTudo();
        acompanharGiro();
        if (sensores == null) {
            sensores = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
            Sensor s = sensores == null ? null : sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s != null) sensores.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
        }
    }

    private UseCase principal() { return modoFoto ? fotoCaptura : captura; }

    private int flashDaFoto() {
        String l = ajustes.optString("lanterna", "desligada");
        return "auto".equals(l) ? androidx.camera.core.ImageCapture.FLASH_MODE_AUTO
                : "ligada".equals(l) ? androidx.camera.core.ImageCapture.FLASH_MODE_ON : androidx.camera.core.ImageCapture.FLASH_MODE_OFF;
    }

    /** Tira uma foto (modo foto). Resposta: window.fotoTirada(json {caminho, largura, altura, galeria, erro}). */
    void tirarFoto() {
        if (fotoCaptura == null) { tela.js("window.fotoTirada && window.fotoTirada(" + JSONObject.quote("{\"erro\":\"A câmera de fotos não está aberta.\"}") + ")"); return; }
        File pasta = new File(tela.getExternalFilesDir(null), "fotos");
        if (!pasta.exists() && !pasta.mkdirs()) pasta = tela.getFilesDir();
        File f = new File(pasta, "foto-" + System.currentTimeMillis() + ".jpg");
        androidx.camera.core.ImageCapture.Metadata md = new androidx.camera.core.ImageCapture.Metadata();
        md.setReversedHorizontal(frente && espelhar);
        androidx.camera.core.ImageCapture.OutputFileOptions op = new androidx.camera.core.ImageCapture.OutputFileOptions.Builder(f).setMetadata(md).build();
        fotoCaptura.takePicture(op, fila, new androidx.camera.core.ImageCapture.OnImageSavedCallback() {
            @Override public void onImageSaved(androidx.camera.core.ImageCapture.OutputFileResults r) {
                JSONObject o = new JSONObject();
                try {
                    int[] t = Foto.tamanho(tela, f.getAbsolutePath());
                    o.put("caminho", f.getAbsolutePath()).put("nome", f.getName()).put("largura", t[0]).put("altura", t[1]);
                    // com estilo de câmera, a cópia da galeria já sai com ele; a original fica no app, sem mudar
                    String estilo = ajustes.optString("estilo", "nenhum");
                    String dataFoto = ajustes.optString("dataFoto", "estilo");
                    File paraGaleria = f;
                    if (Filme.existe(estilo)) {
                        JSONObject ed = new JSONObject().put("camera", estilo);
                        if (!"estilo".equals(dataFoto)) ed.put("dataFoto", "sim".equals(dataFoto));
                        o.put("edicao", ed);
                        try {
                            android.graphics.Bitmap bm = Foto.aplicar(tela, Foto.abrir(tela, f.getAbsolutePath(), 4096), ed);
                            paraGaleria = new File(tela.getCacheDir(), f.getName().replace(".jpg", "-estilo.jpg"));
                            try (java.io.OutputStream out = new java.io.FileOutputStream(paraGaleria)) { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, out); }
                        } catch (Throwable te) { paraGaleria = f; o.put("avisoEstilo", "não consegui aplicar o estilo: " + te.getMessage()); }
                    }
                    try { o.put("galeria", Foto.guardarNaGaleria(tela, paraGaleria, f.getName()).toString()); if (paraGaleria != f) paraGaleria.delete(); }
                    catch (Exception e) { o.put("avisoGaleria", "não consegui colocar uma cópia na galeria: " + e.getMessage()); }
                    o.put("erro", "");
                } catch (Exception e) { try { o.put("erro", String.valueOf(e.getMessage())); } catch (Exception ignorado) { /* nada */ } }
                tela.js("window.fotoTirada && window.fotoTirada(" + JSONObject.quote(o.toString()) + ")");
            }
            @Override public void onError(androidx.camera.core.ImageCaptureException e) {
                tela.js("window.fotoTirada && window.fotoTirada(" + JSONObject.quote("{\"erro\":" + JSONObject.quote("A foto falhou: " + e.getMessage()) + "}") + ")");
            }
        });
    }

    private static UseCase[] casos(UseCase... lista) {
        ArrayList<UseCase> l = new ArrayList<>();
        for (UseCase u : lista) if (u != null) l.add(u);
        return l.toArray(new UseCase[0]);
    }

    /** Prévia de verdade, no quadro embaixo da página. Mesma proporção da análise (4:3), para o desenho do rosto bater. */
    private Preview previaNaTela() {
        Preview p = new Preview.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(modoWebcam ? androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                                : androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build())
                .build();
        p.setSurfaceProvider(ContextCompat.getMainExecutor(tela), tela.palco.camera.getSurfaceProvider());
        return p;
    }

    /** Liga ou desliga a imagem na tela. Com a câmera aberta (e sem gravar), religa na hora. */
    void imagem(boolean sim) {
        if (sim == comImagem) return;
        comImagem = sim;
        if (sim) imagemRecusada = false;
        if (provedor != null && cam != null && gravacao == null) {
            try { ligar(qualidadeAtual); } catch (Exception e) { erroCamera = String.valueOf(e.getMessage()); }
        }
    }

    /** Toque no quadro: foca e mede a luz ali. x e y de 0 a 1 no quadro mostrado. */
    void focarEm(float x, float y) {
        Camera c = cam;
        if (c == null) return;
        try {
            MeteringPoint pt;
            androidx.camera.view.PreviewView v = tela.palco.camera;
            if (comImagem && !imagemRecusada && v.getWidth() > 1) pt = v.getMeteringPointFactory().createPoint(x * v.getWidth(), y * v.getHeight());
            else pt = new SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(x, y);
            c.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(pt,
                    FocusMeteringAction.FLAG_AF | FocusMeteringAction.FLAG_AE | FocusMeteringAction.FLAG_AWB)
                    .setAutoCancelDuration(5, TimeUnit.SECONDS).build());
        } catch (Exception e) { /* aparelho sem foco por toque */ }
    }

    /** Zoom atual (para o gesto de pinça somar a partir dele). */
    float zoomAgora() {
        Camera c = cam;
        if (c == null) return 1f;
        ZoomState z = c.getCameraInfo().getZoomState().getValue();
        return z == null ? 1f : z.getZoomRatio();
    }

    /** Prévia que ninguém vê: os quadros vão para um leitor que joga fora na hora. */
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

    private void vigiarCamera() {
        if (cam == null) return;
        camVigiada = cam;
        cam.getCameraInfo().getCameraState().observe(tela, estado -> {
            CameraState.StateError e = estado.getError();
            if (e == null) return;
            erroCamera = nomeDoErro(e.getCode());
            tela.js("window.cameraAviso && window.cameraAviso(" + JSONObject.quote("A câmera deu erro: " + erroCamera + ".") + ")");
            if (e.getCode() == CameraState.ERROR_STREAM_CONFIG) { mao.removeCallbacks(vigia); mao.post(vigia); }
        });
        if (analise != null) mao.postDelayed(vigia, 4500);
    }

    private static String nomeDoErro(int c) {
        switch (c) {
            case CameraState.ERROR_CAMERA_IN_USE: return "outro app está usando a câmera";
            case CameraState.ERROR_MAX_CAMERAS_IN_USE: return "câmeras demais abertas ao mesmo tempo";
            case CameraState.ERROR_OTHER_RECOVERABLE_ERROR: return "erro passageiro do aparelho";
            case CameraState.ERROR_STREAM_CONFIG: return "o celular não aceitou a combinação de imagens pedida";
            case CameraState.ERROR_CAMERA_DISABLED: return "a câmera está desativada pelo sistema";
            case CameraState.ERROR_CAMERA_FATAL_ERROR: return "erro grave da câmera; reiniciar o celular costuma resolver";
            case CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED: return "o modo não perturbe está bloqueando a câmera";
            default: return "código " + c;
        }
    }

    private void conferirQuadros() {
        if (cam == null || (principal() == null && !modoWebcam) || analise == null) return;
        if (quadros > 0 && ultimoQuadro != null) return; // tudo certo
        if (gravacao == null && modoSeguro < 2) {
            modoSeguro++;
            tela.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putInt("modoSeguro", modoSeguro).apply();
            tela.js("window.cameraAviso && window.cameraAviso(" + JSONObject.quote("A câmera abriu mas não mandou imagem. Tentando de outro jeito, tentativa " + modoSeguro + " de 2.") + ")");
            try { ligar(qualidadeAtual); } catch (Exception e) { erroCamera = e.getMessage(); }
            return;
        }
        tela.js("window.cameraAviso && window.cameraAviso(" + JSONObject.quote("A câmera continua sem mandar imagem. " + diagnostico()) + ")");
    }

    /** Texto para a pessoa ler para mim: o que a câmera fez desde que abriu. */
    String diagnostico() {
        StringBuilder t = new StringBuilder("Diagnóstico: ");
        t.append(cam == null ? "câmera fechada. " : "câmera " + (frente ? "da frente" : "de trás") + " aberta, modo " + Math.max(modoSeguro, 0) + ". ");
        t.append("Quadros recebidos: ").append(quadros).append(". ");
        if (analise == null && cam != null) t.append("Sem análise de imagem neste aparelho. ");
        if (!erroCamera.isEmpty()) t.append("Erro da câmera: ").append(erroCamera).append(". ");
        if (!erroAnalise.isEmpty()) t.append("Erro ao ler a imagem: ").append(erroAnalise).append(". ");
        t.append("Aparelho: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE).append('.');
        return t.toString();
    }

    /** Volta ao modo normal (para quando um ajuste do sistema já resolveu). */
    void zerarModoSeguro() {
        modoSeguro = 0;
        tela.getSharedPreferences("camera", Context.MODE_PRIVATE).edit().putInt("modoSeguro", 0).apply();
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
                if (fotoCaptura != null) fotoCaptura.setTargetRotation(r);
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
            mao.removeCallbacks(vigia);
            if (camVigiada != null) { camVigiada.getCameraInfo().getCameraState().removeObservers(tela); camVigiada = null; }
            soltarPrevia();
            captura = null; fotoCaptura = null; analise = null; ultimoQuadro = null; cam = null;
            if (orientacao != null) { orientacao.disable(); orientacao = null; }
            if (sensores != null) { sensores.unregisterListener(this); sensores = null; }
        });
    }

    // ---------- Guia de enquadramento ----------

    private void analisar(ImageProxy img) {
        quadros++;
        try {
            if (modoWebcam || tela.webcam.remoto()) tela.webcam.quadro(img);
            long agora = System.currentTimeMillis();
            // na webcam o guia olha menos vezes, para sobrar tempo de mandar os quadros
            if (agora - ultimaAnalise < (modoWebcam ? 700 : 400)) return;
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
            List<Face> fs;
            try { fs = Tasks.await(rostos.process(InputImage.fromBitmap(b, 0)), 3, TimeUnit.SECONDS); }
            catch (Exception e) { fs = new ArrayList<>(); erroAnalise = "rostos: " + e.getClass().getSimpleName() + (e.getMessage() != null ? " " + e.getMessage() : ""); }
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
                    .put("frente", frente).put("gravando", gravacao != null).put("webcam", modoWebcam).put("tempo", tempo());
            tela.js("window.guia && window.guia(" + g + ")");
        } catch (Exception e) {
            // quadro ruim: espera o próximo (fica anotado para o diagnóstico)
            erroAnalise = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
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
            o.put("sessenta", s60).put("foco", true).put("brancos", true).put("gravacao", true).put("fotos", modoFoto);
            limitesManuais(ci, o);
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
            modoFoto = o.optBoolean("foto");
            modoWebcam = o.optBoolean("webcam");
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
                    if (fotoCaptura != null) fotoCaptura.setFlashMode(flashDaFoto());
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
                case "iso": case "obturador": case "distancia": manual(cc); break;
                default: break;
            }
        } catch (Exception e) { /* ajuste não aceito por este aparelho */ }
    }

    /**
     * Modo manual (câmera profissional): ISO e tempo do obturador desligam a exposição automática (e o flash automático);
     * a distância do foco desliga o foco automático. "auto" volta ao automático.
     */
    @androidx.annotation.OptIn(markerClass = androidx.camera.camera2.interop.ExperimentalCamera2Interop.class)
    private void manual(androidx.camera.core.CameraControl cc) {
        String iso = ajustes.optString("iso", "auto"), obt = ajustes.optString("obturador", "auto"), dist = ajustes.optString("distancia", "auto");
        CaptureRequestOptions.Builder b = new CaptureRequestOptions.Builder();
        boolean expManual = !"auto".equals(iso) || !"auto".equals(obt);
        if (expManual) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF);
            // com um só dos dois no manual, o outro fica num valor comum
            b.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, "auto".equals(iso) ? 400 : Integer.parseInt(iso));
            long ns = "auto".equals(obt) ? 16_666_666L : Long.parseLong(obt);
            b.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, ns);
            b.setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION, Math.max(ns, 33_333_333L));
        } else b.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
        if (!"auto".equals(dist)) {
            b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
            b.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, Float.parseFloat(dist)); // dioptrias = 1 / metros; 0 = infinito
        } else b.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, modoFoto ? CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE : CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        Camera2CameraControl.from(cc).addCaptureRequestOptions(b.build());
    }

    /** Limites do modo manual: {manual, isoMin, isoMax, obtMin, obtMax (ns), focoMin (dioptrias)}. */
    @androidx.annotation.OptIn(markerClass = androidx.camera.camera2.interop.ExperimentalCamera2Interop.class)
    private void limitesManuais(androidx.camera.core.CameraInfo ci, JSONObject o) {
        try {
            androidx.camera.camera2.interop.Camera2CameraInfo c2 = androidx.camera.camera2.interop.Camera2CameraInfo.from(ci);
            int[] caps = c2.getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            boolean manual = false;
            if (caps != null) for (int k : caps) if (k == android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) manual = true;
            o.put("manual", manual);
            Range<Integer> iso = c2.getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            Range<Long> exp = c2.getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            Float foco = c2.getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
            if (iso != null) o.put("isoMin", iso.getLower()).put("isoMax", iso.getUpper());
            if (exp != null) o.put("obtMin", exp.getLower()).put("obtMax", exp.getUpper());
            o.put("focoMin", foco == null ? 0 : foco);
        } catch (Throwable t) { /* aparelho sem Camera2 completa */ }
    }

    private static int area(Rect r) { return r.width() * r.height(); }

    @Override public void onSensorChanged(SensorEvent e) { ax = e.values[0]; ay = e.values[1]; az = e.values[2]; }

    @Override public void onAccuracyChanged(Sensor s, int a) { }
}
