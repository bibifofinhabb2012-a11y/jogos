package br.aventuras.app.motor;

import java.util.Random;

/** Todos os sons do app, feitos por conta (nada gravado, nada baixado). Mono, 22050 Hz, 16 bits. */
public final class Sintetizador {
    public static final int TAXA = 22050;

    public static final String[] EFEITOS = {"agua", "anao", "ancora", "areia", "batida", "batida_seca", "bau", "bipe", "cavar", "chave", "comer",
            "dragao", "explosao", "faca", "ferro", "fim", "gaveta", "gigante", "lanterna", "lanterna_fraca", "largar", "latido", "magia", "mar", "moeda",
            "morcegos", "morte", "navio", "papel", "passaro", "passos", "passos_atras", "pegar", "pirata", "planta", "porta_abre", "porta_fecha",
            "queda", "serpente", "serrote", "sino", "sirene", "tesouro", "urso", "varinha", "vidro", "vitoria", "voz"};

    public static final String[] AMBIENTES = {"cachoeira", "casa", "caverna", "floresta", "mar", "morcegos", "navio", "pantano", "riacho",
            "silencio", "submerso", "vento", "vulcao"};

    private final float[] b;
    private final Random r;

    private Sintetizador(double segundos, String nome) {
        b = new float[(int) (segundos * TAXA)];
        r = new Random(nome.hashCode());
    }

    // ---------------------------------------------------------------- peças

    /** Tom que vai de f1 a f2, com ataque curto e queda até sumir. */
    private void tom(double t0, double dur, double f1, double f2, double vol) {
        int n = (int) (dur * TAXA), i0 = (int) (t0 * TAXA);
        double fase = 0;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double x = (double) i / n;
            fase += 2 * Math.PI * (f1 + (f2 - f1) * x) / TAXA;
            b[i0 + i] += (float) (vol * Math.sin(fase) * Math.min(1, i / 60.0) * Math.exp(-4.5 * x) * (1 - x));
        }
    }

    /** Tom sustentado, com vibrato, timbre de serra suave: vozes de bicho e de gente. */
    private void garganta(double t0, double dur, double f1, double f2, double aspereza, double vol) {
        int n = (int) (dur * TAXA), i0 = (int) (t0 * TAXA);
        double fase = 0, filtro = 0, trem = 0;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double x = (double) i / n;
            trem += (r.nextDouble() * 2 - 1 - trem) * 0.02;
            fase += (f1 + (f2 - f1) * x) * (1 + trem * aspereza) / TAXA;
            double s = 2 * (fase - Math.floor(fase)) - 1 + (r.nextDouble() * 2 - 1) * aspereza * 0.6;
            filtro += (s - filtro) * 0.18;
            b[i0 + i] += (float) (vol * filtro * Math.sin(Math.PI * Math.pow(x, 0.6)));
        }
    }

    /** Ruído entre duas frequências de corte; forma 0 = queda, 1 = sobe e desce. */
    private void ruido(double t0, double dur, double grave, double agudo, double vol, int forma) {
        int n = (int) (dur * TAXA), i0 = (int) (t0 * TAXA);
        double a = 1 - Math.exp(-2 * Math.PI * agudo / TAXA), g = 1 - Math.exp(-2 * Math.PI * grave / TAXA), p1 = 0, p2 = 0, p3 = 0;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double x = (double) i / n;
            p1 += (r.nextDouble() * 2 - 1 - p1) * a;
            p2 += (p1 - p2) * a;
            p3 += (p2 - p3) * g;
            double e = forma == 0 ? Math.min(1, i / 40.0) * Math.exp(-5 * x) : Math.sin(Math.PI * x);
            b[i0 + i] += (float) (vol * (p2 - p3) * e);
        }
    }

    private void sininho(double t0, double f, double dur, double vol) {
        double[] m = {1, 2.76, 5.4, 8.93};
        for (int k = 0; k < m.length; k++) if (f * m[k] < TAXA / 2.2) tom(t0, dur / (1 + k * 0.7), f * m[k], f * m[k], vol / (1 + k * 1.2));
    }

    private void baque(double t0, double f, double vol) {
        tom(t0, 0.25, f * 1.6, f * 0.7, vol);
        ruido(t0, 0.05, 100, 2500, vol * 0.8, 0);
    }

    private void rangido(double t0, double dur, double f, double vol) {
        int n = (int) (dur * TAXA), i0 = (int) (t0 * TAXA);
        double fase = 0, y1 = 0, y2 = 0;
        // estalos cada vez mais juntos passando por uma ressonância de madeira
        double w = 2 * Math.PI * f * 3 / TAXA, q = 0.985;
        for (int i = 0; i < n && i0 + i < b.length; i++) {
            double x = (double) i / n;
            fase += f * (0.25 + 0.35 * Math.sin(Math.PI * x)) * (1 + 0.2 * r.nextDouble()) / TAXA;
            double imp = 0;
            if (fase > 1) {
                fase -= 1;
                imp = 0.6 + 0.4 * r.nextDouble();
            }
            double y = imp + 2 * q * Math.cos(w) * y1 - q * q * y2;
            y2 = y1;
            y1 = y;
            b[i0 + i] += (float) (vol * 0.35 * y * Math.sin(Math.PI * x));
        }
    }

    private void gota(double t0, double vol) {
        double f = 700 + r.nextInt(900);
        tom(t0, 0.09, f, f * 1.7, vol);
        tom(t0 + 0.17, 0.09, f, f * 1.7, vol * 0.35);
        tom(t0 + 0.34, 0.09, f, f * 1.7, vol * 0.15);
    }

    private void pio(double t0, double vol) {
        double f = 2300 + r.nextInt(1500);
        int n = 2 + r.nextInt(4);
        for (int i = 0; i < n; i++) tom(t0 + i * 0.11, 0.09, f, f * (0.8 + r.nextDouble() * 0.6), vol);
    }

    private void onda(double t0, double dur, double vol) {
        ruido(t0, dur, 60, 700, vol, 1);
        ruido(t0 + dur * 0.35, dur * 0.65, 900, 5000, vol * 0.35, 1);
    }

    private void eco(double atraso, double volta) {
        int d = (int) (atraso * TAXA);
        for (int i = d; i < b.length; i++) b[i] += (float) (b[i - d] * volta);
    }

    /** Leva ao pico pedido e converte. */
    private short[] pronto(double pico) {
        double m = 1e-9;
        for (float v : b) m = Math.max(m, Math.abs(v));
        short[] s = new short[b.length];
        int borda = Math.min(200, b.length / 4);
        for (int i = 0; i < s.length; i++) {
            double e = Math.min(1, Math.min(i, s.length - 1 - i) / (double) borda);
            s[i] = (short) (b[i] / m * pico * 32767 * e);
        }
        return s;
    }

    /** Emenda o fim no começo para tocar em volta sem estalo. */
    private short[] volta(double pico) {
        int c = TAXA;
        float[] a = new float[b.length - c];
        for (int i = 0; i < a.length; i++) {
            double k = i < c ? (double) i / c : 1;
            a[i] = (float) (b[i] * Math.sqrt(k) + (i < c ? b[a.length + i] * Math.sqrt(1 - k) : 0));
        }
        double m = 1e-9;
        for (float v : a) m = Math.max(m, Math.abs(v));
        short[] s = new short[a.length];
        for (int i = 0; i < s.length; i++) s[i] = (short) (a[i] / m * pico * 32767);
        return s;
    }

    // ---------------------------------------------------------------- efeitos

    public static short[] efeito(String nome) {
        Sintetizador s;
        switch (nome) {
            case "passos":
                s = new Sintetizador(0.75, nome);
                for (int i = 0; i < 2; i++) {
                    s.ruido(i * 0.36, 0.09, 80, 900, 1, 0);
                    s.ruido(i * 0.36 + 0.07, 0.08, 300, 2500, 0.5, 0);
                }
                return s.pronto(0.4);
            case "passos_atras":
                s = new Sintetizador(2.2, nome);
                for (int i = 0; i < 5; i++) s.ruido(i * 0.38, 0.1, 80, 600, 0.3 + i * 0.12, 0);
                s.eco(0.13, 0.4);
                return s.pronto(0.4);
            case "batida":
                s = new Sintetizador(1.1, nome);
                for (int i = 0; i < 3; i++) s.baque(i * 0.27, 130, 1);
                return s.pronto(0.7);
            case "batida_seca":
                s = new Sintetizador(0.3, nome);
                s.baque(0, 90, 1);
                return s.pronto(0.5);
            case "porta_abre":
                s = new Sintetizador(1.6, nome);
                s.ruido(0, 0.04, 800, 5000, 1, 0);
                s.rangido(0.12, 1.3, 190, 1);
                return s.pronto(0.55);
            case "porta_fecha":
                s = new Sintetizador(1.3, nome);
                s.rangido(0, 0.7, 210, 0.7);
                s.baque(0.75, 70, 1.4);
                return s.pronto(0.65);
            case "gaveta":
                s = new Sintetizador(0.7, nome);
                s.ruido(0, 0.45, 200, 1600, 1, 1);
                s.baque(0.45, 160, 0.7);
                return s.pronto(0.5);
            case "bipe":
                s = new Sintetizador(0.18, nome);
                s.tom(0, 0.17, 880, 880, 0.6);
                return s.pronto(0.35);
            case "chave":
                s = new Sintetizador(0.9, nome);
                for (int i = 0; i < 5; i++) s.sininho(i * 0.07, 2100 + s.r.nextInt(1500), 0.25, 0.5);
                s.ruido(0.5, 0.03, 1000, 6000, 1, 0);
                s.baque(0.58, 300, 0.7);
                return s.pronto(0.5);
            case "bau":
                s = new Sintetizador(1.9, nome);
                s.rangido(0, 1.1, 120, 1.1);
                s.baque(1.15, 85, 1);
                return s.pronto(0.6);
            case "ferro":
                s = new Sintetizador(1.8, nome);
                s.sininho(0, 310, 1.2, 1);
                s.rangido(0.4, 1.2, 330, 0.8);
                return s.pronto(0.55);
            case "moeda":
                s = new Sintetizador(0.9, nome);
                for (int i = 0; i < 4; i++) s.sininho(i * 0.09 + s.r.nextDouble() * 0.03, 2600 + 260 * i, 0.5, 0.6);
                return s.pronto(0.45);
            case "tesouro":
                s = new Sintetizador(1.8, nome);
                double[] acorde = {659, 784, 988, 1319, 1568};
                for (int i = 0; i < acorde.length; i++) s.sininho(i * 0.11, acorde[i], 1.2, 0.7);
                return s.pronto(0.5);
            case "vitoria":
                s = new Sintetizador(2.8, nome);
                double[] fanfarra = {523, 659, 784, 1047, 784, 1047};
                for (int i = 0; i < fanfarra.length; i++) {
                    s.garganta(i * 0.22, i == 5 ? 1.4 : 0.22, fanfarra[i], fanfarra[i], 0, 0.7);
                    s.garganta(i * 0.22, i == 5 ? 1.4 : 0.22, fanfarra[i] / 2, fanfarra[i] / 2, 0, 0.5);
                }
                return s.pronto(0.55);
            case "fim":
                s = new Sintetizador(1.8, nome);
                s.sininho(0, 523, 1, 0.7);
                s.sininho(0.35, 392, 1.4, 0.7);
                return s.pronto(0.45);
            case "morte":
                s = new Sintetizador(2.4, nome);
                double[] cai = {392, 370, 349, 262};
                for (int i = 0; i < cai.length; i++) s.garganta(i * 0.35, i == 3 ? 1.2 : 0.34, cai[i] / 2, cai[i] / 2 * (i == 3 ? 0.9 : 1), 0.02, 1);
                return s.pronto(0.55);
            case "pegar":
                s = new Sintetizador(0.25, nome);
                s.tom(0, 0.12, 440, 660, 0.7);
                s.tom(0.09, 0.14, 660, 880, 0.7);
                return s.pronto(0.35);
            case "largar":
                s = new Sintetizador(0.35, nome);
                s.tom(0, 0.12, 560, 380, 0.5);
                s.baque(0.09, 140, 0.8);
                return s.pronto(0.4);
            case "agua":
                s = new Sintetizador(1.2, nome);
                s.ruido(0, 0.7, 300, 3500, 1, 0);
                for (int i = 0; i < 9; i++) s.gota(0.1 + s.r.nextDouble() * 0.7, 0.25);
                return s.pronto(0.5);
            case "mar":
                s = new Sintetizador(3.2, nome);
                s.onda(0, 3.1, 1);
                return s.pronto(0.5);
            case "navio":
                s = new Sintetizador(2, nome);
                s.rangido(0, 1.1, 95, 1);
                s.rangido(1, 0.9, 130, 0.7);
                return s.pronto(0.5);
            case "ancora":
                s = new Sintetizador(2.4, nome);
                for (int i = 0; i < 22; i++) s.sininho(i * 0.06, 420 + s.r.nextInt(160), 0.14, 0.4);
                s.ruido(1.35, 0.9, 200, 3000, 1.5, 0);
                s.baque(1.35, 60, 1);
                return s.pronto(0.6);
            case "areia":
                s = new Sintetizador(2.4, nome);
                s.ruido(0, 2.2, 700, 4500, 1, 1);
                for (int i = 0; i < 7; i++) s.tom(0.3 + i * 0.25, 0.16, 130, 240, 0.35);
                return s.pronto(0.45);
            case "cavar":
                s = new Sintetizador(1.8, nome);
                for (int i = 0; i < 3; i++) {
                    s.sininho(i * 0.55, 900, 0.12, 0.3);
                    s.ruido(i * 0.55, 0.3, 150, 2200, 1, 0);
                    s.ruido(i * 0.55 + 0.24, 0.2, 700, 4000, 0.4, 0);
                }
                return s.pronto(0.55);
            case "papel":
                s = new Sintetizador(0.7, nome);
                s.ruido(0, 0.3, 1500, 8000, 1, 1);
                s.ruido(0.28, 0.35, 1200, 7000, 0.7, 1);
                return s.pronto(0.35);
            case "morcegos":
                s = new Sintetizador(2.2, nome);
                for (int i = 0; i < 30; i++) {
                    double f = 4200 + s.r.nextInt(3200);
                    s.tom(s.r.nextDouble() * 1.9, 0.05, f, f * 0.75, 0.5);
                }
                for (int i = 0; i < 26; i++) s.ruido(i * 0.075, 0.06, 150, 1200, 0.9, 0);
                return s.pronto(0.5);
            case "passaro":
                s = new Sintetizador(1.3, nome);
                s.pio(0, 0.8);
                s.pio(0.6, 0.7);
                return s.pronto(0.4);
            case "serpente":
                s = new Sintetizador(1.7, nome);
                s.ruido(0, 1.1, 3000, 9000, 1, 1);
                s.ruido(1.1, 0.5, 3000, 9000, 0.7, 1);
                return s.pronto(0.45);
            case "dragao":
                s = new Sintetizador(2.6, nome);
                s.garganta(0, 2.2, 95, 48, 0.9, 1.5);
                s.garganta(0.05, 2.1, 63, 40, 0.9, 1.2);
                s.ruido(0.7, 1.8, 200, 2600, 1, 1);
                s.eco(0.19, 0.35);
                return s.pronto(0.7);
            case "urso":
                s = new Sintetizador(1.6, nome);
                s.garganta(0, 0.6, 85, 110, 0.8, 1);
                s.garganta(0.55, 0.95, 120, 62, 0.8, 1.3);
                return s.pronto(0.6);
            case "gigante":
                s = new Sintetizador(2.2, nome);
                for (int i = 0; i < 3; i++) s.baque(i * 0.5, 48, 1.4);
                s.garganta(1.3, 0.8, 75, 58, 0.5, 1);
                return s.pronto(0.65);
            case "anao":
                s = new Sintetizador(1.1, nome);
                for (int i = 0; i < 5; i++) s.ruido(i * 0.09, 0.05, 200, 1800, 0.8, 0);
                s.garganta(0.5, 0.22, 330, 420, 0.15, 1);
                s.garganta(0.74, 0.28, 400, 290, 0.15, 1);
                return s.pronto(0.5);
            case "faca":
                s = new Sintetizador(0.9, nome);
                s.ruido(0, 0.28, 1800, 8000, 1.4, 1);
                s.sininho(0.28, 1750, 0.5, 0.8);
                return s.pronto(0.5);
            case "pirata":
                s = new Sintetizador(2, nome);
                double[] har = {0, 0.32, 0.75, 1.05, 1.35};
                for (double t : har) s.garganta(t, 0.27, 175, 118, 0.35, 1);
                s.eco(0.16, 0.3);
                return s.pronto(0.6);
            case "voz":
                s = new Sintetizador(1.7, nome);
                s.garganta(0, 0.75, 110, 92, 0.5, 0.8);
                s.ruido(0.1, 0.7, 600, 2600, 0.8, 1);
                s.eco(0.23, 0.5);
                return s.pronto(0.4);
            case "magia":
                s = new Sintetizador(1.7, nome);
                for (int i = 0; i < 14; i++) s.tom(i * 0.06, 0.5, 500 * Math.pow(1.122, i), 520 * Math.pow(1.122, i), 0.4);
                s.eco(0.11, 0.35);
                return s.pronto(0.45);
            case "varinha":
                s = new Sintetizador(0.6, nome);
                s.ruido(0, 0.4, 700, 5000, 1, 1);
                s.tom(0.1, 0.4, 900, 1700, 0.25);
                return s.pronto(0.4);
            case "lanterna":
                s = new Sintetizador(0.2, nome);
                s.ruido(0, 0.02, 1500, 9000, 1, 0);
                s.ruido(0.07, 0.03, 900, 6000, 1.2, 0);
                s.tom(0.07, 0.08, 900, 700, 0.3);
                return s.pronto(0.5);
            case "lanterna_fraca":
                s = new Sintetizador(1.5, nome);
                for (int i = 0; i < 4; i++) {
                    s.ruido(i * 0.3, 0.03, 1200, 8000, 0.8, 0);
                    s.tom(i * 0.3, 0.28, 520 - 90 * i, 480 - 90 * i, 0.6);
                }
                return s.pronto(0.5);
            case "sino":
                s = new Sintetizador(3.4, nome);
                for (int i = 0; i < 2; i++) {
                    s.sininho(i * 1.3, 196, 2, 1);
                    s.sininho(i * 1.3, 247, 1.8, 0.5);
                }
                return s.pronto(0.65);
            case "explosao":
                s = new Sintetizador(3, nome);
                s.ruido(0, 2.7, 25, 500, 3, 0);
                s.ruido(0, 1, 100, 5000, 1.5, 0);
                s.tom(0, 1.4, 85, 26, 1.2);
                for (int i = 0; i < 20; i++) s.ruido(0.7 + s.r.nextDouble() * 2, 0.08, 200, 2000, 0.4, 0);
                return s.pronto(0.85);
            case "queda":
                s = new Sintetizador(1.9, nome);
                s.tom(0, 1.7, 1150, 160, 0.7);
                s.baque(1.2, 60, 1.6);
                return s.pronto(0.6);
            case "vidro":
                s = new Sintetizador(1.2, nome);
                s.ruido(0, 0.12, 2000, 9000, 1.2, 0);
                for (int i = 0; i < 16; i++) s.sininho(s.r.nextDouble() * 0.6, 2400 + s.r.nextInt(3500), 0.25, 0.35);
                return s.pronto(0.5);
            case "comer":
                s = new Sintetizador(1.1, nome);
                for (int i = 0; i < 4; i++) s.ruido(i * 0.24, 0.12, 500, 3500, 1, 0);
                return s.pronto(0.45);
            case "planta":
                s = new Sintetizador(1.8, nome);
                s.rangido(0, 1.6, 150, 0.7);
                s.tom(0, 1.7, 120, 520, 0.9);
                s.ruido(0.2, 1.4, 900, 5000, 0.5, 1);
                return s.pronto(0.5);
            case "serrote":
                s = new Sintetizador(1.9, nome);
                for (int i = 0; i < 6; i++) s.ruido(i * 0.3, 0.24, i % 2 == 0 ? 1200 : 800, i % 2 == 0 ? 5000 : 3500, 1, 1);
                s.sininho(1.75, 1800, 0.12, 0.6);
                return s.pronto(0.45);
            case "sirene":
                s = new Sintetizador(2.4, nome);
                for (int i = 0; i < 3; i++) {
                    s.tom(i * 0.8, 0.45, 500, 950, 0.8);
                    s.tom(i * 0.8 + 0.4, 0.45, 950, 500, 0.8);
                }
                return s.pronto(0.4);
            case "latido":
                s = new Sintetizador(1.5, nome);
                for (int i = 0; i < 4; i++) {
                    double t = i * 0.3 + (i % 2) * 0.05;
                    s.tom(t, 0.14, 520, 260, 0.9);
                    s.ruido(t, 0.12, 300, 1800, 0.8, 0);
                }
                return s.pronto(0.55);
            default:
                throw new IllegalArgumentException("Som desconhecido: " + nome);
        }
    }

    // ---------------------------------------------------------------- fundos, para tocar em volta

    public static short[] ambiente(String nome) {
        double d = nome.equals("silencio") ? 2 : 11;
        Sintetizador s = new Sintetizador(d, "fundo " + nome);
        switch (nome) {
            case "silencio":
                return new short[TAXA];
            case "mar":
                for (int i = 0; i < 4; i++) s.onda(i * 2.6, 3.6, 0.8 + s.r.nextDouble() * 0.4);
                s.ruido(0, d * 2, 60, 500, 0.25, 1);
                return s.volta(0.4);
            case "navio":
                for (int i = 0; i < 3; i++) s.onda(i * 3.6, 4, 0.7);
                for (int i = 0; i < 4; i++) s.rangido(0.8 + i * 2.5 + s.r.nextDouble(), 0.9, 85 + s.r.nextInt(50), 0.12);
                return s.volta(0.35);
            case "riacho":
                s.ruido(-0.0, d * 2, 400, 3000, 0.7, 1);
                for (int i = 0; i < 90; i++) s.gota(s.r.nextDouble() * 10.4, 0.04 + s.r.nextDouble() * 0.06);
                return s.volta(0.3);
            case "cachoeira":
                s.ruido(0, d * 1.6, 60, 6000, 1, 1);
                s.ruido(0, d * 1.6, 30, 300, 1.5, 1);
                return s.volta(0.45);
            case "caverna":
                s.ruido(0, d * 1.6, 40, 180, 0.35, 1);
                for (int i = 0; i < 9; i++) s.gota(0.4 + i * 1.12 + s.r.nextDouble() * 0.6, 0.10 + s.r.nextDouble() * 0.10);
                s.eco(0.31, 0.35);
                return s.volta(0.3);
            case "morcegos":
                s.ruido(0, d * 1.6, 40, 180, 0.4, 1);
                for (int i = 0; i < 60; i++) {
                    double f = 4000 + s.r.nextInt(3000);
                    s.tom(s.r.nextDouble() * 10.5, 0.05, f, f * 0.8, 0.12);
                }
                for (int i = 0; i < 40; i++) s.ruido(s.r.nextDouble() * 10.5, 0.07, 150, 1000, 0.35, 0);
                return s.volta(0.35);
            case "vulcao":
                s.ruido(0, d * 1.6, 20, 160, 3, 1);
                for (int i = 0; i < 26; i++) s.tom(s.r.nextDouble() * 10, 0.3, 60 + s.r.nextInt(40), 130, 0.3);
                for (int i = 0; i < 60; i++) s.ruido(s.r.nextDouble() * 10.6, 0.03, 900, 6000, 0.35, 0);
                return s.volta(0.45);
            case "vento":
                for (int i = 0; i < 4; i++) s.ruido(i * 2.4, 4, 250, 700 + s.r.nextInt(500), 1, 1);
                s.ruido(0, d * 1.6, 60, 300, 0.4, 1);
                return s.volta(0.3);
            case "floresta":
                s.ruido(0, d * 1.6, 500, 3500, 0.14, 1);
                for (int i = 0; i < 9; i++) s.pio(0.3 + i * 1.1 + s.r.nextDouble() * 0.5, 0.05 + s.r.nextDouble() * 0.06);
                return s.volta(0.25);
            case "pantano":
                s.ruido(0, d * 1.6, 100, 700, 0.14, 1);
                for (int i = 0; i < 9; i++) for (int k = 0; k < 3; k++) s.garganta(0.3 + i * 1.1 + k * 0.13, 0.1, 150 + (i % 3) * 45, 190 + (i % 3) * 45, 0.3, 0.25);
                for (int i = 0; i < 80; i++) s.tom(0.13 * i, 0.03, 4100, 4100, 0.04);
                return s.volta(0.3);
            case "submerso":
                s.ruido(0, d * 1.6, 25, 220, 1.4, 1);
                for (int i = 0; i < 40; i++) s.tom(s.r.nextDouble() * 10.4, 0.09, 260 + s.r.nextInt(200), 620, 0.14);
                return s.volta(0.4);
            case "casa":
                s.ruido(0, d * 1.6, 60, 500, 0.12, 1);
                for (int i = 0; i < 10; i++) {
                    s.ruido(i * 1.0, 0.02, 1200, 5000, 0.25, 0);
                    s.ruido(i * 1.0 + 0.5, 0.02, 900, 4000, 0.18, 0);
                }
                return s.volta(0.2);
            default:
                throw new IllegalArgumentException("Fundo desconhecido: " + nome);
        }
    }

    /** Três notas próprias de cada sala parecida, para o modo fácil. */
    public static short[] sala(int n) {
        double[] escala = {262, 294, 330, 392, 440, 523, 587, 659, 784};
        Sintetizador s = new Sintetizador(0.9, "sala " + n);
        int a = n % 9, b2 = (n / 9 + a + 2) % 9, c = (n * 5 + 3) % 9;
        s.sininho(0, escala[a], 0.4, 0.7);
        s.sininho(0.2, escala[b2], 0.4, 0.7);
        s.sininho(0.4, escala[c], 0.5, 0.7);
        return s.pronto(0.4);
    }
}
