package br.figurinhas.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Monta a figurinha 512x512: a imagem enquadrada (inteira ou preenchendo) e o texto escrito, com contorno. */
final class Desenho {
    private Desenho() {}

    static final int L = WebP.LADO;

    /** enquadrar: "inteira" (cabe tudo, sobra transparente) ou "preencher" (cobre o quadrado, corta as sobras). */
    static Bitmap figurinha(Bitmap fonte, String enquadrar, String escrito, String posicao) {
        Bitmap b = Bitmap.createBitmap(L, L, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        if (fonte != null) {
            float w = fonte.getWidth(), h = fonte.getHeight();
            boolean preencher = "preencher".equals(enquadrar);
            float esc = preencher ? Math.max(L / w, L / h) : Math.min(L / w, L / h);
            float dw = w * esc, dh = h * esc;
            RectF dest = new RectF((L - dw) / 2f, (L - dh) / 2f, (L + dw) / 2f, (L + dh) / 2f);
            cv.drawBitmap(fonte, new Rect(0, 0, fonte.getWidth(), fonte.getHeight()), dest, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        }
        escrever(cv, escrito, posicao);
        return b;
    }

    static void escrever(Canvas cv, String escrito, String posicao) {
        escrito = escrito == null ? "" : escrito.trim();
        if (escrito.isEmpty()) return;
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        int largura = L - 32;
        int maxAltura = "meio".equals(posicao) ? L - 32 : (int) (L * 0.42f);
        float tam = 72;
        StaticLayout lay;
        do {
            p.setTextSize(tam);
            lay = StaticLayout.Builder.obtain(escrito, 0, escrito.length(), p, largura).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0, 0.95f).build();
            tam -= 4;
        } while (lay.getHeight() > maxAltura && tam > 18);
        float y = "cima".equals(posicao) ? 14 : "meio".equals(posicao) ? (L - lay.getHeight()) / 2f : L - 14 - lay.getHeight();
        cv.save();
        cv.translate(16, y);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(Math.max(5, p.getTextSize() / 6.5f));
        p.setColor(Color.BLACK);
        lay.draw(cv);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        lay.draw(cv);
        cv.restore();
    }

    /** Reduz uma imagem grande para no máximo lado x lado (mantém a proporção). */
    static Bitmap reduzir(Bitmap b, int lado) {
        int w = b.getWidth(), h = b.getHeight();
        if (w <= lado && h <= lado) return b;
        float e = Math.min(lado / (float) w, lado / (float) h);
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * e)), Math.max(1, Math.round(h * e)), true);
    }
}
