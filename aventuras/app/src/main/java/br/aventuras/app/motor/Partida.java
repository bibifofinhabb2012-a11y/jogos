package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.List;

/** Uma partida em andamento: o jogo, a última resposta e o diário. */
public final class Partida {
    private static final int LIMITE_DIARIO = 200;

    public final Jogo jogo;
    private String ultima = "";
    private final List<String> mensagens = new ArrayList<>();
    private final List<String> lugares = new ArrayList<>();
    /** Estados antes de cada escolha, para voltar nos livros-jogo. O mais novo no fim. */
    private final List<String> escolhas = new ArrayList<>();
    private int comandos;

    private Partida(Jogo j) {
        jogo = j;
    }

    public static Partida nova(String id, long semente) {
        Partida p = new Partida(Jogo.novo(id));
        p.guarda(null, p.jogo.inicia(semente));
        return p;
    }

    public static Partida abre(String texto) {
        Cofre c = Cofre.de(texto);
        if (c.i("formato", 1) != 1) throw new IllegalArgumentException("Este jogo salvo é de uma versão mais nova do app.");
        Partida p = new Partida(Jogo.novo(c.s("jogo", "")));
        p.troca(c);
        return p;
    }

    public String salva() {
        Cofre c = new Cofre();
        c.i("formato", 1);
        c.s("jogo", jogo.id());
        troca(c);
        return c.texto();
    }

    private void troca(Cofre c) {
        ultima = c.s("ultima", ultima);
        comandos = c.i("comandos", comandos);
        c.lista("mensagens", mensagens);
        c.lista("lugares", lugares);
        c.lista("escolhas", escolhas);
        jogo.estado(c);
    }

    private static final int LIMITE_ESCOLHAS = 12;

    public boolean podeVoltar() {
        return !escolhas.isEmpty();
    }

    /** Desfaz a última escolha que mudou de parte. O diário guarda que voltou. */
    public Resposta volta() {
        if (escolhas.isEmpty()) return new Resposta("Não há escolha para desfazer.", new ArrayList<>(), false);
        List<String> l = new ArrayList<>();
        Cofre c = Cofre.de(escolhas.remove(escolhas.size() - 1));
        String antes = c.s("ultima", "");
        jogo.estado(c);
        Resposta r = new Resposta(antes, l, true);
        guarda("voltar uma escolha", r);
        return r;
    }

    public Resposta comando(String texto) {
        comandos++;
        String antes = null;
        if (jogo instanceof Roteiro && ((Roteiro) jogo).aventura()) {
            Cofre c = new Cofre();
            c.s("ultima", ultima);
            jogo.estado(c);
            antes = c.texto();
        }
        Resposta r = jogo.comando(texto);
        if (antes != null && r.mudouDeLugar) {
            escolhas.add(antes);
            if (escolhas.size() > LIMITE_ESCOLHAS) escolhas.remove(0);
        }
        guarda(texto.trim(), r);
        return r;
    }

    private void guarda(String comando, Resposta r) {
        ultima = r.texto;
        mensagens.add((comando == null ? "" : "Você: " + comando + "\n") + r.texto);
        while (mensagens.size() > LIMITE_DIARIO) mensagens.remove(0);
        String l = jogo.lugar();
        if (!jogo.acabou() && !l.equals("Escuro absoluto") && !l.equals("Lugar nenhum") && !lugares.contains(l)) lugares.add(l);
    }

    public String ultima() {
        return ultima;
    }

    public int comandos() {
        return comandos;
    }

    /** Da mais antiga para a mais nova. */
    public List<String> mensagens() {
        return mensagens;
    }

    /** Na ordem em que foram visitados pela primeira vez. */
    public List<String> lugares() {
        return lugares;
    }

    public String resumo() {
        return jogo.maximo() == 0 ? jogo.lugar() : jogo.lugar() + ", " + jogo.pontos() + " de " + jogo.maximo() + " pontos";
    }
}
