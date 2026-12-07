package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.Calendar;

/**
 * Estilos de câmera e de filme para as fotos: cor (curvas por canal, saturação, desbotado, tons nas sombras e nas luzes),
 * grão, cantos escuros, brilho vermelho em volta das luzes fortes, moldura de câmera instantânea e a data laranja no canto.
 * Tudo feito no código, sem imagem pronta. Os nomes "tipo Portra" etc. só dizem com o que o estilo se parece.
 */
final class Filme {
    private Filme() {}

    /** Ajustes de um estilo. */
    private static final class E {
        float sat = 1f, contraste = 0f, desbotar = 0f, cortarLuz = 0f;
        float[] ganho = {1f, 1f, 1f};          // balanço de cor antes das curvas
        float[] sombra = {0f, 0f, 0f};         // cor somada nas sombras
        float[] luz = {0f, 0f, 0f};            // cor somada nas luzes
        float[] pb = null;                     // pesos do preto e branco (null = colorido)
        float grao = 0f, vinheta = 0f, halo = 0f, clarao = 0f;
        boolean moldura = false, data = false;
    }

    static boolean existe(String nome) { return estilo(nome) != null; }

    private static E estilo(String nome) {
        if (nome == null) return null;
        E e = new E();
        switch (nome) {
            case "retrato": // pele quente e suave, contraste baixo
                e.sat = 0.9f; e.contraste = 0.08f; e.desbotar = 0.05f; e.ganho = new float[]{1.06f, 1.0f, 0.93f};
                e.sombra = new float[]{0.0f, 0.01f, 0.03f}; e.luz = new float[]{0.03f, 0.015f, -0.02f}; e.grao = 0.035f; e.vinheta = 0.12f; break;
            case "dourado": // amarelado e alegre
                e.sat = 1.12f; e.contraste = 0.18f; e.desbotar = 0.04f; e.ganho = new float[]{1.1f, 1.03f, 0.82f};
                e.luz = new float[]{0.04f, 0.03f, -0.03f}; e.grao = 0.05f; e.vinheta = 0.18f; break;
            case "japones": // verdes frios, sombra azulada
                e.sat = 1.05f; e.contraste = 0.16f; e.desbotar = 0.05f; e.ganho = new float[]{0.96f, 1.04f, 1.0f};
                e.sombra = new float[]{-0.01f, 0.02f, 0.05f}; e.luz = new float[]{0.01f, 0.02f, 0.0f}; e.grao = 0.05f; e.vinheta = 0.15f; break;
            case "pb": // preto e branco de filme, com grão
                e.pb = new float[]{0.3f, 0.59f, 0.11f}; e.contraste = 0.22f; e.desbotar = 0.03f; e.grao = 0.08f; e.vinheta = 0.2f; break;
            case "pb-duro": // preto e branco de rua, contraste alto
                e.pb = new float[]{0.4f, 0.5f, 0.1f}; e.contraste = 0.55f; e.grao = 0.1f; e.vinheta = 0.3f; break;
            case "instantanea": // cores lavadas, luz forte, moldura branca
                e.sat = 0.8f; e.contraste = 0.05f; e.desbotar = 0.12f; e.cortarLuz = 0.06f; e.ganho = new float[]{1.03f, 1.02f, 0.95f};
                e.sombra = new float[]{0.03f, 0.0f, 0.04f}; e.luz = new float[]{0.03f, 0.03f, 0.0f}; e.grao = 0.03f; e.vinheta = 0.25f; e.moldura = true; break;
            case "descartavel": // flash estourado, verde, data laranja
                e.sat = 1.08f; e.contraste = 0.25f; e.desbotar = 0.03f; e.ganho = new float[]{1.0f, 1.05f, 0.92f};
                e.sombra = new float[]{0.0f, 0.03f, 0.01f}; e.grao = 0.09f; e.vinheta = 0.35f; e.clarao = 0.12f; e.data = true; break;
            case "lomo": // cores fortes e cantos bem escuros
                e.sat = 1.35f; e.contraste = 0.4f; e.ganho = new float[]{1.05f, 1.02f, 0.94f};
                e.sombra = new float[]{0.0f, 0.0f, 0.04f}; e.grao = 0.05f; e.vinheta = 0.6f; break;
            case "cinema": // sombras azul-petróleo, pele laranja
                e.sat = 1.0f; e.contraste = 0.22f; e.desbotar = 0.04f;
                e.sombra = new float[]{-0.03f, 0.03f, 0.07f}; e.luz = new float[]{0.06f, 0.02f, -0.05f}; e.grao = 0.03f; e.vinheta = 0.2f; break;
            case "noturno": // filme de cinema à noite: brilho vermelho em volta das luzes
                e.sat = 1.05f; e.contraste = 0.2f; e.ganho = new float[]{0.95f, 1.0f, 1.08f};
                e.sombra = new float[]{0.0f, 0.02f, 0.05f}; e.grao = 0.06f; e.vinheta = 0.2f; e.halo = 0.55f; break;
            case "slide": // cores saturadas, contraste alto
                e.sat = 1.4f; e.contraste = 0.35f; e.ganho = new float[]{1.0f, 1.0f, 1.04f}; e.grao = 0.025f; e.vinheta = 0.15f; break;
            case "anos70": // foto antiga, desbotada e amarelada
                e.sat = 0.7f; e.contraste = 0.0f; e.desbotar = 0.15f; e.cortarLuz = 0.08f; e.ganho = new float[]{1.08f, 1.0f, 0.8f};
                e.sombra = new float[]{0.05f, 0.02f, 0.0f}; e.luz = new float[]{0.03f, 0.02f, -0.04f}; e.grao = 0.06f; e.vinheta = 0.3f; break;
            default: return null;
        }
        return e;
    }

    /** Aplica o estilo. data: força (true) ou tira (false) a data no canto; null = o que o estilo pede. */
    static Bitmap aplicar(Bitmap b, String nome, Boolean data) {
        E e = estilo(nome);
        if (e == null) return b;
        if (e.moldura) b = quadrada(b);
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);

        // curvas por canal, numa tabela
        int[][] lut = new int[3][256];
        for (int c = 0; c < 3; c++) for (int i = 0; i < 256; i++) {
            double x = i / 255.0;
            double y = x - e.contraste * Math.sin(2 * Math.PI * x) / (2 * Math.PI);
            y = y + e.sombra[c] * (1 - y) * (1 - y) * 1.6 + e.luz[c] * y * y * 1.6;
            y = e.desbotar + y * (1 - e.desbotar - e.cortarLuz);
            lut[c][i] = (int) Math.round(Math.max(0, Math.min(1, y)) * 255);
        }
        // halo: as luzes fortes, borradas e avermelhadas
        int[] halo = e.halo > 0 ? halo(b, w, h) : null;
        float cx = w / 2f, cy = h / 2f, raio2 = cx * cx + cy * cy;
        long semente = 0x9E3779B97F4A7C15L ^ System.nanoTime();
        int graoI = Math.round(e.grao * 255);
        for (int y = 0; y < h; y++) {
            float dy = (y - cy) * (y - cy);
            for (int x = 0; x < w; x++) {
                int i = y * w + x, p = px[i];
                float r = ((p >> 16) & 255) * e.ganho[0], g = ((p >> 8) & 255) * e.ganho[1], bl = (p & 255) * e.ganho[2];
                if (e.pb != null) { float l = r * e.pb[0] + g * e.pb[1] + bl * e.pb[2]; r = g = bl = l; }
                else if (e.sat != 1f) { float l = 0.299f * r + 0.587f * g + 0.114f * bl; r = l + (r - l) * e.sat; g = l + (g - l) * e.sat; bl = l + (bl - l) * e.sat; }
                if (e.clarao > 0) { float d = 1f - Math.min(1f, ((x - cx) * (x - cx) + dy) / (raio2 * 0.35f)); float k = 1f + e.clarao * d * d; r *= k; g *= k; bl *= k; }
                int ri = lut[0][lim(r)], gi = lut[1][lim(g)], bi = lut[2][lim(bl)];
                if (halo != null) { int q = halo[i]; ri = lim(ri + ((q >> 16) & 255) * e.halo); gi = lim(gi + ((q >> 8) & 255) * e.halo * 0.35f); bi = lim(bi + (q & 255) * e.halo * 0.2f); }
                if (e.vinheta > 0) {
                    float d = ((x - cx) * (x - cx) + dy) / raio2; // 0 no centro, 1 nos cantos
                    float k = 1f - e.vinheta * d * d * 1.4f;
                    ri = lim(ri * k); gi = lim(gi * k); bi = lim(bi * k);
                }
                if (graoI > 0) {
                    semente ^= semente << 13; semente ^= semente >>> 7; semente ^= semente << 17;
                    // grão mais forte nos meios-tons, como no filme
                    int l = (ri + gi + bi) / 3;
                    int n = (int) ((semente & 511) - 256) * graoI / 256 * (128 - Math.abs(l - 128) / 2) / 128;
                    ri = lim(ri + n); gi = lim(gi + n); bi = lim(bi + n);
                }
                px[i] = (p & 0xff000000) | (ri << 16) | (gi << 8) | bi;
            }
        }
        Bitmap s = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        s.setPixels(px, 0, w, 0, 0, w, h);
        boolean comData = data != null ? data : e.data;
        if (comData) dataNoCanto(s);
        if (e.moldura) s = moldura(s);
        return s;
    }

    private static int lim(float v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }
    private static int lim(int v) { return v < 0 ? 0 : Math.min(255, v); }

    /** Só as partes bem claras, borradas: dá o brilho em volta das luzes. */
    private static int[] halo(Bitmap b, int w, int h) {
        int sw = Math.max(8, w / 16), sh = Math.max(8, h / 16);
        Bitmap p = Bitmap.createScaledBitmap(b, sw, sh, true);
        int[] q = new int[sw * sh];
        p.getPixels(q, 0, sw, 0, 0, sw, sh);
        for (int i = 0; i < q.length; i++) {
            int c = q[i], l = (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
            int v = l > 200 ? (l - 200) * 255 / 55 : 0;
            q[i] = 0xff000000 | (v << 16) | (v << 8) | v;
        }
        p.setPixels(q, 0, sw, 0, 0, sw, sh);
        // borrar: diminui mais e volta (bilinear), duas vezes
        Bitmap m = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(p, Math.max(2, sw / 3), Math.max(2, sh / 3), true), sw, sh, true);
        Bitmap g = Bitmap.createScaledBitmap(m, w, h, true);
        int[] o = new int[w * h];
        g.getPixels(o, 0, w, 0, 0, w, h);
        return o;
    }

    private static Bitmap quadrada(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), l = Math.min(w, h);
        return Bitmap.createBitmap(b, (w - l) / 2, (h - l) / 2, l, l);
    }

    /** Moldura de câmera instantânea: borda branca, mais larga embaixo. */
    private static Bitmap moldura(Bitmap b) {
        int l = b.getWidth(), borda = Math.round(l * 0.06f), baixo = Math.round(l * 0.24f);
        Bitmap s = Bitmap.createBitmap(l + 2 * borda, l + borda + baixo, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(s);
        c.drawColor(Color.rgb(246, 244, 238));
        c.drawBitmap(b, borda, borda, new Paint(Paint.FILTER_BITMAP_FLAG));
        return s;
    }

    /** Data laranja de câmera antiga, no canto de baixo à direita: '26 12 07. */
    private static void dataNoCanto(Bitmap s) {
        Calendar k = Calendar.getInstance();
        String t = String.format(java.util.Locale.ROOT, "'%02d %d %02d", k.get(Calendar.YEAR) % 100, k.get(Calendar.MONTH) + 1, k.get(Calendar.DAY_OF_MONTH));
        int w = s.getWidth(), h = s.getHeight();
        float tam = Math.min(w, h) * 0.045f;
        Canvas c = new Canvas(s);
        Paint brilho = new Paint(Paint.ANTI_ALIAS_FLAG);
        brilho.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        brilho.setTextSize(tam);
        brilho.setTextAlign(Paint.Align.RIGHT);
        brilho.setColor(Color.argb(170, 255, 90, 20));
        brilho.setMaskFilter(new BlurMaskFilter(tam * 0.25f, BlurMaskFilter.Blur.NORMAL));
        float x = w * 0.94f, y = h * 0.93f;
        c.drawText(t, x, y, brilho);
        Paint letra = new Paint(brilho);
        letra.setMaskFilter(null);
        letra.setColor(Color.rgb(255, 150, 50));
        c.drawText(t, x, y, letra);
    }
}
