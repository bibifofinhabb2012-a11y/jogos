package br.cenafalada.app;

import android.graphics.Matrix;

import androidx.media3.common.C;
import androidx.media3.effect.MatrixTransformation;

import org.json.JSONArray;

/**
 * Pulo de zoom em cada batida da música: a imagem cresce um pouco de uma vez e volta devagar.
 * batidas em ms contados do começo do clipe.
 */
final class Pulso implements MatrixTransformation {
    private final long[] batidasUs;
    private final float forca;
    private final java.util.function.LongSupplier relogio;
    private long baseUs = C.TIME_UNSET;

    private Pulso(long[] b, float forca, java.util.function.LongSupplier relogio) { batidasUs = b; this.forca = forca; this.relogio = relogio; }

    /** null quando não há batidas. forca de 0 a 100 (padrão 6: 6% maior na batida). */
    static Pulso de(JSONArray batidas, int forca, java.util.function.LongSupplier relogio) {
        if (batidas == null || batidas.length() == 0) return null;
        long[] b = new long[batidas.length()];
        for (int i = 0; i < b.length; i++) b[i] = batidas.optLong(i) * 1000;
        java.util.Arrays.sort(b);
        return new Pulso(b, Math.max(1, Math.min(30, forca)) / 100f, relogio);
    }

    @Override public Matrix getMatrix(long t) {
        if (baseUs == C.TIME_UNSET || (relogio == null && t < baseUs)) baseUs = t;
        long r = relogio != null ? relogio.getAsLong() * 1000 : t - baseUs;
        long ultima = Long.MIN_VALUE;
        for (long b : batidasUs) { if (b <= r) ultima = b; else break; }
        Matrix m = new Matrix();
        if (ultima == Long.MIN_VALUE) return m;
        float d = (r - ultima) / 1000f;
        float e = 1f + forca * (float) Math.exp(-d / 140f);
        m.postScale(e, e);
        return m;
    }
}
