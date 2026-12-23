package br.aventuras.app;

import android.content.Context;

/** Cores e tamanho de letra escolhidos nos ajustes. */
final class Tema {
    static final String[] NOMES = {"Noite no mar", "Pergaminho", "Caverna", "Preto e amarelo", "Preto no branco"};
    static final String[] LETRAS = {"Normal", "Grande", "Enorme", "Gigante"};
    static final String[] BARRAS = {"Transparentes", "Escurecidas de leve", "Escondidas"};

    private static final int[][] CORES = {
            // fundo de cima, fundo de baixo, texto, destaque, botão, texto do botão, borda
            {0xFF0B1B33, 0xFF12395B, 0xFFF4F1E4, 0xFFFFD166, 0xFF1B4A73, 0xFFFFFFFF, 0xFF4FB3D9},
            {0xFFF6E8C8, 0xFFE4C892, 0xFF2B1B0E, 0xFF7A2E0E, 0xFF6B3F1D, 0xFFFFFFFF, 0xFF3F2410},
            {0xFF17131F, 0xFF33263F, 0xFFF2ECF7, 0xFFFFB454, 0xFF4B3A63, 0xFFFFFFFF, 0xFF9C83BF},
            {0xFF000000, 0xFF000000, 0xFFFFEB3B, 0xFFFFFFFF, 0xFF000000, 0xFFFFEB3B, 0xFFFFEB3B},
            {0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000, 0xFF00338C, 0xFFFFFFFF, 0xFF000000, 0xFF000000}};

    final int cima, baixo, texto, destaque, botao, textoBotao, borda;
    final boolean claro;
    /** Letra do texto do jogo, em sp. */
    final float letra;

    Tema(Context c) {
        int n = Math.max(0, Math.min(CORES.length - 1, Ajustes.numero(c, "tema")));
        int[] k = CORES[n];
        cima = k[0];
        baixo = k[1];
        texto = k[2];
        destaque = k[3];
        botao = k[4];
        textoBotao = k[5];
        borda = k[6];
        claro = n == 1 || n == 4;
        letra = new float[]{17, 21, 26, 34}[Math.max(0, Math.min(3, Ajustes.numero(c, "letra")))];
    }
}
