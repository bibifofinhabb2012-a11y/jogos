package br.aventuras.app.motor;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** O que os dois jogos têm em comum. Java puro: nada de Android aqui, para testar com o javac. */
public abstract class Jogo {
    /** O que o jogo espera agora. */
    public enum Espera { COMANDO, SIM_NAO, NUMERO, TEXTO, TECLA }

    private final StringBuilder fala = new StringBuilder();
    private final List<String> sons = new ArrayList<>();
    protected final Sorteio sorte = new Sorteio();
    protected Espera espera = Espera.COMANDO;
    protected boolean jogando = true;
    protected boolean mudou;

    public static Jogo novo(String id) {
        if ("pirata".equals(id)) return new Pirata();
        if ("colossal".equals(id)) return new Colossal();
        if ("sanquentin".equals(id)) return new SanQuentin();
        if (id.startsWith("roteiro-") && Roteiro.biblioteca != null) return Roteiro.biblioteca.abre(id);
        throw new IllegalArgumentException("Jogo desconhecido: " + id);
    }

    public abstract String id();

    public abstract String titulo();

    /** Nome curto do lugar atual. */
    public abstract String lugar();

    public abstract int pontos();

    public abstract int maximo();

    /** Som de fundo do lugar. */
    public abstract String ambiente();

    /** Só as ações que fazem sentido com o que está à vista ou com você. */
    public abstract List<Acao> acoes();

    /** Verdadeiro se as diagonais (nordeste etc.) existem neste jogo. */
    public abstract boolean temDiagonais();

    /** Falso se não se anda por pontos cardeais. */
    public boolean temBussola() {
        return true;
    }

    public boolean temCimaBaixo() {
        return true;
    }

    /**
     * Número da sala nos trechos de lugares iguais, ou 0 fora deles.
     * Só o modo fácil usa, para dar um som a cada sala.
     */
    public abstract int salaIgual();

    protected abstract void comeca();

    protected abstract void executa(String texto);

    protected abstract void troca(Cofre c);

    public final Espera espera() {
        return espera;
    }

    public final boolean acabou() {
        return !jogando;
    }

    public final Resposta inicia(long semente) {
        sorte.semente(semente);
        comeca();
        mudou = true;
        return responde();
    }

    public final Resposta comando(String texto) {
        mudou = false;
        if (jogando) executa(texto == null ? "" : texto.trim());
        else diz("A partida acabou. Comece outra ou abra um ponto salvo.");
        return responde();
    }

    public final void estado(Cofre c) {
        espera = Espera.valueOf(c.s("espera", espera.name()));
        jogando = c.b("jogando", jogando);
        sorte.estado = c.l("sorte", sorte.estado);
        troca(c);
    }

    private Resposta responde() {
        Resposta r = new Resposta(fala.toString().trim(), new ArrayList<>(sons), mudou);
        fala.setLength(0);
        sons.clear();
        return r;
    }

    /** Cada chamada vira um parágrafo da resposta. */
    protected final void diz(String t) {
        if (t.trim().isEmpty()) return;
        if (fala.length() > 0) fala.append('\n');
        fala.append(t.trim());
    }

    protected final void som(String nome) {
        if (!sons.contains(nome)) sons.add(nome);
    }

    /** Minúsculas, sem acento, sem pontuação e com um espaço só. */
    public static String simples(String t) {
        String s = Normalizer.normalize(t.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return s.replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9?+]+", " ").trim();
    }

    /** Sim = 1, não = 0, outra coisa = -1. */
    protected static int simNao(String t) {
        String s = simples(t);
        if (s.equals("s") || s.equals("y") || s.startsWith("sim") || s.equals("quero") || s.equals("claro")) return 1;
        if (s.equals("n") || s.startsWith("nao")) return 0;
        return -1;
    }

    protected static String maiuscula(String t) {
        return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
    }
}
