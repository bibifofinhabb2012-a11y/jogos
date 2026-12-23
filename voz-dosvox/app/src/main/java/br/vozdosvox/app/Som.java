package br.vozdosvox.app;

import java.util.List;

/** Tratamento do som: velocidade e tom para o leitor de tela e a opção de som limpo. */
final class Som {
    private Som() {
    }

    static float[] de8bits(byte[] b) {
        float[] a = new float[b.length];
        for (int i = 0; i < b.length; i++) a[i] = ((b[i] & 255) - 128) / 128f;
        return a;
    }

    static byte[] para16bits(float[] a, float ganho) {
        byte[] b = new byte[a.length * 2];
        for (int i = 0; i < a.length; i++) {
            int v = Math.max(-32768, Math.min(32767, Math.round(a[i] * ganho * 32767)));
            b[2 * i] = (byte) v;
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }

    /** Alisa o degrau em cada emenda de difones, espalhado em 3 ms para cada lado. */
    static void alisar(float[] a, List<Integer> cortes) {
        final int n = 33;
        for (int c : cortes) {
            if (c <= n || c >= a.length - n) continue;
            float salto = a[c] - a[c - 1];
            for (int i = 0; i < n; i++) {
                float r = 0.5f * i / (n - 1);
                a[c - n + i] += salto * r;
                a[c + i] -= salto * (0.5f - r);
            }
        }
    }

    /** Muda a duração sem mudar o tom (WSOLA). rapidez 2 = metade do tempo. */
    static float[] velocidade(float[] a, float rapidez) {
        final int janela = 320, passo = 160, busca = 90;
        if (Math.abs(rapidez - 1) < 0.03f || a.length <= janela + busca) return a;
        int salto = Math.max(1, Math.round(passo * rapidez));
        float[] s = new float[(int) (a.length / rapidez) + janela];
        float[] peso = new float[s.length];
        int anterior = 0, fim = 0;
        for (int k = 0; ; k++) {
            int alvo = k * salto, destino = k * passo;
            if (alvo >= a.length - janela || destino + janela > s.length) break;
            int melhor = alvo;
            if (k > 0) {
                int seguinte = anterior + passo; // o que viria naturalmente depois da janela anterior
                double nota = -1e30;
                for (int d = -busca; d <= busca; d += 2) {
                    int ini = alvo + d;
                    if (ini < 0 || ini + janela > a.length || seguinte + passo > a.length) continue;
                    double soma = 0, energia = 1e-9;
                    for (int i = 0; i < passo; i += 2) {
                        soma += a[ini + i] * a[seguinte + i];
                        energia += a[ini + i] * a[ini + i];
                    }
                    double v = soma / Math.sqrt(energia);
                    if (v > nota) {
                        nota = v;
                        melhor = ini;
                    }
                }
            }
            for (int i = 0; i < janela; i++) {
                float h = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * (i + 0.5) / janela));
                s[destino + i] += a[melhor + i] * h;
                peso[destino + i] += h;
            }
            anterior = melhor;
            fim = destino + janela;
        }
        float[] r = new float[fim];
        for (int i = 0; i < fim; i++) r[i] = s[i] / Math.max(peso[i], 0.05f);
        return r;
    }

    /** Muda o tom mantendo a duração: reamostra e depois acerta o tempo. */
    static float[] rapidezETom(float[] a, float rapidez, float tom) {
        if (Math.abs(tom - 1) < 0.03f) return velocidade(a, rapidez);
        float[] e = velocidade(a, rapidez / tom);
        float[] r = new float[(int) (e.length / tom)];
        for (int i = 0; i < r.length; i++) {
            float x = i * tom;
            int j = (int) x;
            float f = x - j;
            r[i] = j + 1 < e.length ? e[j] * (1 - f) + e[j + 1] * f : e[e.length - 1];
        }
        return r;
    }

    // ---- som limpo: menos chiado, 22050 Hz e um pouco de brilho

    static float[] limpar(float[] a) {
        return realcar(dobrar(semChiado(a)));
    }

    private static void fft(double[] re, double[] im, boolean inversa) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = 2 * Math.PI / len * (inversa ? 1 : -1);
            double wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int u = i + k, v = u + len / 2;
                    double xr = re[v] * cr - im[v] * ci, xi = re[v] * ci + im[v] * cr;
                    re[v] = re[u] - xr;
                    im[v] = im[u] - xi;
                    re[u] += xr;
                    im[u] += xi;
                    double t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = t;
                }
            }
        }
        if (inversa) for (int i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
    }

    /** Subtração espectral do ruído dos 8 bits. */
    private static float[] semChiado(float[] a) {
        final int n = 256, passo = 128;
        double[] h = new double[n];
        double soma = 0;
        for (int i = 0; i < n; i++) {
            h[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
            soma += h[i];
        }
        double piso = 1.2 / 128 / Math.sqrt(12) * soma; // na mesma escala da FFT sem normalizar
        double piso2 = piso * piso / n;
        float[] r = new float[a.length];
        for (int ini = -passo; ini < a.length; ini += passo) {
            double[] re = new double[n], im = new double[n];
            for (int i = 0; i < n; i++) {
                int k = ini + i;
                re[i] = k >= 0 && k < a.length ? a[k] * h[i] : 0;
            }
            fft(re, im, false);
            for (int i = 0; i < n; i++) {
                double m = re[i] * re[i] + im[i] * im[i];
                double g = Math.max(0.25, Math.min(1, (m - piso2) / (m + 1e-12)));
                re[i] *= g;
                im[i] *= g;
            }
            fft(re, im, true);
            for (int i = 0; i < n; i++) {
                int k = ini + i;
                if (k >= 0 && k < r.length) r[k] += (float) re[i];
            }
        }
        return r;
    }

    private static final float[] MEIO = filtroDoMeio();

    /** Coeficientes (sinc com janela) para achar a amostra entre duas. */
    private static float[] filtroDoMeio() {
        int m = 12;
        float[] c = new float[m * 2];
        double soma = 0;
        for (int i = 0; i < c.length; i++) {
            double x = i - m + 0.5;
            double janela = 0.5 + 0.5 * Math.cos(Math.PI * x / m);
            c[i] = (float) (Math.sin(Math.PI * x) / (Math.PI * x) * janela);
            soma += c[i];
        }
        for (int i = 0; i < c.length; i++) c[i] /= (float) soma;
        return c;
    }

    private static float[] dobrar(float[] a) {
        float[] r = new float[a.length * 2];
        int m = MEIO.length / 2;
        for (int i = 0; i < a.length; i++) {
            r[2 * i] = a[i];
            float s = 0;
            for (int k = 0; k < MEIO.length; k++) {
                int j = i - m + 1 + k;
                if (j >= 0 && j < a.length) s += a[j] * MEIO[k];
            }
            r[2 * i + 1] = s;
        }
        return r;
    }

    private static float[] passaAlta(float[] a, double corte) {
        double w = 2 * Math.PI * corte / 22050, alfa = Math.sin(w) / Math.sqrt(2), c = Math.cos(w), a0 = 1 + alfa;
        double b0 = (1 + c) / 2 / a0, b1 = -(1 + c) / a0, b2 = b0, a1 = -2 * c / a0, a2 = (1 - alfa) / a0;
        float[] r = new float[a.length];
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < a.length; i++) {
            double y = b0 * a[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = a[i];
            y2 = y1;
            y1 = y;
            r[i] = (float) y;
        }
        return r;
    }

    private static float[] realcar(float[] a) {
        float[] r = passaAlta(a, 70), agudo = passaAlta(r, 2500);
        for (int i = 0; i < r.length; i++) r[i] += 0.35f * agudo[i];
        return r;
    }
}
