package br.aventuras.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** Desenho do lugar, só enfeite: fica escondido do leitor de tela e pode ser desligado. */
final class Cena extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path c = new Path();
    private String nome = "silencio";

    Cena(Context ctx) {
        super(ctx);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void mostra(String ambiente) {
        nome = ambiente;
        invalidate();
    }

    @Override protected void onDraw(Canvas k) {
        float w = getWidth(), a = getHeight(), r = a * 0.12f;
        c.reset();
        c.addRoundRect(new RectF(0, 0, w, a), r, r, Path.Direction.CW);
        k.clipPath(c);
        switch (nome) {
            case "mar": case "navio":
                ceu(k, w, a, 0xFF1B3B6F, 0xFFF2A65A);
                bola(k, w * 0.78f, a * 0.42f, a * 0.13f, 0xFFFFE2A8);
                if (nome.equals("navio")) navio(k, w * 0.36f, a * 0.70f, a * 0.55f);
                else palmeira(k, w * 0.16f, a * 0.74f, a * 0.5f);
                ondas(k, w, a, 0.68f, 0xFF1F6F8B);
                ondas(k, w, a, 0.80f, 0xFF17536B);
                break;
            case "submerso":
                ceu(k, w, a, 0xFF1C7C9C, 0xFF062A3F);
                p.setColor(0x66FFFFFF);
                Random b = new Random(4);
                for (int i = 0; i < 24; i++) k.drawCircle(b.nextFloat() * w, b.nextFloat() * a, 3 + b.nextFloat() * a * 0.03f, p);
                morro(k, w, a, 0.82f, 0xFFC9A66B);
                break;
            case "floresta": case "pantano": case "riacho": case "casa":
                boolean brejo = nome.equals("pantano");
                ceu(k, w, a, brejo ? 0xFF26352B : 0xFF7CC0D8, brejo ? 0xFF5D6B3C : 0xFFDDEFC4);
                morro(k, w, a, 0.62f, brejo ? 0xFF2F3B22 : 0xFF6BA368);
                for (int i = 0; i < 11; i++) arvore(k, w * (0.04f + i * 0.095f), a * (0.72f + (i % 3) * 0.05f), a * (0.42f + (i * 7 % 5) * 0.05f), brejo ? 0xFF1D2A18 : 0xFF2F6B3A);
                morro(k, w, a, 0.82f, brejo ? 0xFF39431F : 0xFF4C8C4A);
                if (nome.equals("casa")) casa(k, w * 0.5f, a * 0.86f, a * 0.5f);
                if (nome.equals("riacho")) ondas(k, w, a, 0.86f, 0xFF3F9BBF);
                break;
            case "vulcao":
                ceu(k, w, a, 0xFF1A0B12, 0xFF7A1E12);
                p.setColor(0xFF2A1418);
                triangulo(k, w * 0.12f, a, w * 0.44f, a * 0.28f, w * 0.56f, a * 0.28f, w * 0.9f, a);
                p.setColor(0xFFFF7A1A);
                triangulo(k, w * 0.46f, a, w * 0.47f, a * 0.28f, w * 0.53f, a * 0.28f, w * 0.60f, a);
                p.setColor(0xFFFFC24A);
                Random f = new Random(9);
                for (int i = 0; i < 30; i++) k.drawCircle(w * (0.3f + f.nextFloat() * 0.4f), a * f.nextFloat() * 0.4f, 2 + f.nextFloat() * a * 0.02f, p);
                break;
            case "caverna": case "cachoeira": case "vento": case "morcegos":
                ceu(k, w, a, 0xFF120E1A, 0xFF4A3B57);
                bola(k, w * 0.5f, a * 0.62f, a * 0.34f, nome.equals("vento") ? 0x33FFFFFF : 0x44FFC66B);
                if (nome.equals("cachoeira")) {
                    p.setColor(0xCC9FD8EA);
                    k.drawRect(w * 0.44f, 0, w * 0.56f, a, p);
                    bola(k, w * 0.5f, a * 0.95f, a * 0.22f, 0x99E6F7FC);
                }
                dentes(k, w, a);
                if (nome.equals("morcegos")) for (int i = 0; i < 7; i++) morcego(k, w * (0.18f + i * 0.11f), a * (0.38f + (i * 5 % 4) * 0.09f), a * 0.07f);
                break;
            default:
                ceu(k, w, a, 0xFF0B1B33, 0xFF12395B);
                p.setColor(0xFFF4F1E4);
                Random e = new Random(2);
                for (int i = 0; i < 40; i++) k.drawCircle(e.nextFloat() * w, e.nextFloat() * a, 1 + e.nextFloat() * a * 0.012f, p);
        }
    }

    private void ceu(Canvas k, float w, float a, int cima, int baixo) {
        p.setShader(new LinearGradient(0, 0, 0, a, cima, baixo, Shader.TileMode.CLAMP));
        k.drawRect(0, 0, w, a, p);
        p.setShader(null);
    }

    private void bola(Canvas k, float x, float y, float r, int cor) {
        p.setColor(cor);
        k.drawCircle(x, y, r, p);
    }

    private void ondas(Canvas k, float w, float a, float y, int cor) {
        p.setColor(cor);
        c.reset();
        c.moveTo(0, a);
        c.lineTo(0, a * y);
        float passo = w / 9;
        for (int i = 0; i < 9; i++) c.quadTo(i * passo + passo / 2, a * (y - 0.07f), (i + 1) * passo, a * y);
        c.lineTo(w, a);
        c.close();
        k.drawPath(c, p);
    }

    private void morro(Canvas k, float w, float a, float y, int cor) {
        p.setColor(cor);
        c.reset();
        c.moveTo(0, a);
        c.lineTo(0, a * y);
        c.cubicTo(w * 0.3f, a * (y - 0.14f), w * 0.6f, a * (y + 0.1f), w, a * (y - 0.05f));
        c.lineTo(w, a);
        c.close();
        k.drawPath(c, p);
    }

    private void triangulo(Canvas k, float... v) {
        c.reset();
        c.moveTo(v[0], v[1]);
        for (int i = 2; i < v.length; i += 2) c.lineTo(v[i], v[i + 1]);
        c.close();
        k.drawPath(c, p);
    }

    private void arvore(Canvas k, float x, float y, float t, int cor) {
        p.setColor(0xFF4A3220);
        k.drawRect(x - t * 0.04f, y - t * 0.3f, x + t * 0.04f, y, p);
        p.setColor(cor);
        triangulo(k, x - t * 0.24f, y - t * 0.22f, x, y - t * 0.72f, x + t * 0.24f, y - t * 0.22f);
        triangulo(k, x - t * 0.18f, y - t * 0.5f, x, y - t, x + t * 0.18f, y - t * 0.5f);
    }

    private void palmeira(Canvas k, float x, float y, float t) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF5B3A1E);
        p.setStrokeWidth(t * 0.07f);
        c.reset();
        c.moveTo(x, y + t * 0.2f);
        c.quadTo(x + t * 0.05f, y - t * 0.5f, x + t * 0.25f, y - t * 0.8f);
        k.drawPath(c, p);
        p.setColor(0xFF1F5B33);
        for (int i = 0; i < 6; i++) {
            double g = Math.PI * (0.05 + i * 0.18);
            c.reset();
            c.moveTo(x + t * 0.25f, y - t * 0.8f);
            c.quadTo(x + t * 0.25f + (float) Math.cos(g) * t * 0.3f, y - t * (0.8f + (float) Math.sin(g) * 0.3f),
                    x + t * 0.25f + (float) Math.cos(g) * t * 0.5f, y - t * (0.68f + (float) Math.sin(g) * 0.1f));
            k.drawPath(c, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void navio(Canvas k, float x, float y, float t) {
        p.setColor(0xFF3E2413);
        triangulo(k, x - t * 0.62f, y - t * 0.12f, x + t * 0.68f, y - t * 0.16f, x + t * 0.45f, y + t * 0.2f, x - t * 0.45f, y + t * 0.2f);
        k.drawRect(x - t * 0.03f, y - t, x + t * 0.03f, y, p);
        k.drawRect(x + t * 0.32f, y - t * 0.8f, x + t * 0.37f, y, p);
        p.setColor(0xFFF4E9D0);
        triangulo(k, x - t * 0.06f, y - t * 0.92f, x - t * 0.5f, y - t * 0.24f, x - t * 0.06f, y - t * 0.24f);
        triangulo(k, x + t * 0.06f, y - t * 0.92f, x + t * 0.28f, y - t * 0.24f, x + t * 0.06f, y - t * 0.24f);
        triangulo(k, x + t * 0.39f, y - t * 0.74f, x + t * 0.62f, y - t * 0.24f, x + t * 0.39f, y - t * 0.24f);
        p.setColor(0xFF111111);
        k.drawRect(x + t * 0.03f, y - t, x + t * 0.24f, y - t * 0.89f, p);
    }

    private void casa(Canvas k, float x, float y, float t) {
        p.setColor(0xFFB5563C);
        k.drawRect(x - t * 0.45f, y - t * 0.5f, x + t * 0.45f, y, p);
        p.setColor(0xFF5B2A1E);
        triangulo(k, x - t * 0.55f, y - t * 0.5f, x, y - t * 0.92f, x + t * 0.55f, y - t * 0.5f);
        k.drawRect(x - t * 0.09f, y - t * 0.32f, x + t * 0.09f, y, p);
        p.setColor(0xFFFFE08A);
        k.drawRect(x - t * 0.34f, y - t * 0.36f, x - t * 0.18f, y - t * 0.2f, p);
        k.drawRect(x + t * 0.18f, y - t * 0.36f, x + t * 0.34f, y - t * 0.2f, p);
    }

    private void dentes(Canvas k, float w, float a) {
        Random r = new Random(7);
        p.setColor(0xFF1E1728);
        float l = w / 14;
        for (int i = -1; i < 15; i++) {
            float x = i * l, t = a * (0.18f + r.nextFloat() * 0.26f), s = a * (0.10f + r.nextFloat() * 0.18f);
            triangulo(k, x, 0, x + l * 0.6f, t, x + l * 1.2f, 0);
            triangulo(k, x, a, x + l * 0.6f, a - s, x + l * 1.2f, a);
        }
    }

    private void morcego(Canvas k, float x, float y, float t) {
        p.setColor(0xFF08060C);
        triangulo(k, x, y + t * 0.5f, x - t * 1.6f, y - t * 0.6f, x - t * 0.7f, y - t * 0.1f, x, y - t * 0.5f, x + t * 0.7f, y - t * 0.1f, x + t * 1.6f, y - t * 0.6f);
    }
}
