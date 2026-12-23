package br.aventuras.app.motor;

/** Resta 1: a peça só sai do lugar depois de a jogada ser conferida. */
public final class Resta1 extends Tabuleiro {
    private static final int LADO = 7;

    Resta1() {
        casas = new int[LADO * LADO];
        for (int i = 0; i < casas.length; i++) casas[i] = existe(i) && i != 24 ? 1 : 0;
    }

    @Override public String titulo() {
        return "Resta 1";
    }

    @Override public String regras() {
        return "Pule uma peça por cima da vizinha, na horizontal ou na vertical, para uma casa vazia. A peça pulada sai. O objetivo é restar uma só. "
                + "Toque na peça e depois na casa vazia de destino.";
    }

    @Override public int linhas() {
        return LADO;
    }

    @Override public int colunas() {
        return LADO;
    }

    @Override public boolean existe(int c) {
        int l = c / LADO, k = c % LADO;
        return l > 1 && l < 5 || k > 1 && k < 5;
    }

    @Override public String desenho(int c) {
        return casas[c] == 1 ? "\u25CF" : "\u25CB";
    }

    @Override public String rotulo(int c) {
        return (casas[c] == 1 ? "peça" : "vazia") + ", " + posicao(c);
    }

    /** A casa pulada entre as duas, ou -1 se a jogada não vale. */
    private int pulada(int de, int para) {
        if (!existe(de) || !existe(para) || casas[de] != 1 || casas[para] != 0) return -1;
        int l = Math.abs(de / LADO - para / LADO), k = Math.abs(de % LADO - para % LADO);
        if (!(l == 2 && k == 0 || l == 0 && k == 2)) return -1;
        int m = (de + para) / 2;
        return casas[m] == 1 ? m : -1;
    }

    @Override public String toca(int c) {
        if (casas[c] == 1) {
            if (escolhida == c) {
                escolhida = -1;
                return "Peça solta.";
            }
            escolhida = c;
            int n = 0;
            for (int p = 0; p < casas.length; p++) if (pulada(c, p) >= 0) n++;
            return "Peça escolhida, " + posicao(c) + "." + (n == 0 ? " Ela não tem jogada agora." : "");
        }
        if (escolhida < 0) return "Casa vazia. Escolha primeiro uma peça.";
        int m = pulada(escolhida, c);
        if (m < 0) return "Não vale: a peça da " + posicao(escolhida) + " precisa pular uma vizinha em linha reta e cair na casa logo depois.";
        lembra();
        casas[escolhida] = 0;
        casas[m] = 0;
        casas[c] = 1;
        escolhida = -1;
        return "Pulou para " + posicao(c) + ". " + situacao();
    }

    private int pecas() {
        int n = 0;
        for (int x : casas) n += x;
        return n;
    }

    boolean temJogada() {
        for (int c = 0; c < casas.length; c++) for (int p = 0; p < casas.length; p++) if (pulada(c, p) >= 0) return true;
        return false;
    }

    @Override public boolean venceu() {
        return pecas() == 1;
    }

    @Override public String situacao() {
        int n = pecas();
        if (n == 1) return "Restou uma! Vitória em " + jogadas + " jogadas.";
        return "Restam " + n + " peças." + (temJogada() ? "" : " Não há mais jogadas. Desfaça ou comece de novo.");
    }
}
