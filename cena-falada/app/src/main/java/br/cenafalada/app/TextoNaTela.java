package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;

import androidx.media3.common.C;
import androidx.media3.common.OverlaySettings;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.StaticOverlaySettings;

import org.json.JSONObject;

/**
 * Um texto na tela: aparece de `ini` até `ini + dur` (ms contados do começo do clipe), no topo, centro ou base.
 * Estilos: caixa (letra com contorno sobre caixa escura), contorno (sem caixa), etiqueta (caixa da cor escolhida),
 * neon (letra colorida brilhando). Letras: forte, classica, manuscrita, maquina. Cores: branco, amarelo, rosa, azul, verde, laranja.
 * Animações: nenhuma, aparecer (surge e some devagar), subir (sobe e surge), crescer (salta do pequeno),
 * digitar (letra por letra), batida (pulsa nas batidas da música, em `batidas`, ms do clipe).
 * O tempo é medido a partir do primeiro quadro que este clipe desenha, seja qual for a contagem da biblioteca;
 * na prévia, `relogio` dá a posição do tocador.
 */
final class TextoNaTela extends BitmapOverlay {
    private final String texto;
    private final long iniUs, fimUs;
    private final String animacao;
    private final float x0, y0, ancoraY;
    private final java.util.function.LongSupplier relogio;
    private final long[] batidasUs;
    private long baseUs = C.TIME_UNSET;
    private long agoraUs;

    // desenho
    private final int largura, altura, lw, pad;
    private final TextPaint tp, contorno;
    private final Paint caixa;
    private final String estilo;
    private final Bitmap completo;
    private Bitmap parcial;
    private int letrasParcial = -1;

    TextoNaTela(JSONObject t, int w, int h, java.util.function.LongSupplier relogio) {
        this.relogio = relogio;
        texto = t.optString("texto", "");
        iniUs = t.optLong("ini") * 1000;
        long dur = t.optLong("dur", 3000);
        fimUs = dur <= 0 ? Long.MAX_VALUE : iniUs + dur * 1000;
        animacao = t.optString("animacao", "nenhuma");
        estilo = t.optString("estilo", "caixa");
        org.json.JSONArray bt = t.optJSONArray("batidas");
        batidasUs = new long[bt == null ? 0 : bt.length()];
        for (int i = 0; i < batidasUs.length; i++) batidasUs[i] = bt.optLong(i) * 1000;

        String tam = t.optString("tamanho", "medio");
        float fator = "gigante".equals(tam) ? 0.11f : "grande".equals(tam) ? 0.085f : "pequeno".equals(tam) ? 0.045f : 0.062f;
        float fonte = h * Math.min(w, h) / (float) Math.max(w, h) * fator;
        fonte = Math.max(18, Math.min(fonte, w * 0.12f));
        int cor = cor(t.optString("cor", "branco"));

        tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(fonte);
        tp.setTypeface(letra(t.optString("letra", "forte")));
        caixa = new Paint(Paint.ANTI_ALIAS_FLAG);
        contorno = new TextPaint(tp);
        contorno.setStyle(Paint.Style.STROKE);
        contorno.setStrokeJoin(Paint.Join.ROUND);
        contorno.setColor(Color.BLACK);
        switch (estilo) {
            case "contorno":
                tp.setColor(cor); contorno.setStrokeWidth(fonte * 0.14f); break;
            case "etiqueta":
                caixa.setColor(cor); tp.setColor(escura(cor) ? Color.WHITE : Color.BLACK); contorno.setStrokeWidth(0); break;
            case "neon":
                tp.setColor(cor); tp.setShadowLayer(fonte * 0.35f, 0, 0, cor);
                contorno.setStrokeWidth(fonte * 0.05f); contorno.setColor(Color.argb(200, 0, 0, 0)); break;
            default: // caixa
                tp.setColor(cor); caixa.setColor(Color.argb(150, 0, 0, 0)); contorno.setStrokeWidth(fonte * 0.08f); break;
        }
        largura = w; altura = h;
        int larguraMax = (int) (w * 0.9f);
        StaticLayout lay = layout(texto, tp, larguraMax);
        int m = 0;
        for (int i = 0; i < lay.getLineCount(); i++) m = Math.max(m, (int) Math.ceil(lay.getLineWidth(i)));
        lw = Math.max(1, m);
        pad = (int) (fonte * ("neon".equals(estilo) ? 0.6f : 0.35f));
        completo = desenhar(texto.length());

        String pos = t.optString("posicao", "base");
        y0 = "topo".equals(pos) ? 0.8f : "centro".equals(pos) ? 0f : -0.8f;
        ancoraY = "topo".equals(pos) ? 1f : "centro".equals(pos) ? 0f : -1f;
        x0 = 0;
    }

    static int cor(String nome) {
        switch (nome) {
            case "amarelo": return Color.rgb(255, 214, 10);
            case "rosa": return Color.rgb(255, 92, 168);
            case "azul": return Color.rgb(64, 156, 255);
            case "verde": return Color.rgb(60, 220, 120);
            case "laranja": return Color.rgb(255, 140, 30);
            case "vermelho": return Color.rgb(235, 50, 60);
            case "preto": return Color.rgb(20, 20, 20);
            default: return Color.WHITE;
        }
    }

    private static boolean escura(int c) { return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 < 140; }

    static Typeface letra(String nome) {
        switch (nome) {
            case "classica": return Typeface.create(Typeface.SERIF, Typeface.BOLD);
            case "manuscrita": return Typeface.create("cursive", Typeface.BOLD);
            case "maquina": return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
            default: return Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
        }
    }

    /** O texto com as primeiras `n` letras visíveis (as outras ocupam o lugar, transparentes, para nada pular). */
    private Bitmap desenhar(int n) {
        CharSequence s = texto, sc = texto;
        if (n < texto.length()) {
            SpannableString a = new SpannableString(texto), b = new SpannableString(texto);
            a.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), n, texto.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), n, texto.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s = a; sc = b;
        }
        StaticLayout lay = layout(s, tp, lw);
        Bitmap img = Bitmap.createBitmap(lw + 2 * pad, lay.getHeight() + 2 * pad, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(img);
        if (("caixa".equals(estilo) || "etiqueta".equals(estilo)) && (n > 0 || !"digitar".equals(animacao)))
            cv.drawRoundRect(new RectF(0, 0, img.getWidth(), img.getHeight()), pad, pad, caixa);
        cv.translate(pad, pad);
        if (contorno.getStrokeWidth() > 0) layout(sc, contorno, lw).draw(cv);
        lay.draw(cv);
        return img;
    }

    private static StaticLayout layout(CharSequence s, TextPaint tp, int largura) {
        if (Build.VERSION.SDK_INT >= 23) {
            return StaticLayout.Builder.obtain(s, 0, s.length(), tp, largura).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        }
        return new StaticLayout(s, tp, largura, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
    }

    /** Tempo dentro do clipe, em µs. */
    private long rel(long t) {
        if (baseUs == C.TIME_UNSET || (relogio == null && t < baseUs)) baseUs = t;
        return relogio != null ? relogio.getAsLong() * 1000 : t - baseUs;
    }

    @Override public Bitmap getBitmap(long t) {
        agoraUs = rel(t);
        if (!"digitar".equals(animacao)) return completo;
        // uma letra a cada 55 ms, no máximo metade do tempo do texto para escrever tudo
        long passou = agoraUs - iniUs;
        long total = fimUs == Long.MAX_VALUE ? 2_000_000 : (fimUs - iniUs) / 2;
        long porLetra = Math.min(55_000, total / Math.max(1, texto.length()));
        int n = passou <= 0 ? 0 : (int) Math.min(texto.length(), passou / Math.max(1, porLetra) + 1);
        if (n >= texto.length()) return completo;
        if (n != letrasParcial) { parcial = desenhar(n); letrasParcial = n; }
        return parcial;
    }

    @Override public OverlaySettings getOverlaySettings(long t) {
        long r = rel(t);
        StaticOverlaySettings.Builder b = new StaticOverlaySettings.Builder().setOverlayFrameAnchor(0, ancoraY);
        if (r < iniUs || r >= fimUs) return b.setBackgroundFrameAnchor(x0, y0).setAlphaScale(0f).build();
        float dentro = (r - iniUs) / 1000f;                       // ms desde que apareceu
        float falta = fimUs == Long.MAX_VALUE ? 1e9f : (fimUs - r) / 1000f; // ms até sumir
        float alfa = 1f, y = y0, esc = 1f;
        switch (animacao) {
            case "aparecer":
                alfa = Math.min(1f, Math.min(dentro / 350f, falta / 350f));
                break;
            case "subir": {
                float p = suave(Math.min(1f, dentro / 450f));
                y = y0 - 0.18f * (1 - p);
                alfa = Math.min(p, Math.min(1f, falta / 300f));
                break;
            }
            case "crescer": {
                float p = Math.min(1f, dentro / 380f);
                // passa um pouco do tamanho e volta: dá a sensação de salto
                esc = p < 0.7f ? 0.4f + 0.75f * (p / 0.7f) : 1.15f - 0.15f * ((p - 0.7f) / 0.3f);
                alfa = Math.min(1f, Math.min(dentro / 200f, falta / 250f));
                if (falta < 250) esc *= 0.85f + 0.15f * (falta / 250f);
                break;
            }
            case "digitar":
                alfa = Math.min(1f, falta / 250f);
                break;
            case "batida": {
                long ultima = Long.MIN_VALUE;
                for (long bt : batidasUs) { if (bt <= r) ultima = bt; else break; }
                if (ultima != Long.MIN_VALUE) {
                    float d = (r - ultima) / 1000f;
                    esc = 1f + 0.14f * (float) Math.exp(-d / 110f);
                }
                alfa = Math.min(1f, Math.min(dentro / 150f, falta / 200f));
                break;
            }
            default: break;
        }
        b.setBackgroundFrameAnchor(x0, y).setAlphaScale(Math.max(0f, Math.min(1f, alfa)));
        if (Math.abs(esc - 1f) > 0.001f) b.setScale(esc, esc);
        return b.build();
    }

    private static float suave(float p) { return p * p * (3 - 2 * p); }
}
