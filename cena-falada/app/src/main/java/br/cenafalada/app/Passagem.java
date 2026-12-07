package br.cenafalada.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;

import androidx.media3.common.C;
import androidx.media3.common.OverlaySettings;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.StaticOverlaySettings;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Transição do clipe anterior para este. A Media3 toca os clipes um depois do outro, sem dois ao mesmo tempo;
 * então a última imagem do clipe anterior entra por cima do começo deste e vai embora:
 * misturar (some aos poucos), esquerda/direita/cima/baixo (desliza para fora), zoom (cresce e some),
 * flash (clarão branco), giro (gira e some). A imagem é preparada em segundo plano, com o zoom, o movimento final
 * e o filtro de cor do clipe anterior, para a troca não dar um pulo.
 */
final class Passagem extends BitmapOverlay {
    private static final ExecutorService fila = Executors.newFixedThreadPool(2);

    private final String tipo;
    private final long durUs;
    private final java.util.function.LongSupplier relogio;
    private final Future<Bitmap> imagem;
    private Bitmap pronta;
    private long baseUs = C.TIME_UNSET;

    private Passagem(String tipo, long durMs, Future<Bitmap> imagem, java.util.function.LongSupplier relogio) {
        this.tipo = tipo;
        this.durUs = Math.max(100, durMs) * 1000;
        this.imagem = imagem;
        this.relogio = relogio;
    }

    /** null quando não há transição. c é o clipe que começa; anterior, o que termina. */
    static Passagem de(Context ctx, JSONObject c, JSONObject anterior, int w, int h, java.util.function.LongSupplier relogio) {
        JSONObject tr = c.optJSONObject("transicao");
        if (tr == null || anterior == null) return null;
        String tipo = tr.optString("tipo", "nenhuma");
        long dur = Math.min(tr.optLong("dur", 500), Math.max(100, (c.optLong("fim") - c.optLong("ini")) / 2));
        if ("nenhuma".equals(tipo) || dur <= 0) return null;
        Future<Bitmap> f;
        if ("flash".equals(tipo)) {
            Bitmap b = Bitmap.createBitmap(Math.max(2, w / 4), Math.max(2, h / 4), Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.WHITE);
            f = java.util.concurrent.CompletableFuture.completedFuture(b);
        } else {
            f = fila.submit(() -> ultimaImagem(ctx, anterior, w, h));
        }
        return new Passagem(tipo, dur, f, relogio);
    }

    /** Última imagem do clipe anterior, do tamanho do vídeo, como ele aparece (zoom, movimento e cor). */
    private static Bitmap ultimaImagem(Context ctx, JSONObject a, int w, int h) throws Exception {
        Bitmap b;
        // trabalha numa escala menor: a transição dura menos de 2 segundos e está sumindo
        int lado = Math.min(1280, Math.max(w, h));
        if (a.optBoolean("imagem")) b = Foto.abrir(ctx, a.getString("uri"), lado);
        else {
            MediaMetadataRetriever r = Midia.abrir(ctx, Midia.uri(a.getString("uri")));
            try {
                long fim = a.optLong("fim");
                b = Midia.quadro(r, Math.max(a.optLong("ini"), fim - 60), lado);
                if (b == null) b = Midia.quadro(r, Math.max(a.optLong("ini"), fim - 500), lado);
            } finally { try { r.release(); } catch (Exception e) { /* nada */ } }
        }
        if (b == null) throw new Exception("sem imagem do clipe anterior");
        JSONObject ef = a.optJSONObject("efeitos");
        if (ef == null) ef = new JSONObject();
        b = Foto.cor(b, ef);
        // como no vídeo: zoom tira as bordas; o movimento da foto termina numa escala e num deslocamento
        float zoom = Math.max(1f, ef.optInt("zoom", 100) / 100f), dx = 0;
        if (a.optBoolean("imagem")) {
            switch (a.optString("movimento", "aproximar")) {
                case "aproximar": zoom *= 1.18f; break;
                case "direita": zoom *= 1.15f; dx = -0.13f; break;
                case "esquerda": zoom *= 1.15f; dx = 0.13f; break;
                default: break;
            }
        }
        Bitmap saida = Bitmap.createBitmap(Math.max(2, w), Math.max(2, h), Bitmap.Config.ARGB_8888);
        saida.eraseColor(Color.BLACK);
        Canvas cv = new Canvas(saida);
        // cabe inteira (como o Presentation do vídeo), com o zoom em volta do centro
        float f = Math.min((float) w / b.getWidth(), (float) h / b.getHeight());
        float iw = b.getWidth() * f, ih = b.getHeight() * f;
        cv.save();
        cv.clipRect((w - iw) / 2f, (h - ih) / 2f, (w + iw) / 2f, (h + ih) / 2f);
        Matrix m = new Matrix();
        m.postScale(f * zoom, f * zoom);
        m.postTranslate((w - iw * zoom) / 2f + dx * iw / 2f, (h - ih * zoom) / 2f);
        cv.drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        cv.restore();
        return saida;
    }

    @Override public Bitmap getBitmap(long t) throws VideoFrameProcessingException {
        if (pronta == null) {
            try { pronta = imagem.get(4, TimeUnit.SECONDS); }
            catch (Exception e) {
                // sem a imagem, a transição vira um corte seco
                pronta = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
                pronta.eraseColor(Color.TRANSPARENT);
            }
        }
        return pronta;
    }

    @Override public OverlaySettings getOverlaySettings(long t) {
        if (baseUs == C.TIME_UNSET || (relogio == null && t < baseUs)) baseUs = t;
        long rel = relogio != null ? relogio.getAsLong() * 1000 : t - baseUs;
        float p = Math.max(0f, Math.min(1f, (float) rel / durUs));
        StaticOverlaySettings.Builder b = new StaticOverlaySettings.Builder();
        if (p >= 1f) return b.setAlphaScale(0f).build();
        float s = p * p * (3 - 2 * p);
        boolean flash = "flash".equals(tipo);
        if (flash) {
            // o clarão cobre a tela toda (a imagem branca é menor, então aumenta)
            float esc = Math.max(4f, 1f);
            b.setScale(esc, esc);
        }
        switch (tipo) {
            case "esquerda": b.setBackgroundFrameAnchor(-2f * s, 0); break;
            case "direita": b.setBackgroundFrameAnchor(2f * s, 0); break;
            case "cima": b.setBackgroundFrameAnchor(0, 2f * s); break;
            case "baixo": b.setBackgroundFrameAnchor(0, -2f * s); break;
            case "zoom": { float e = 1f + 0.7f * s; b.setScale(e, e).setAlphaScale(1f - s); break; }
            case "giro": { float e = 1f - 0.9f * s; b.setScale(Math.max(0.05f, e), Math.max(0.05f, e)).setRotationDegrees(-200f * s).setAlphaScale(1f - p); break; }
            case "flash": b.setAlphaScale((1f - p) * (1f - p)); break;
            default: b.setAlphaScale(1f - s); break; // misturar
        }
        return b.build();
    }
}
