package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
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
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.Segmenter;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.Executors;

/**
 * Troca o fundo atrás da pessoa, quadro a quadro.
 * Cada quadro é reduzido (lado maior de 256 px), o ML Kit diz o quanto cada ponto é pessoa (máscara),
 * e na placa de vídeo o fundo novo é desenhado por cima onde não é pessoa.
 * Modos: "desfocar" (o próprio quadro bem borrado), "imagem" (foto ou cor, já no formato do vídeo)
 * e "transparente" (só apaga o fundo; um vídeo de fundo, numa camada de baixo, aparece no lugar).
 */
final class Fundo implements ByteBufferGlEffect.Processor<Fundo.Resultado> {

    static final class Resultado {
        final byte[] mascara; final int mw, mh; final Bitmap borrado;
        Resultado(byte[] m, int w, int h, Bitmap b) { mascara = m; mw = w; mh = h; borrado = b; }
    }

    private final String modo;
    private final Bitmap imagem;   // modo "imagem"
    private final ListeningExecutorService fila = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private Segmenter segmentador;
    private int largura, altura, pw, ph;
    private int programa, texMascara, texFundo, aPos, aTex, uMascara, uFundo, uModo;
    private boolean imagemEnviada;

    Fundo(String modo, Bitmap imagem) { this.modo = modo; this.imagem = imagem; }

    static ByteBufferGlEffect<Resultado> efeito(String modo, Bitmap imagem) {
        return new ByteBufferGlEffect<>(new Fundo(modo, imagem));
    }

    @Override
    public Size configure(int w, int h) {
        largura = w; altura = h;
        float f = 256f / Math.max(w, h);
        pw = Math.max(16, Math.round(w * f)); ph = Math.max(16, Math.round(h * f));
        segmentador = Segmentation.getClient(new SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE).build());
        return new Size(pw, ph);
    }

    @Override
    public GlRect getScaledRegion(long t) { return new GlRect(largura, altura); }

    @Override
    public ListenableFuture<Resultado> processImage(ByteBufferGlEffect.Image img, long t) {
        return fila.submit(() -> {
            Bitmap b = img.copyToBitmap(); // de cima para baixo, como a máscara
            SegmentationMask m = Tasks.await(segmentador.process(InputImage.fromBitmap(b, 0)));
            int mw = m.getWidth(), mh = m.getHeight();
            FloatBuffer fb = m.getBuffer().asFloatBuffer();
            byte[] bytes = new byte[mw * mh];
            for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Math.round(Math.max(0f, Math.min(1f, fb.get(i))) * 255);
            Bitmap borrado = null;
            if ("desfocar".equals(modo)) {
                // reduzir muito e aumentar de novo: borrão forte e barato
                Bitmap p = Bitmap.createScaledBitmap(b, Math.max(4, pw / 14), Math.max(4, ph / 14), true);
                borrado = Bitmap.createScaledBitmap(p, pw, ph, true);
            }
            return new Resultado(bytes, mw, mh, borrado);
        });
    }

    private static final String VERTICE =
            "attribute vec2 aPos; attribute vec2 aTex; varying vec2 vTex;"
            + "void main() { gl_Position = vec4(aPos, 0.0, 1.0); vTex = aTex; }";
    private static final String FRAGMENTO =
            "precision mediump float; varying vec2 vTex; uniform sampler2D uMascara; uniform sampler2D uFundo; uniform int uModo;"
            + "void main() {"
            + "  vec2 t = vec2(vTex.x, 1.0 - vTex.y);" // as texturas vieram de cima para baixo
            + "  float pessoa = smoothstep(0.35, 0.75, texture2D(uMascara, t).r);"
            + "  if (uModo == 1) { gl_FragColor = vec4(0.0, 0.0, 0.0, pessoa); }"
            + "  else { gl_FragColor = vec4(texture2D(uFundo, t).rgb, 1.0 - pessoa); }"
            + "}";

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
        uMascara = GLES20.glGetUniformLocation(programa, "uMascara");
        uFundo = GLES20.glGetUniformLocation(programa, "uFundo");
        uModo = GLES20.glGetUniformLocation(programa, "uModo");
        int[] tex = new int[2];
        GLES20.glGenTextures(2, tex, 0);
        texMascara = tex[0]; texFundo = tex[1];
        for (int t : tex) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        }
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

    private static final FloatBuffer QUADRO = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .put(new float[]{-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1});

    @Override
    public void finishProcessingAndBlend(GlTextureInfo saida, long t, Resultado r) throws VideoFrameProcessingException {
        try {
            prepararGl();
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, saida.fboId);
            GLES20.glViewport(0, 0, saida.width, saida.height);
            GLES20.glUseProgram(programa);

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMascara);
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, r.mw, r.mh, 0,
                    GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(r.mascara));
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
            GLES20.glUniform1i(uMascara, 0);

            boolean transparente = "transparente".equals(modo);
            GLES20.glUniform1i(uModo, transparente ? 1 : 0);
            if (!transparente) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texFundo);
                if (r.borrado != null) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, r.borrado, 0);
                else if (!imagemEnviada && imagem != null) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, imagem, 0); imagemEnviada = true; }
                GLES20.glUniform1i(uFundo, 1);
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE);
            } else {
                // só o canal de transparência: a pessoa fica opaca, o resto some
                GLES20.glDisable(GLES20.GL_BLEND);
                GLES20.glColorMask(false, false, false, true);
            }
            QUADRO.position(0);
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, QUADRO);
            GLES20.glEnableVertexAttribArray(aPos);
            QUADRO.position(2);
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, QUADRO);
            GLES20.glEnableVertexAttribArray(aTex);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

            GLES20.glDisableVertexAttribArray(aPos);
            GLES20.glDisableVertexAttribArray(aTex);
            GLES20.glColorMask(true, true, true, true);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            int erro = GLES20.glGetError();
            if (erro != GLES20.GL_NO_ERROR) throw new Exception("erro de GL " + erro);
        } catch (Exception e) {
            throw new VideoFrameProcessingException("Troca de fundo: " + e.getMessage(), e);
        }
    }

    @Override
    public void release() {
        try { if (segmentador != null) segmentador.close(); } catch (Exception e) { /* nada */ }
        fila.shutdown();
        if (programa != 0) {
            GLES20.glDeleteProgram(programa);
            GLES20.glDeleteTextures(2, new int[]{texMascara, texFundo}, 0);
            programa = 0;
        }
    }

    /** Foto ou cor no formato exato do vídeo (cortando as sobras, sem deformar). */
    static Bitmap preencher(Bitmap origem, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float f = Math.max((float) w / origem.getWidth(), (float) h / origem.getHeight());
        int sw = Math.round(w / f), sh = Math.round(h / f);
        int x = (origem.getWidth() - sw) / 2, y = (origem.getHeight() - sh) / 2;
        c.drawBitmap(origem, new Rect(x, y, x + sw, y + sh), new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
        return b;
    }

    static Bitmap cor(int argb, int w, int h) {
        Bitmap b = Bitmap.createBitmap(Math.max(2, w / 8), Math.max(2, h / 8), Bitmap.Config.ARGB_8888);
        b.eraseColor(argb);
        return b;
    }
}
