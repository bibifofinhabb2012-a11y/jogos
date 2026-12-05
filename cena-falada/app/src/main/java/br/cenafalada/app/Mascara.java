package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import androidx.media3.common.GlTextureInfo;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlRect;
import androidx.media3.common.util.Size;
import androidx.media3.effect.ByteBufferGlEffect;

import com.google.android.gms.tasks.Tasks;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.ListeningExecutorService;
import com.google.common.util.concurrent.MoreExecutors;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.face.FaceLandmark;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Máscaras de bicho e acessórios no rosto, quadro a quadro.
 * O ML Kit acha cada rosto (olhos e nariz); a máscara é desenhada com formas simples
 * (orelhas, focinho, bigodes, touca...) numa camada transparente, na posição, tamanho e
 * inclinação da cabeça, e essa camada vai por cima do quadro na placa de vídeo.
 * Tudo é desenhado pelo próprio app: não há imagem de terceiros.
 *
 * Medidas em "olhos": a unidade é a distância entre os dois olhos; o zero fica entre eles,
 * x para a direita da imagem, y para baixo (queixo).
 */
final class Mascara implements ByteBufferGlEffect.Processor<Bitmap> {

    private final String bicho, acessorio;
    private final ListeningExecutorService fila = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private FaceDetector detector;
    private int largura, altura, dw, dh, cw, ch;
    private int programa, textura, aPos, aTex, uTex;
    /** últimos rostos achados (já suavizados): x, y, olhos, ângulo; e por quantos quadros seguidos sumiram */
    private final List<float[]> rostos = new ArrayList<>();
    private int semRosto;

    Mascara(String bicho, String acessorio) {
        this.bicho = bicho == null ? "nenhuma" : bicho;
        this.acessorio = acessorio == null ? "nenhum" : acessorio;
    }

    static boolean temAlgo(String bicho, String acessorio) {
        return (bicho != null && !"nenhuma".equals(bicho)) || (acessorio != null && !"nenhum".equals(acessorio));
    }

    static ByteBufferGlEffect<Bitmap> efeito(String bicho, String acessorio) {
        return new ByteBufferGlEffect<>(new Mascara(bicho, acessorio));
    }

    @Override
    public Size configure(int w, int h) {
        largura = w; altura = h;
        float f = Math.min(1f, 480f / Math.max(w, h));      // tamanho para achar o rosto
        dw = Math.max(16, Math.round(w * f)); dh = Math.max(16, Math.round(h * f));
        float g = Math.min(1f, 960f / Math.max(w, h));      // tamanho do desenho (nítido o bastante)
        cw = Math.max(16, Math.round(w * g)); ch = Math.max(16, Math.round(h * g));
        detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.08f)
                .build());
        return new Size(dw, dh);
    }

    @Override
    public GlRect getScaledRegion(long t) { return new GlRect(largura, altura); }

    @Override
    public ListenableFuture<Bitmap> processImage(ByteBufferGlEffect.Image img, long t) {
        return fila.submit(() -> {
            Bitmap b = img.copyToBitmap(); // de cima para baixo
            List<Face> achados = Tasks.await(detector.process(InputImage.fromBitmap(b, 0)));
            b.recycle();
            float esc = (float) cw / dw;
            List<float[]> novos = new ArrayList<>();
            for (Face f : achados) {
                float[] r = medir(f, esc);
                if (r != null) novos.add(suavizar(r));
            }
            if (novos.isEmpty()) {
                // um rosto que some por um ou dois quadros (mão na frente, virou rápido) não pisca
                if (++semRosto > 6) rostos.clear();
            } else { semRosto = 0; rostos.clear(); rostos.addAll(novos); }

            Bitmap camada = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(camada);
            for (float[] r : rostos) {
                c.save();
                c.translate(r[0], r[1]);
                c.rotate(r[3]);
                c.scale(r[2], r[2]);
                desenharBicho(c, bicho);
                desenharAcessorio(c, acessorio);
                c.restore();
            }
            return camada;
        });
    }

    /** Centro entre os olhos, distância entre olhos e inclinação, já no tamanho do desenho. */
    private static float[] medir(Face f, float esc) {
        FaceLandmark e = f.getLandmark(FaceLandmark.LEFT_EYE), d = f.getLandmark(FaceLandmark.RIGHT_EYE);
        RectF caixa = new RectF(f.getBoundingBox());
        if (e != null && d != null) {
            PointF a = e.getPosition(), b = d.getPosition();
            if (a.x > b.x) { PointF x = a; a = b; b = x; }
            float dx = b.x - a.x, dy = b.y - a.y;
            float olhos = (float) Math.hypot(dx, dy);
            if (olhos < 4) return null;
            float ang = (float) Math.toDegrees(Math.atan2(dy, dx));
            return new float[]{(a.x + b.x) / 2 * esc, (a.y + b.y) / 2 * esc, olhos * esc, ang};
        }
        // sem os olhos (perfil, rosto pequeno): estima pela caixa do rosto
        if (caixa.width() < 10) return null;
        float olhos = caixa.width() * 0.4f;
        return new float[]{caixa.centerX() * esc, (caixa.top + caixa.height() * 0.4f) * esc, olhos * esc, -f.getHeadEulerAngleZ()};
    }

    /** Puxa para perto do rosto mais próximo do quadro anterior: a máscara não treme. */
    private float[] suavizar(float[] r) {
        float[] perto = null; float melhor = Float.MAX_VALUE;
        for (float[] p : rostos) {
            float dist = (float) Math.hypot(p[0] - r[0], p[1] - r[1]);
            if (dist < melhor) { melhor = dist; perto = p; }
        }
        if (perto == null || melhor > r[2] * 1.5f) return r; // é outro rosto, ou mexeu muito
        float k = 0.55f; // quanto vale o quadro novo
        float da = r[3] - perto[3];
        while (da > 180) da -= 360;
        while (da < -180) da += 360;
        return new float[]{perto[0] + (r[0] - perto[0]) * k, perto[1] + (r[1] - perto[1]) * k,
                perto[2] + (r[2] - perto[2]) * k, perto[3] + da * k};
    }

    // ---------- desenhos (em "olhos") ----------

    private static Paint tinta(int cor) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(cor);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    private static Paint traco(int cor, float largura) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(cor);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(largura);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Path triangulo(float x1, float y1, float x2, float y2, float x3, float y3) {
        Path p = new Path();
        p.moveTo(x1, y1); p.lineTo(x2, y2); p.lineTo(x3, y3); p.close();
        return p;
    }

    static void desenharBicho(Canvas c, String bicho) {
        switch (bicho) {
            case "gato": {
                Paint pelo = tinta(Color.rgb(232, 145, 58)), rosa = tinta(Color.rgb(247, 170, 190));
                Paint contorno = traco(Color.rgb(90, 50, 20), 0.06f);
                for (int s = -1; s <= 1; s += 2) {
                    Path orelha = triangulo(s * 0.45f, -1.55f, s * 1.35f, -1.25f, s * 1.05f, -2.55f);
                    c.drawPath(orelha, pelo); c.drawPath(orelha, contorno);
                    c.drawPath(triangulo(s * 0.68f, -1.55f, s * 1.18f, -1.38f, s * 1.0f, -2.2f), rosa);
                }
                // nariz: triângulo rosa de ponta para baixo, com a boquinha em "w"
                Path nariz = triangulo(-0.2f, 0.72f, 0.2f, 0.72f, 0f, 0.95f);
                c.drawPath(nariz, rosa); c.drawPath(nariz, contorno);
                Path boca = new Path();
                boca.moveTo(-0.25f, 1.12f); boca.quadTo(-0.12f, 1.22f, 0f, 0.98f); boca.quadTo(0.12f, 1.22f, 0.25f, 1.12f);
                c.drawPath(boca, contorno);
                // bigodes: três de cada lado
                Paint bigode = traco(Color.rgb(40, 30, 25), 0.045f);
                for (int s = -1; s <= 1; s += 2)
                    for (int k = -1; k <= 1; k++)
                        c.drawLine(s * 0.42f, 0.95f + k * 0.08f, s * 1.45f, 0.85f + k * 0.22f, bigode);
                break;
            }
            case "urso": {
                Paint pelo = tinta(Color.rgb(120, 78, 45)), claro = tinta(Color.rgb(205, 165, 120)), escuro = tinta(Color.rgb(40, 25, 15));
                for (int s = -1; s <= 1; s += 2) {
                    c.drawCircle(s * 1.05f, -1.45f, 0.5f, pelo);
                    c.drawCircle(s * 1.05f, -1.45f, 0.27f, claro);
                }
                c.drawOval(new RectF(-0.55f, 0.55f, 0.55f, 1.45f), claro);
                c.drawOval(new RectF(-0.25f, 0.6f, 0.25f, 0.9f), escuro);
                Paint boca = traco(Color.rgb(40, 25, 15), 0.06f);
                c.drawLine(0f, 0.9f, 0f, 1.15f, boca);
                Path sorriso = new Path();
                sorriso.moveTo(-0.22f, 1.2f); sorriso.quadTo(0f, 1.32f, 0.22f, 1.2f);
                c.drawPath(sorriso, boca);
                break;
            }
            case "cachorro": {
                Paint pelo = tinta(Color.rgb(140, 90, 50)), escuro = tinta(Color.rgb(25, 20, 18)), lingua = tinta(Color.rgb(235, 95, 120));
                for (int s = -1; s <= 1; s += 2) {
                    // orelhas caídas dos lados da cabeça
                    c.save();
                    c.rotate(s * 14f, s * 1.3f, -1.3f);
                    c.drawOval(new RectF(s * 1.3f - 0.32f, -1.4f, s * 1.3f + 0.32f, 0.3f), pelo);
                    c.restore();
                }
                c.drawOval(new RectF(-0.27f, 0.62f, 0.27f, 0.95f), escuro);
                Paint brilho = tinta(Color.argb(150, 255, 255, 255));
                c.drawOval(new RectF(-0.13f, 0.67f, 0.0f, 0.75f), brilho);
                // língua para fora
                Path l = new Path();
                l.moveTo(-0.22f, 1.15f); l.lineTo(0.22f, 1.15f); l.lineTo(0.22f, 1.45f);
                l.quadTo(0.22f, 1.68f, 0f, 1.68f); l.quadTo(-0.22f, 1.68f, -0.22f, 1.45f); l.close();
                c.drawPath(l, lingua);
                c.drawLine(0f, 1.2f, 0f, 1.5f, traco(Color.rgb(180, 50, 80), 0.04f));
                break;
            }
            default: break;
        }
    }

    static void desenharAcessorio(Canvas c, String acessorio) {
        switch (acessorio) {
            case "papai-noel": {
                Paint vermelho = tinta(Color.rgb(205, 30, 40)), branco = tinta(Color.rgb(250, 250, 248));
                Paint sombra = traco(Color.rgb(140, 15, 25), 0.05f);
                // corpo da touca caindo para a direita da imagem
                Path t = new Path();
                t.moveTo(-1.25f, -1.6f);
                t.cubicTo(-1.0f, -2.9f, 0.4f, -3.3f, 1.55f, -2.5f);
                t.cubicTo(1.2f, -2.35f, 1.1f, -2.0f, 1.25f, -1.6f);
                t.close();
                c.drawPath(t, vermelho); c.drawPath(t, sombra);
                // barra branca e pompom
                c.drawRoundRect(new RectF(-1.4f, -1.8f, 1.4f, -1.25f), 0.27f, 0.27f, branco);
                c.drawCircle(1.6f, -2.45f, 0.3f, branco);
                break;
            }
            case "coroa": {
                Paint ouro = tinta(Color.rgb(240, 190, 40)), borda = traco(Color.rgb(160, 110, 10), 0.06f);
                Path p = new Path();
                p.moveTo(-1.0f, -1.55f); p.lineTo(-1.1f, -2.55f); p.lineTo(-0.55f, -2.0f); p.lineTo(0f, -2.75f);
                p.lineTo(0.55f, -2.0f); p.lineTo(1.1f, -2.55f); p.lineTo(1.0f, -1.55f); p.close();
                c.drawPath(p, ouro); c.drawPath(p, borda);
                Paint pedra = tinta(Color.rgb(200, 20, 60));
                c.drawCircle(0f, -1.85f, 0.13f, pedra);
                c.drawCircle(-0.6f, -1.8f, 0.09f, tinta(Color.rgb(30, 120, 220)));
                c.drawCircle(0.6f, -1.8f, 0.09f, tinta(Color.rgb(30, 120, 220)));
                break;
            }
            case "oculos": {
                Paint lente = tinta(Color.argb(235, 15, 15, 20)), aro = traco(Color.rgb(10, 10, 10), 0.08f);
                for (int s = -1; s <= 1; s += 2) {
                    RectF r = new RectF(s * 0.5f - 0.42f, -0.27f, s * 0.5f + 0.42f, 0.3f);
                    c.drawRoundRect(r, 0.18f, 0.18f, lente);
                    c.drawRoundRect(r, 0.18f, 0.18f, aro);
                    c.drawLine(s * 0.92f, -0.15f, s * 1.25f, -0.2f, aro); // haste
                }
                Path ponte = new Path();
                ponte.moveTo(-0.08f, -0.12f); ponte.quadTo(0f, -0.22f, 0.08f, -0.12f);
                c.drawPath(ponte, aro);
                c.drawLine(-0.6f, -0.18f, -0.4f, -0.12f, traco(Color.argb(120, 255, 255, 255), 0.05f));
                c.drawLine(0.4f, -0.18f, 0.6f, -0.12f, traco(Color.argb(120, 255, 255, 255), 0.05f));
                break;
            }
            case "chifres": {
                Paint galho = traco(Color.rgb(120, 75, 35), 0.16f);
                for (int s = -1; s <= 1; s += 2) {
                    Path p = new Path();
                    p.moveTo(s * 0.7f, -1.5f); p.quadTo(s * 0.9f, -2.3f, s * 1.4f, -2.9f);
                    c.drawPath(p, galho);
                    c.drawLine(s * 0.93f, -2.25f, s * 0.6f, -2.75f, galho);
                    c.drawLine(s * 1.2f, -2.65f, s * 1.65f, -2.6f, galho);
                }
                c.drawCircle(0f, 0.85f, 0.2f, tinta(Color.rgb(220, 20, 30))); // nariz vermelho
                break;
            }
            default: break;
        }
    }

    // ---------- placa de vídeo ----------

    private static final String VERTICE =
            "attribute vec2 aPos; attribute vec2 aTex; varying vec2 vTex;"
            + "void main() { gl_Position = vec4(aPos, 0.0, 1.0); vTex = aTex; }";
    private static final String FRAGMENTO =
            "precision mediump float; varying vec2 vTex; uniform sampler2D uTex;"
            + "void main() { gl_FragColor = texture2D(uTex, vec2(vTex.x, 1.0 - vTex.y)); }";

    private static final FloatBuffer QUADRO = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .put(new float[]{-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1});

    private void prepararGl() throws Exception {
        if (programa != 0) return;
        int v = shader(GLES20.GL_VERTEX_SHADER, VERTICE), f = shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENTO);
        programa = GLES20.glCreateProgram();
        GLES20.glAttachShader(programa, v);
        GLES20.glAttachShader(programa, f);
        GLES20.glLinkProgram(programa);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(programa, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new Exception("shader: " + GLES20.glGetProgramInfoLog(programa));
        aPos = GLES20.glGetAttribLocation(programa, "aPos");
        aTex = GLES20.glGetAttribLocation(programa, "aTex");
        uTex = GLES20.glGetUniformLocation(programa, "uTex");
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        textura = tex[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static int shader(int tipo, String fonte) throws Exception {
        int s = GLES20.glCreateShader(tipo);
        GLES20.glShaderSource(s, fonte);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new Exception("shader: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    @Override
    public void finishProcessingAndBlend(GlTextureInfo saida, long t, Bitmap camada) throws VideoFrameProcessingException {
        try {
            prepararGl();
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, saida.fboId);
            GLES20.glViewport(0, 0, saida.width, saida.height);
            GLES20.glUseProgram(programa);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, camada, 0);
            camada.recycle();
            GLES20.glUniform1i(uTex, 0);
            // o Bitmap vem com a cor já multiplicada pela transparência
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            QUADRO.position(0);
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, QUADRO);
            GLES20.glEnableVertexAttribArray(aPos);
            QUADRO.position(2);
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, QUADRO);
            GLES20.glEnableVertexAttribArray(aTex);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glDisableVertexAttribArray(aPos);
            GLES20.glDisableVertexAttribArray(aTex);
            GLES20.glDisable(GLES20.GL_BLEND);
            int erro = GLES20.glGetError();
            if (erro != GLES20.GL_NO_ERROR) throw new Exception("erro de GL " + erro);
        } catch (Exception e) {
            throw new VideoFrameProcessingException("Máscara: " + e.getMessage(), e);
        }
    }

    @Override
    public void release() {
        try { if (detector != null) detector.close(); } catch (Exception e) { /* nada */ }
        fila.shutdown();
        if (programa != 0) {
            GLES20.glDeleteProgram(programa);
            GLES20.glDeleteTextures(1, new int[]{textura}, 0);
            programa = 0;
        }
    }
}
