package br.lancador.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * 2.5: a área de escrever em braille com seis dedos. Cada dedo que encosta vira o ponto mais perto (pela calibragem);
 * quando todos os dedos saem, a combinação vira uma letra. Deslizar faz os comandos (espaço, apagar, nova linha, sair...).
 * Com o TalkBack ligado, só funciona se o Ajudante liberar o toque nesta área (Braille.liberarToque).
 */
class BrailleTeclas extends View {
    interface Ouvinte {
        void combinacao(int pontos);
        /** dedos: quantos dedos deslizaram; lado: 'd' direita, 'e' esquerda, 'c' cima, 'b' baixo. */
        void deslizou(int dedos, char lado);
        void calibrou();
    }

    private final Ouvinte ouvinte;
    private final SparseArray<float[]> inicio = new SparseArray<>();
    private int pontos, maxDedos;
    private float maiorMovimento;
    private float somaDx, somaDy;
    boolean calibrando;
    private float[] pos;
    private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);

    BrailleTeclas(Context c, Ouvinte o) {
        super(c);
        ouvinte = o;
        setBackgroundColor(0xFF0B0F1C);
        recarregar();
    }

    void recarregar() { pos = Braille.posicoes(getContext()); invalidate(); }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private int pontoMaisPerto(float x, float y) {
        float w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
        int melhor = 1;
        double dist = Double.MAX_VALUE;
        for (int k = 0; k < 6; k++) {
            double dx = x / w - pos[k * 2], dy = (y / h - pos[k * 2 + 1]) * (h / w);
            double d = dx * dx + dy * dy;
            if (d < dist) { dist = d; melhor = k + 1; }
        }
        return melhor;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int i = e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                inicio.clear();
                pontos = 0; maxDedos = 0; maiorMovimento = 0; somaDx = 0; somaDy = 0;
                // continua
            case MotionEvent.ACTION_POINTER_DOWN: {
                inicio.put(e.getPointerId(i), new float[]{e.getX(i), e.getY(i)});
                maxDedos = Math.max(maxDedos, e.getPointerCount());
                if (calibrando) {
                    if (e.getPointerCount() >= 6) {
                        float[][] d = new float[6][];
                        for (int k = 0; k < 6; k++) d[k] = new float[]{e.getX(k) / Math.max(1, getWidth()), e.getY(k) / Math.max(1, getHeight())};
                        Braille.calibrar(getContext(), d);
                        calibrando = false;
                        recarregar();
                        pontos = -1; // esta vez não escreve
                        ouvinte.calibrou();
                    }
                    return true;
                }
                int p = pontoMaisPerto(e.getX(i), e.getY(i));
                if ((pontos & (1 << (p - 1))) == 0 && pontos >= 0) Braille.somPonto(getContext(), p);
                if (pontos >= 0) pontos |= 1 << (p - 1);
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                for (int k = 0; k < e.getPointerCount(); k++) {
                    float[] s = inicio.get(e.getPointerId(k));
                    if (s == null) continue;
                    maiorMovimento = Math.max(maiorMovimento, (float) Math.hypot(e.getX(k) - s[0], e.getY(k) - s[1]));
                }
                return true;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP: {
                float[] s = inicio.get(e.getPointerId(i));
                if (s != null) { somaDx += e.getX(i) - s[0]; somaDy += e.getY(i) - s[1]; }
                if (e.getActionMasked() == MotionEvent.ACTION_UP) terminar();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                inicio.clear(); pontos = 0; invalidate();
                return true;
        }
        return true;
    }

    private void terminar() {
        int p = pontos;
        pontos = 0;
        invalidate();
        if (calibrando || p < 0) return;
        if (maiorMovimento > dp(60)) {
            char lado = Math.abs(somaDx) > Math.abs(somaDy) ? (somaDx > 0 ? 'd' : 'e') : (somaDy > 0 ? 'b' : 'c');
            ouvinte.deslizou(maxDedos, lado);
            return;
        }
        if (p != 0) ouvinte.combinacao(p);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        // para quem enxerga um pouco: os seis pontos, acesos quando tocados
        float w = getWidth(), h = getHeight();
        for (int k = 0; k < 6; k++) {
            boolean aceso = pontos > 0 && (pontos & (1 << k)) != 0;
            tinta.setStyle(Paint.Style.FILL);
            tinta.setColor(aceso ? 0xFFFFC43D : 0x33FFFFFF);
            float x = pos[k * 2] * w, y = pos[k * 2 + 1] * h;
            c.drawCircle(x, y, dp(34), tinta);
            tinta.setColor(Color.WHITE);
            tinta.setTextSize(dp(22));
            tinta.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(k + 1), x, y + dp(8), tinta);
        }
    }
}
