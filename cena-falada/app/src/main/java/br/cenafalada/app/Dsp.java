package br.cenafalada.app;

/**
 * Efeitos de som em Java puro, sobre o áudio em decimal intercalado ([c0,c1,c0,c1,...], de -1 a 1).
 * Filtros biquad pela receita pública de Robert Bristow-Johnson (Audio EQ Cookbook), eco com realimentação,
 * reverberação de Schroeder e vibrato por atraso variável. Sem biblioteca, sem rede.
 * Quem usa: EstudioAudio.rodar, na ordem: tirar cliques, voz clara, equalizador, efeito, limitador suave, normalizar.
 * Os efeitos não cortam os picos: deixam passar de 1 e o limitarSuave faz a passada final.
 */
final class Dsp {
    private Dsp() {}

    // ---------------------------------------------------------------- filtro biquad

    /** Um filtro de segunda ordem, com memória própria por canal. */
    static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private final double[] x1, x2, y1, y2;

        private Biquad(int ch, double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0;
            x1 = new double[ch]; x2 = new double[ch]; y1 = new double[ch]; y2 = new double[ch];
        }

        static Biquad passaAlta(int ch, int sr, double f, double q) {
            double w = 2 * Math.PI * Math.min(f, 0.45 * sr) / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad(ch, (1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al);
        }

        static Biquad passaBaixa(int ch, int sr, double f, double q) {
            double w = 2 * Math.PI * Math.min(f, 0.45 * sr) / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad(ch, (1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al);
        }

        /** Realça ou corta uma faixa em volta de f (ganho em dB). */
        static Biquad faixa(int ch, int sr, double f, double q, double db) {
            double a = Math.pow(10, db / 40), w = 2 * Math.PI * Math.min(f, 0.45 * sr) / sr, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad(ch, 1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a);
        }

        /** Graves: sobe ou desce tudo abaixo de f. */
        static Biquad graves(int ch, int sr, double f, double db) {
            double a = Math.pow(10, db / 40), w = 2 * Math.PI * Math.min(f, 0.45 * sr) / sr, c = Math.cos(w);
            double al = Math.sin(w) / 2 * Math.sqrt(2), d = 2 * Math.sqrt(a) * al;
            return new Biquad(ch, a * ((a + 1) - (a - 1) * c + d), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - d),
                    (a + 1) + (a - 1) * c + d, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - d);
        }

        /** Agudos: sobe ou desce tudo acima de f. */
        static Biquad agudos(int ch, int sr, double f, double db) {
            double a = Math.pow(10, db / 40), w = 2 * Math.PI * Math.min(f, 0.45 * sr) / sr, c = Math.cos(w);
            double al = Math.sin(w) / 2 * Math.sqrt(2), d = 2 * Math.sqrt(a) * al;
            return new Biquad(ch, a * ((a + 1) + (a - 1) * c + d), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - d),
                    (a + 1) - (a - 1) * c + d, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - d);
        }

        void aplicar(float[] x, int ch) {
            for (int i = 0; i + ch <= x.length; i += ch) {
                for (int c = 0; c < ch; c++) {
                    double in = x[i + c];
                    double out = b0 * in + b1 * x1[c] + b2 * x2[c] - a1 * y1[c] - a2 * y2[c];
                    x2[c] = x1[c]; x1[c] = in; y2[c] = y1[c]; y1[c] = out;
                    x[i + c] = (float) out;
                }
            }
        }
    }

    /**
     * Limitador suave: abaixo de 0,8 não mexe; acima, curva que nunca passa de 1. Os efeitos deixam o áudio passar de 1
     * (sem corte seco) e esta passada final domestica os picos sem distorcer como o corte duro.
     */
    static void limitarSuave(float[] x) {
        for (int i = 0; i < x.length; i++) {
            float a = Math.abs(x[i]);
            if (a > 0.8f) x[i] = Math.signum(x[i]) * (0.8f + 0.2f * (float) Math.tanh((a - 0.8f) / 0.2f));
        }
    }

    // ---------------------------------------------------------------- limpeza

    /**
     * Tira estalos: um ponto isolado que salta mais de 0,12 da média dos vizinhos é trocado por essa média.
     * Só conta como estalo se também os pontos duas casas adiante ficam perto dos vizinhos (som suave em volta);
     * numa onda aguda e forte (sibilante, prato) os pontos mais distantes variam e nada é tocado.
     */
    static void tirarCliques(float[] x, int ch) {
        int n = x.length / ch;
        for (int c = 0; c < ch; c++) {
            for (int i = 2; i < n - 2; i++) {
                float a = x[(i - 1) * ch + c], v = x[i * ch + c], b = x[(i + 1) * ch + c];
                float media = (a + b) / 2f;
                if (Math.abs(v - media) > 0.12f && Math.abs(a - b) < 0.05f
                        && Math.abs(x[(i - 2) * ch + c] - a) < 0.08f && Math.abs(x[(i + 2) * ch + c] - b) < 0.08f)
                    x[i * ch + c] = media;
            }
        }
    }

    /** Voz clara: corta o ronco abaixo de 90 Hz, dá presença perto de 3 kHz e abre os agudos acima de 6 kHz. */
    static void vozClara(float[] x, int ch, int sr) {
        Biquad.passaAlta(ch, sr, 90, 0.707).aplicar(x, ch);
        Biquad.passaAlta(ch, sr, 90, 0.707).aplicar(x, ch);
        Biquad.faixa(ch, sr, 3000, 1.0, 3).aplicar(x, ch);
        Biquad.agudos(ch, sr, 6000, 2).aplicar(x, ch);
    }

    /** Equalizador de três bandas: graves (até 200 Hz), médios (em torno de 1 kHz) e agudos (a partir de 4 kHz), em dB. */
    static void equalizar(float[] x, int ch, int sr, double dbGraves, double dbMedios, double dbAgudos) {
        if (dbGraves != 0) Biquad.graves(ch, sr, 200, dbGraves).aplicar(x, ch);
        if (dbMedios != 0) Biquad.faixa(ch, sr, 1000, 0.9, dbMedios).aplicar(x, ch);
        if (dbAgudos != 0) Biquad.agudos(ch, sr, 4000, dbAgudos).aplicar(x, ch);
    }

    // ---------------------------------------------------------------- efeitos (podem alongar o áudio com a cauda)

    /** Efeito pelo nome: telefone, eco, eco-longo, catedral, vibrante. Nome desconhecido devolve o mesmo áudio. */
    static float[] efeito(String nome, float[] x, int ch, int sr) {
        switch (nome == null ? "" : nome) {
            case "telefone": return telefone(x, ch, sr);
            case "eco": return eco(x, ch, sr, 0.17, 0.45, 0.55, 2.5);
            case "eco-longo": return eco(x, ch, sr, 0.38, 0.55, 0.45, 4.0);
            case "catedral": return catedral(x, ch, sr);
            case "vibrante": return vibrante(x, ch, sr);
            default: return x;
        }
    }

    /** Voz de telefone: só de 300 a 3400 Hz, com um pouco de força e saturação suave. */
    private static float[] telefone(float[] x, int ch, int sr) {
        for (int k = 0; k < 2; k++) { Biquad.passaAlta(ch, sr, 300, 0.707).aplicar(x, ch); Biquad.passaBaixa(ch, sr, 3400, 0.707).aplicar(x, ch); }
        for (int i = 0; i < x.length; i++) x[i] = (float) (0.85 * Math.tanh(2.0 * x[i]));
        return x;
    }

    /** Eco: cada repetição chega atrasoS depois e volta mais baixa (realimentação fb). cauda: segundos extras para o eco acabar. */
    private static float[] eco(float[] x, int ch, int sr, double atrasoS, double fb, double mistura, double caudaS) {
        int d = Math.max(1, (int) (atrasoS * sr)), n = x.length / ch, total = n + (int) (caudaS * sr);
        float[] y = new float[total * ch];
        System.arraycopy(x, 0, y, 0, x.length);
        float[] e = new float[total * ch];
        for (int i = d; i < total; i++) {
            for (int c = 0; c < ch; c++) {
                float entrada = i - d < n ? x[(i - d) * ch + c] : 0f;
                float v = entrada + (float) fb * e[(i - d) * ch + c];
                e[i * ch + c] = v;
                y[i * ch + c] += (float) mistura * v;
            }
        }
        return y;
    }

    /** Catedral: reverberação de Schroeder (quatro atrasos com realimentação e dois de fase), com cauda longa. */
    private static float[] catedral(float[] x, int ch, int sr) {
        int n = x.length / ch, total = n + 5 * sr;
        float[] y = new float[total * ch];
        System.arraycopy(x, 0, y, 0, x.length);
        int[] combs = {(int) (0.061 * sr), (int) (0.073 * sr), (int) (0.083 * sr), (int) (0.097 * sr)};
        float[] g = {0.86f, 0.85f, 0.84f, 0.83f};
        float[] molhado = new float[total], buf = new float[total];     // reaproveitados nos canais e nos atrasos (memória)
        for (int c = 0; c < ch; c++) {
            java.util.Arrays.fill(molhado, 0f);
            for (int k = 0; k < combs.length; k++) {
                for (int i = 0; i < total; i++) {
                    float in = i < n ? x[i * ch + c] : 0f;
                    buf[i] = in + (i >= combs[k] ? g[k] * buf[i - combs[k]] : 0f);
                    molhado[i] += buf[i] * 0.25f;
                }
            }
            for (int ap : new int[]{(int) (0.005 * sr), (int) (0.0017 * sr)}) {
                java.util.Arrays.fill(buf, 0f);                          // aqui buf guarda o estado s do passa-tudo
                for (int i = 0; i < total; i++) {
                    float atrasado = i >= ap ? buf[i - ap] : 0f;
                    buf[i] = molhado[i] + 0.5f * atrasado;
                    molhado[i] = -0.5f * buf[i] + atrasado;
                }
            }
            for (int i = 0; i < total; i++) y[i * ch + c] += 0.35f * molhado[i];
        }
        return y;
    }

    /** Vibrante: um vibrato de uns 5,5 Hz (atraso que balança de leve), misturado com o som original. */
    private static float[] vibrante(float[] x, int ch, int sr) {
        int n = x.length / ch;
        float[] y = new float[x.length];
        double base = 0.006 * sr, prof = 0.003 * sr;
        for (int i = 0; i < n; i++) {
            double pos = i - (base + prof * Math.sin(2 * Math.PI * 5.5 * i / sr));
            int p0 = (int) Math.floor(pos);
            float f = (float) (pos - p0);
            for (int c = 0; c < ch; c++) {
                float a = p0 >= 0 && p0 < n ? x[p0 * ch + c] : 0f;
                float b = p0 + 1 >= 0 && p0 + 1 < n ? x[(p0 + 1) * ch + c] : 0f;
                y[i * ch + c] = 0.35f * x[i * ch + c] + 0.65f * (a + (b - a) * f);
            }
        }
        return y;
    }

    // ---------------------------------------------------------------- volume

    /**
     * Normaliza pelo volume médio (melhor para voz baixa que o pico): leva o nível médio dos trechos com som
     * para cerca de 0,126 (perto de menos 18 dB), com ganho de no máximo 6 vezes, e limita os picos com curva suave.
     */
    static void normalizarPelaMedia(float[] x) {
        double soma = 0; long contados = 0;
        for (float v : x) { if (Math.abs(v) > 0.005f) { soma += (double) v * v; contados++; } }
        if (contados == 0) return;
        double rms = Math.sqrt(soma / contados);
        float ganho = (float) Math.min(6.0, 0.126 / Math.max(rms, 1e-4));
        for (int i = 0; i < x.length; i++) {
            float v = x[i] * ganho, a = Math.abs(v);
            if (a > 0.8f) v = Math.signum(v) * (0.8f + 0.2f * (float) Math.tanh((a - 0.8f) / 0.2f));
            x[i] = v;
        }
    }
}
