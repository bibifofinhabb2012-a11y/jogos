package br.orfeu.app;

import java.util.Random;

/**
 * Ajustes da voz no estilo do Eloquence, feitos depois da voz gerada (servem para qualquer motor).
 * Tudo por TD-PSOLA: acha o tom de cada pedaço, marca cada ciclo da voz e remonta os ciclos
 * com outro espaçamento (tom), outra velocidade, o ciclo esticado ou encolhido (tamanho da cabeça),
 * tremor (aspereza) e sopro (respiração). Java puro: a mesma conta roda no Windows (efeitos.js).
 */
final class Efeitos {
    /** Os ajustes. Neutros: velocidade 1, o resto 0, variação 100, volume 100. */
    static final class Ajustes {
        float velocidade = 1f;   // 0,3 a 4
        float tom = 0f;          // semitons, -12 a 12
        float cabeca = 0f;       // -100 (cabeça grande, voz mais grossa) a 100 (cabeça pequena)
        float variacao = 100f;   // 0 (robótica, tom reto) a 250 (bem expressiva)
        float respiracao = 0f;   // 0 a 100
        float aspereza = 0f;     // 0 a 100
        float volume = 100f;     // 10 a 200
        float pausas = 100f;     // 0 a 300: tamanho das pausas entre frases

        boolean neutro() {
            return Math.abs(velocidade - 1f) < 0.01f && Math.abs(tom) < 0.05f && Math.abs(cabeca) < 0.5f
                    && Math.abs(variacao - 100f) < 0.5f && respiracao < 0.5f && aspereza < 0.5f;
        }
    }

    private Efeitos() {}

    /** Aplica os ajustes. Devolve um novo vetor (ou o mesmo, só com volume, se tudo estiver neutro). */
    static float[] aplicar(float[] x, int sr, Ajustes a) {
        if (x == null || x.length == 0) return x;
        float[] y = a.neutro() ? x.clone() : psola(x, sr, a);
        float g = a.volume / 100f, pico = 0f;
        for (int i = 0; i < y.length; i++) { y[i] *= g; pico = Math.max(pico, Math.abs(y[i])); }
        if (pico > 0.98f) { float k = 0.98f / pico; for (int i = 0; i < y.length; i++) y[i] *= k; }
        return y;
    }

    // ------------------------------------------------------------------ tom

    /** f0 por quadro (0 = sem tom). Quadros de passo "passo" amostras. */
    static float[] acharTom(float[] xo, int sro, int passoO) {
        // procura em ~11 kHz (bem mais rápido; o tom da fala fica abaixo de 500 Hz)
        int d = Math.max(1, sro / 11025);
        float[] x = new float[xo.length / d];
        for (int i = 0; i < x.length; i++) { float s = 0; for (int k = 0; k < d; k++) s += xo[i * d + k]; x[i] = s / d; }
        int sr = sro / d, passo = Math.max(1, passoO / d);
        int n = xo.length / passoO + 1;
        float[] f0 = new float[n];
        int minP = sr / 450, maxP = sr / 55, jan = maxP * 2;
        for (int q = 0; q < n; q++) {
            int c = q * passoO / d, ini = c - jan / 2;
            if (ini < 0 || ini + jan + maxP >= x.length) continue;
            double e0 = 0;
            for (int i = 0; i < jan; i++) e0 += x[ini + i] * x[ini + i];
            if (e0 / jan < 1e-6) continue; // silêncio
            double melhor = 0; int pm = 0;
            for (int p = minP; p <= maxP; p++) {
                double s = 0, e1 = 0;
                for (int i = 0; i < jan; i++) { s += x[ini + i] * x[ini + i + p]; e1 += x[ini + i + p] * x[ini + i + p]; }
                double r = s / Math.sqrt(e0 * e1 + 1e-12);
                if (r > melhor) { melhor = r; pm = p; }
            }
            // evita escolher o dobro do período (oitava abaixo): prefere o menor período quase tão bom
            if (pm > 0 && melhor > 0.5) {
                for (int div = 3; div >= 2; div--) {
                    int p2 = Math.round(pm / (float) div);
                    if (p2 < minP) continue;
                    double s = 0, e1 = 0;
                    for (int i = 0; i < jan; i++) { s += x[ini + i] * x[ini + i + p2]; e1 += x[ini + i + p2] * x[ini + i + p2]; }
                    if (s / Math.sqrt(e0 * e1 + 1e-12) > melhor * 0.9) { pm = p2; break; }
                }
            }
            f0[q] = melhor > 0.55 && pm > 0 ? (float) sr / pm : 0f;
        }
        // tira pulos isolados (mediana de 5)
        float[] m = f0.clone();
        for (int q = 2; q < n - 2; q++) {
            if (f0[q] == 0) continue;
            float[] v = {f0[q - 2], f0[q - 1], f0[q], f0[q + 1], f0[q + 2]};
            java.util.Arrays.sort(v);
            if (v[2] > 0) m[q] = v[2];
        }
        return m;
    }

    // ------------------------------------------------------------------ PSOLA

    private static float[] psola(float[] x, int sr, Ajustes a) {
        int passo = Math.max(1, sr / 200); // 5 ms
        float[] f0 = acharTom(x, sr, passo);
        // marcas de análise: um ciclo por marca nas partes com tom; a cada 5 ms nas sem tom
        int[] marcas = new int[x.length / Math.max(1, sr / 500) + 16];
        float[] per = new float[marcas.length];
        boolean[] voz = new boolean[marcas.length];
        int nm = 0, t = 0, padrao = sr / 200;
        double somaLog = 0; int nv = 0;
        for (float f : f0) if (f > 0) { somaLog += Math.log(f); nv++; }
        double mediaLog = nv > 0 ? somaLog / nv : Math.log(150);
        while (t < x.length && nm < marcas.length) {
            int q = Math.min(f0.length - 1, t / passo);
            float f = f0[q];
            int p = f > 0 ? Math.round(sr / f) : padrao;
            int pos = t;
            if (f > 0) {
                // encaixa a marca no pico do ciclo (perto de onde ela cairia)
                int ini = Math.max(0, t - p / 3), fim = Math.min(x.length - 1, t + p / 3);
                float mx = -1;
                for (int i = ini; i <= fim; i++) if (Math.abs(x[i]) > mx) { mx = Math.abs(x[i]); pos = i; }
                if (nm > 0 && pos <= marcas[nm - 1]) pos = marcas[nm - 1] + p;
            }
            if (pos >= x.length) break;
            marcas[nm] = pos; per[nm] = p; voz[nm] = f > 0; nm++;
            t = pos + p;
        }
        if (nm < 2) return x.clone();

        double fatorTom = Math.pow(2, a.tom / 12.0);
        double k = a.variacao / 100.0;
        double alfa = Math.pow(2, a.cabeca / 100.0 * 0.5); // encolhe o ciclo: formantes sobem (cabeça menor)
        double vel = Math.max(0.3, Math.min(4, a.velocidade));
        Random r = new Random(7);
        float jitter = a.aspereza / 100f * 0.06f, shimmer = a.aspereza / 100f * 0.35f, sopro = a.respiracao / 100f * 0.9f;

        int saidaMax = (int) (x.length / vel) + sr;
        float[] y = new float[saidaMax];
        double to = marcas[0] / vel; // tempo de saída
        float suave = 0; // jitter suavizado
        while (true) {
            double ta = to * vel; // tempo de análise correspondente
            if (ta >= x.length) break;
            // marca de análise mais perto
            int lo = 0, hi = nm - 1;
            while (lo < hi) { int mid = (lo + hi) >>> 1; if (marcas[mid] < ta) lo = mid + 1; else hi = mid; }
            int j = lo;
            if (j > 0 && Math.abs(marcas[j - 1] - ta) < Math.abs(marcas[j] - ta)) j--;
            float p = per[j];
            double pSaida;
            if (voz[j]) {
                double f = sr / p;
                double fNovo = Math.exp(mediaLog + k * (Math.log(f) - mediaLog)) * fatorTom;
                fNovo = Math.max(40, Math.min(900, fNovo));
                suave = 0.7f * suave + 0.3f * (float) r.nextGaussian();
                pSaida = sr / fNovo * (1 + jitter * suave);
            } else pSaida = p; // sem tom: mesmo espaçamento; a velocidade vem do mapeamento ta = to * vel
            // grão: 2 períodos com janela de Hann, esticado/encolhido por alfa (só com tom)
            double esc = voz[j] ? alfa : 1.0;
            int meio = (int) Math.round(p * (voz[j] ? 1.0 : 1.0));
            int tamS = (int) Math.round(meio / esc); // meio grão na saída
            float amp = voz[j] ? (float) (1 + shimmer * 0.5 * r.nextGaussian()) : 1f;
            int c = (int) Math.round(to);
            // energia do grão, para o sopro
            float energia = 0;
            for (int i = -tamS; i < tamS; i++) {
                int o = c + i;
                if (o < 0 || o >= y.length) continue;
                double posA = marcas[j] + i * esc;
                int i0 = (int) Math.floor(posA);
                if (i0 < 0 || i0 + 1 >= x.length) continue;
                double fr = posA - i0;
                float s = (float) (x[i0] * (1 - fr) + x[i0 + 1] * fr);
                float w = (float) (0.5 - 0.5 * Math.cos(Math.PI * (i + tamS) / tamS));
                y[o] += s * w * amp;
                energia += s * s;
            }
            if (sopro > 0 && voz[j]) {
                float rms = (float) Math.sqrt(energia / Math.max(1, 2 * tamS));
                float ant = 0;
                for (int i = -tamS; i < tamS; i++) {
                    int o = c + i;
                    if (o < 0 || o >= y.length) continue;
                    float ruido = (float) r.nextGaussian();
                    float hp = ruido - ant; ant = ruido; // agudo, como ar
                    float w = (float) (0.5 - 0.5 * Math.cos(Math.PI * (i + tamS) / tamS));
                    y[o] += hp * w * rms * sopro * 0.22f;
                }
            }
            to += Math.max(sr / 1000.0, pSaida);
        }
        int fim = Math.min(y.length, (int) (x.length / vel) + sr / 50);
        float[] z = new float[fim];
        System.arraycopy(y, 0, z, 0, fim);
        // a sobreposição de janelas de Hann a cada período soma ~1; corrige o ganho pelo pico original
        float pX = 0, pY = 0;
        for (float v : x) pX = Math.max(pX, Math.abs(v));
        for (float v : z) pY = Math.max(pY, Math.abs(v));
        if (pY > 0 && pX > 0) { float g = pX / pY; if (g < 1f) for (int i = 0; i < z.length; i++) z[i] *= g; }
        return z;
    }
}
