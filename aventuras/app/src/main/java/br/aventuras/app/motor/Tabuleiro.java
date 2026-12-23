package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.List;

/** Jogos de tabuleiro em grade: a tela só pergunta o rótulo de cada casa e avisa onde tocou. */
public abstract class Tabuleiro {
    protected int[] casas;
    /** Casa escolhida no primeiro toque, ou -1. */
    protected int escolhida = -1;
    protected int jogadas;
    private final List<String> antes = new ArrayList<>();

    public static Tabuleiro novo(String id) {
        if ("resta1".equals(id)) return new Resta1();
        if ("soma15".equals(id)) return new Soma15();
        throw new IllegalArgumentException("Tabuleiro desconhecido: " + id);
    }

    public abstract String titulo();

    public abstract String regras();

    public abstract int linhas();

    public abstract int colunas();

    /** Falso para os cantos que não existem. */
    public boolean existe(int casa) {
        return true;
    }

    /** O que aparece na casa. */
    public abstract String desenho(int casa);

    /** O que o leitor de tela diz da casa. */
    public abstract String rotulo(int casa);

    /** Toca numa casa e devolve o que falar. */
    public abstract String toca(int casa);

    public abstract String situacao();

    public abstract boolean venceu();

    public final int escolhida() {
        return escolhida;
    }

    protected final String posicao(int casa) {
        return "linha " + (casa / colunas() + 1) + " coluna " + (casa % colunas() + 1);
    }

    protected final void lembra() {
        antes.add(numeros());
        if (antes.size() > 200) antes.remove(0);
        jogadas++;
    }

    public final String desfaz() {
        escolhida = -1;
        if (antes.isEmpty()) return "Nada para desfazer.";
        poe(antes.remove(antes.size() - 1));
        jogadas--;
        return "Desfeito. " + situacao();
    }

    private String numeros() {
        StringBuilder s = new StringBuilder();
        for (int c : casas) s.append(c);
        return s.toString();
    }

    private void poe(String s) {
        if (s.length() != casas.length) throw new IllegalArgumentException("Tabuleiro salvo com tamanho errado.");
        for (int i = 0; i < casas.length; i++) casas[i] = s.charAt(i) - '0';
    }

    public final String salva() {
        Cofre c = new Cofre();
        troca(c);
        return c.texto();
    }

    public final void abre(String texto) {
        troca(Cofre.de(texto));
    }

    private void troca(Cofre c) {
        poe(c.s("casas", numeros()));
        jogadas = c.i("jogadas", jogadas);
        c.lista("antes", antes);
        escolhida = -1;
    }
}
