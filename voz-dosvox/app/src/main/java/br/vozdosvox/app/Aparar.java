package br.vozdosvox.app;

/** Transforma uma gravação do microfone num pedaço do banco: corta o silêncio, acerta duração e volume. */
final class Aparar {
    private Aparar() {
    }

    /** gravado em 16 bits a 11025 Hz; devolve 8 bits, ou null se não ouviu nada. */
    static byte[] pedaco(short[] gravado, byte[] original) {
        final int q = 110; // 10 ms
        int n = gravado.length / q;
        double[] forca = new double[n];
        double pico = 0, piso = 1e18;
        for (int i = 0; i < n; i++) {
            double media = 0, soma = 0;
            for (int k = 0; k < q; k++) media += gravado[i * q + k];
            media /= q;
            for (int k = 0; k < q; k++) soma += (gravado[i * q + k] - media) * (gravado[i * q + k] - media);
            forca[i] = Math.sqrt(soma / q);
            pico = Math.max(pico, forca[i]);
            if (i > 2) piso = Math.min(piso, forca[i]);
        }
        if (pico < 500) return null;
        double limiar = Math.max(pico * 0.06, piso * 3);
        int ini = -1, fim = -1;
        for (int i = 3; i < n; i++) { // os primeiros 30 ms costumam ter o estalo do microfone
            if (forca[i] > limiar) {
                if (ini < 0) ini = i;
                fim = i;
            }
        }
        if (ini < 0) return null;
        ini = Math.max(0, ini - 1) * q;
        fim = Math.min(n, fim + 2) * q;
        float[] a = new float[fim - ini];
        for (int i = 0; i < a.length; i++) a[i] = gravado[ini + i] / 32768f;
        // aproxima da duração do original, que é o que o ritmo da fala espera
        if (original.length > 0 && a.length > original.length) {
            a = Som.velocidade(a, Math.min(2.5f, a.length / (float) original.length));
        }
        double meu = energia(a), alvo = original.length > 0 ? energia(Som.de8bits(original)) : meu;
        float ganho = (float) Math.min(8, alvo / Math.max(meu, 1e-6));
        byte[] saida = new byte[a.length];
        int rampa = 44;
        for (int i = 0; i < a.length; i++) {
            float borda = Math.min(1f, Math.min(i, a.length - 1 - i) / (float) rampa);
            saida[i] = (byte) (128 + Math.max(-127, Math.min(127, Math.round(a[i] * ganho * borda * 128))));
        }
        return saida;
    }

    private static double energia(float[] a) {
        double s = 0;
        for (float v : a) s += v * v;
        return Math.sqrt(s / Math.max(1, a.length));
    }

    /** Como falar o nome do pedaço: "$MA" vira "m a". */
    static String descrever(String nome) {
        String s = nome.startsWith("$") ? nome.substring(1) : nome;
        String marca = "";
        if (s.endsWith("CIRC")) {
            s = s.substring(0, s.length() - 4);
            marca = ", fechado";
        } else if (s.endsWith("TIL")) {
            s = s.substring(0, s.length() - 3);
            marca = ", nasal";
        }
        return s.toLowerCase(java.util.Locale.ROOT) + marca;
    }
}
