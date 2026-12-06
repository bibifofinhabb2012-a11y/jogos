package br.cenafalada.app;

import android.graphics.Matrix;

import androidx.media3.common.C;
import androidx.media3.effect.MatrixTransformation;

/**
 * Movimento lento numa foto parada (o "efeito Ken Burns"): aproximar, afastar ou passear de um lado para o outro.
 * A matriz é em coordenadas da imagem de -1 a 1; aumentar corta as bordas, então a imagem nunca mostra borda preta.
 */
final class Movimento implements MatrixTransformation {
    private final String tipo;
    private final long durUs;
    private long baseUs = C.TIME_UNSET;

    private Movimento(String tipo, long durMs) { this.tipo = tipo; this.durUs = Math.max(1, durMs) * 1000; }

    /** null quando não há movimento. */
    static Movimento de(String tipo, long durMs) {
        if (tipo == null || tipo.isEmpty() || "nenhum".equals(tipo)) return null;
        return new Movimento(tipo, durMs);
    }

    @Override public Matrix getMatrix(long t) {
        if (baseUs == C.TIME_UNSET || t < baseUs) baseUs = t;
        float p = Math.max(0f, Math.min(1f, (float) (t - baseUs) / durUs));
        p = p * p * (3 - 2 * p); // começa e termina devagar
        Matrix m = new Matrix();
        float esc;
        switch (tipo) {
            case "aproximar": esc = 1f + 0.18f * p; m.postScale(esc, esc); break;
            case "afastar": esc = 1.18f - 0.18f * p; m.postScale(esc, esc); break;
            case "direita": m.postScale(1.15f, 1.15f); m.postTranslate(0.13f - 0.26f * p, 0); break;
            case "esquerda": m.postScale(1.15f, 1.15f); m.postTranslate(-0.13f + 0.26f * p, 0); break;
            default: break;
        }
        return m;
    }
}
