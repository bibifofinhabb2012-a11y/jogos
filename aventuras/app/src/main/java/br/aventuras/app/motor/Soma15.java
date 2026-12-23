package br.aventuras.app.motor;

/** Soma 15: arrumar de 1 a 9 para toda linha, coluna e diagonal somar 15, trocando duas casas por vez. */
public final class Soma15 extends Tabuleiro {
    private static final int[][] TRIOS = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};

    Soma15() {
        casas = new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9};
    }

    @Override public String titulo() {
        return "Soma 15";
    }

    @Override public String regras() {
        return "Arrume os números de 1 a 9 para que cada linha, cada coluna e cada diagonal some 15. Toque em duas casas para trocar os números de lugar.";
    }

    @Override public int linhas() {
        return 3;
    }

    @Override public int colunas() {
        return 3;
    }

    @Override public String desenho(int c) {
        return Integer.toString(casas[c]);
    }

    @Override public String rotulo(int c) {
        return casas[c] + ", " + posicao(c);
    }

    @Override public String toca(int c) {
        if (escolhida == c) {
            escolhida = -1;
            return "Solto.";
        }
        if (escolhida < 0) {
            escolhida = c;
            return casas[c] + " escolhido. Toque na casa para trocar.";
        }
        lembra();
        int a = casas[escolhida], b = casas[c];
        casas[escolhida] = b;
        casas[c] = a;
        escolhida = -1;
        return "Trocou " + a + " com " + b + ". " + situacao();
    }

    private int somas() {
        int n = 0;
        for (int[] t : TRIOS) if (casas[t[0]] + casas[t[1]] + casas[t[2]] == 15) n++;
        return n;
    }

    @Override public boolean venceu() {
        return somas() == TRIOS.length;
    }

    @Override public String situacao() {
        if (venceu()) return "Tudo soma 15! Vitória em " + jogadas + " trocas.";
        StringBuilder s = new StringBuilder("Linhas somam ");
        for (int i = 0; i < 6; i++) {
            if (i == 3) s.append(". Colunas somam ");
            else if (i > 0) s.append(", ");
            s.append(casas[TRIOS[i][0]] + casas[TRIOS[i][1]] + casas[TRIOS[i][2]]);
        }
        return s.append(". Diagonais somam ").append(casas[0] + casas[4] + casas[8]).append(" e ").append(casas[2] + casas[4] + casas[6]).append('.').toString();
    }
}
