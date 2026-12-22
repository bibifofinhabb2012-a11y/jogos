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

    // ---------------------------------------------------------------- canais

    /**
     * Mistura som com mais de dois canais (3, 4, 5, 6 ou 8) em estéreo, pois o codificador AAC do celular recusa 5.1.
     * Ordem do Android: esquerda, direita, centro (se houver), graves LFE (6 e 8 canais), depois os de trás e os do lado.
     * Centro e trás entram com 0,707 (menos 3 dB) nos dois lados, o LFE fica de fora, e tudo é escalado por 0,55 para não estourar.
     */
    static float[] paraEstereo(float[] x, int ch) {
        if (ch <= 2) return x;
        int n = x.length / ch;
        float[] y = new float[n * 2];
        boolean centro = ch == 3 || ch >= 5;
        int primeiroTras = ch == 3 ? -1 : ch == 4 ? 2 : ch == 5 ? 3 : 4;      // 6 e 8 canais: pula o LFE (índice 3)
        final float k = 0.707f, esc = 0.55f;
        for (int i = 0; i < n; i++) {
            int b = i * ch;
            float l = x[b], r = x[b + 1];
            if (centro) { float c = x[b + 2] * k; l += c; r += c; }
            if (primeiroTras >= 0) {
                for (int q = primeiroTras; q < ch; q++) {
                    float v = x[b + q] * k;
                    if (((q - primeiroTras) & 1) == 0) l += v; else r += v;     // pares vão para a esquerda, ímpares para a direita
                }
            }
            y[i * 2] = l * esc; y[i * 2 + 1] = r * esc;
        }
        return y;
    }

    // ---------------------------------------------------------------- ruído e silêncios

    /** Energia (RMS) em janelas de `janela` quadros, todos os canais somados. */
    private static float[] energia(float[] x, int ch, int janela) {
        int quadros = x.length / ch;
        int nJ = (quadros + janela - 1) / janela;
        float[] e = new float[nJ];
        for (int j = 0; j < nJ; j++) {
            double soma = 0; int cont = 0;
            for (int q = j * janela; q < Math.min(quadros, (j + 1) * janela); q++) {
                for (int c = 0; c < ch; c++) { float v = x[q * ch + c]; soma += v * v; cont++; }
            }
            e[j] = cont == 0 ? 0 : (float) Math.sqrt(soma / cont);
        }
        return e;
    }

    /** Estima o piso de ruído pelo percentil baixo (10%) das energias das janelas. */
    private static float pisoRuido(float[] e) {
        if (e.length == 0) return 0f;
        float[] c = e.clone();
        java.util.Arrays.sort(c);
        return c[Math.max(0, Math.min(c.length - 1, (int) (c.length * 0.1f)))];
    }

    private static void suavizar(float[] g) {
        for (int i = 1; i < g.length; i++) g[i] = g[i] * 0.4f + g[i - 1] * 0.6f;
        for (int i = g.length - 2; i >= 0; i--) g[i] = g[i] * 0.4f + g[i + 1] * 0.6f;
    }

    /**
     * Expansor suave, no próprio vetor (sem cópia): janelas perto do piso de ruído são atenuadas, a fala passa inteira.
     * O ganho de cada janela vale no centro dela e é ligado ao da vizinha por reta, quadro a quadro (sem degraus, sem estalo).
     */
    static void reduzirRuido(float[] x, int ch, int sr, String nivel) {
        int janela = Math.max(1, sr / 50);           // ~20 ms
        float[] e = energia(x, ch, janela);
        if (e.length == 0) return;
        float piso = pisoRuido(e);
        float fator = "forte".equals(nivel) ? 3.5f : "leve".equals(nivel) ? 1.8f : 2.6f;
        float limiar = piso * fator + 1e-5f;
        float[] ganho = new float[e.length];
        for (int j = 0; j < e.length; j++) {
            if (e[j] >= limiar) ganho[j] = 1f;
            else { float r = e[j] / limiar; ganho[j] = Math.max(0.12f, r * r); }
        }
        suavizar(ganho);
        int quadros = x.length / ch;
        for (int q = 0; q < quadros; q++) {
            float pos = (q + 0.5f) / janela - 0.5f;   // 0 = centro da janela 0
            int i0 = (int) Math.floor(pos);
            float f = pos - i0;
            float a = ganho[Math.max(0, Math.min(ganho.length - 1, i0))];
            float b = ganho[Math.max(0, Math.min(ganho.length - 1, i0 + 1))];
            float g = a + (b - a) * f;
            for (int c = 0; c < ch; c++) x[q * ch + c] *= g;
        }
    }


    // ---------------------------------------------------------------- ruído por perfil (5.0)

    /** FFT in-place (radix-2). re e im com tamanho potência de 2. */
    private static void fft(double[] re, double[] im, boolean inversa) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double a = re[i]; re[i] = re[j]; re[j] = a; a = im[i]; im[i] = im[j]; im[j] = a; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = 2 * Math.PI / len * (inversa ? 1 : -1);
            double wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    double xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                    double nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr;
                }
            }
        }
        if (inversa) for (int i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
    }

    private static final int FFT_N = 1024, FFT_PASSO = 256;

    /** Espectro médio (magnitude por faixa de frequência) de um trecho só de ruído, já em mono. null se curto demais. */
    static float[] perfilDeRuido(float[] ruido, int ch) {
        int quadros = ruido.length / ch;
        if (quadros < FFT_N * 2) return null;
        double[] mono = new double[quadros];
        for (int q = 0; q < quadros; q++) { double s = 0; for (int c = 0; c < ch; c++) s += ruido[q * ch + c]; mono[q] = s / ch; }
        double[] jan = new double[FFT_N];
        for (int i = 0; i < FFT_N; i++) jan[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / FFT_N);
        float[] media = new float[FFT_N / 2 + 1];
        double[] re = new double[FFT_N], im = new double[FFT_N];
        int n = 0;
        for (int ini = 0; ini + FFT_N <= quadros; ini += FFT_PASSO) {
            for (int i = 0; i < FFT_N; i++) { re[i] = mono[ini + i] * jan[i]; im[i] = 0; }
            fft(re, im, false);
            for (int k = 0; k <= FFT_N / 2; k++) media[k] += (float) Math.hypot(re[k], im[k]);
            n++;
        }
        for (int k = 0; k < media.length; k++) media[k] /= n;
        return media;
    }

    /**
     * Subtração espectral: em cada faixa de frequência o ruído do perfil é tirado, e o que sobra abaixo de um piso
     * (uns 20 dB) fica baixinho em vez de zero, para não gerar chiado metálico. forca: 1 leve, 1,6 médio, 2,4 forte.
     * Mexe no próprio vetor, canal por canal. Vale na janela de 1024 com passo de 256 (Hann, soma 1,5).
     */
    static void reduzirRuidoPerfil(float[] x, int ch, int sr, float[] perfil, double forca) {
        if (perfil == null) return;
        int quadros = x.length / ch;
        if (quadros < FFT_N) return;
        double[] jan = new double[FFT_N];
        for (int i = 0; i < FFT_N; i++) jan[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / FFT_N);
        final double piso = 0.1;
        for (int c = 0; c < ch; c++) {
            double[] saida = new double[quadros];
            double[] re = new double[FFT_N], im = new double[FFT_N];
            float[] ganhoAnt = null;
            for (int ini = 0; ini < quadros; ini += FFT_PASSO) {
                for (int i = 0; i < FFT_N; i++) { int q = ini + i; re[i] = q < quadros ? x[q * ch + c] * jan[i] : 0; im[i] = 0; }
                fft(re, im, false);
                float[] g = new float[FFT_N / 2 + 1];
                for (int k = 0; k <= FFT_N / 2; k++) {
                    double mag = Math.hypot(re[k], im[k]) + 1e-12;
                    g[k] = (float) Math.max(piso, 1 - forca * perfil[k] / mag);
                }
                // alisa entre faixas vizinhas e entre janelas: tira o "ruído musical" (bolhinhas)
                for (int k = 1; k < g.length - 1; k++) g[k] = 0.25f * g[k - 1] + 0.5f * g[k] + 0.25f * g[k + 1];
                if (ganhoAnt != null) for (int k = 0; k < g.length; k++) g[k] = 0.6f * g[k] + 0.4f * ganhoAnt[k];
                ganhoAnt = g;
                for (int k = 0; k <= FFT_N / 2; k++) {
                    re[k] *= g[k]; im[k] *= g[k];
                    if (k > 0 && k < FFT_N / 2) { re[FFT_N - k] = re[k]; im[FFT_N - k] = -im[k]; }
                }
                fft(re, im, true);
                for (int i = 0; i < FFT_N; i++) { int q = ini + i; if (q < quadros) saida[q] += re[i] * jan[i]; }
            }
            // janela de análise e de síntese (Hann ao quadrado) com passo N/4 soma 1,5
            for (int q = 0; q < quadros; q++) x[q * ch + c] = (float) (saida[q] / 1.5);
        }
    }

    /**
     * Tira trechos silenciosos longos (acima de ~330 ms), deixando ~160 ms de respiro dos dois lados.
     * Compacta no próprio vetor e, em cada emenda, faz 8 ms de descida e de subida para não dar estalo.
     * Devolve um vetor do tamanho exato (vazio se não sobrou som).
     */
    static float[] tirarSilencios(float[] x, int ch, int sr, String nivel) {
        int janela = Math.max(1, sr / 50);
        float[] e = energia(x, ch, janela);
        if (e.length == 0) return x;
        float piso = pisoRuido(e);
        float fator = "forte".equals(nivel) ? 1.6f : "leve".equals(nivel) ? 3.5f : 2.4f;
        float limiar = piso * fator + 1e-5f;
        int folgaJ = Math.max(1, (sr / janela) / 6);
        int minJ = Math.max(2, (sr / janela) / 3);

        boolean[] manter = new boolean[e.length];
        for (int j = 0; j < e.length; j++) manter[j] = e[j] >= limiar;
        boolean[] fim = manter.clone();
        for (int j = 0; j < e.length; j++) if (manter[j])
            for (int k = -folgaJ; k <= folgaJ; k++) { int p = j + k; if (p >= 0 && p < e.length) fim[p] = true; }
        int j = 0;
        while (j < fim.length) {
            if (!fim[j]) {
                int ini = j; while (j < fim.length && !fim[j]) j++;
                if (j - ini < minJ) for (int k = ini; k < j; k++) fim[k] = true;
            } else j++;
        }
        int quadros = x.length / ch, w = 0;
        int[] emendas = new int[fim.length + 1]; int nEmendas = 0;     // quadro de saída onde uma parte cortada termina e outra começa
        boolean tirouAntes = false;
        for (int q = 0; q < quadros; q++) {
            boolean fica = fim[Math.min(fim.length - 1, q / janela)];
            if (fica) {
                if (tirouAntes && w > 0) emendas[nEmendas++] = w;
                tirouAntes = false;
                if (w != q) for (int c = 0; c < ch; c++) x[w * ch + c] = x[q * ch + c];
                w++;
            } else tirouAntes = true;
        }
        int rampa = Math.max(1, sr * 8 / 1000);
        for (int k = 0; k < nEmendas; k++) {
            int em = emendas[k];
            for (int r = 0; r < rampa; r++) {
                float g = (float) r / rampa;                    // 0 → 1
                int depois = em + r, antes = em - 1 - r;
                if (depois < w) for (int c = 0; c < ch; c++) x[depois * ch + c] *= g;
                if (antes >= 0) for (int c = 0; c < ch; c++) x[antes * ch + c] *= g;
            }
        }
        return w * ch == x.length ? x : java.util.Arrays.copyOf(x, w * ch);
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

    /**
     * Catedral: reverberação de Schroeder/Freeverb com seis atrasos com realimentação, cada um com um abafador de
     * agudos na volta (a cauda vai ficando escura, como numa nave de pedra, e some o som metálico), mais dois passa-tudo.
     * Cada atraso é normalizado pelo próprio ganho (volume parecido com o original), o canal da direita ganha atrasos um
     * pouco diferentes (som aberto) e a reverberação entra 20 ms depois da voz. Cauda de 5 s.
     */
    private static float[] catedral(float[] x, int ch, int sr) {
        int n = x.length / ch, total = n + 5 * sr, pre = (int) (0.02 * sr);
        float[] y = new float[total * ch];
        System.arraycopy(x, 0, y, 0, x.length);
        double[] tempos = {0.0437, 0.0509, 0.0571, 0.0643, 0.0701, 0.0773};
        float g = 0.9f, amorte = 0.3f, molhadoGanho = 7.0f / tempos.length;
        float[] molhado = new float[total], lp = new float[total];      // reaproveitados nos canais e nos atrasos (memória)
        for (int c = 0; c < ch; c++) {
            java.util.Arrays.fill(molhado, 0f);
            for (int k = 0; k < tempos.length; k++) {
                int d = (int) (tempos[k] * sr) + c * 23;
                java.util.Arrays.fill(lp, 0f);
                float anterior = 0f;
                for (int i = 0; i < total; i++) {
                    float in = i < n ? x[i * ch + c] : 0f;
                    float saida = in + (i >= d ? g * lp[i - d] : 0f);
                    anterior = (1f - amorte) * saida + amorte * anterior;   // abafador de agudos na realimentação
                    lp[i] = anterior;
                    molhado[i] += saida * (1f - g) * molhadoGanho;
                }
            }
            for (int ap : new int[]{(int) (0.005 * sr), (int) (0.0017 * sr)}) {
                java.util.Arrays.fill(lp, 0f);                          // aqui lp guarda o estado s do passa-tudo
                for (int i = 0; i < total; i++) {
                    float atrasado = i >= ap ? lp[i - ap] : 0f;
                    lp[i] = molhado[i] + 0.5f * atrasado;
                    molhado[i] = -0.5f * lp[i] + atrasado;
                }
            }
            for (int i = pre; i < total; i++) y[i * ch + c] += molhado[i - pre];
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
