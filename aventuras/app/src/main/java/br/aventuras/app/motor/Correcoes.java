package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Consertos e melhorias aplicados ao carregar um roteiro conhecido, sem mexer no arquivo.
 * O roteiro é reconhecido pelo nome do arquivo.
 */
final class Correcoes {
    /** Pergunta que o app responde sozinho porque a parte já visitada diz a resposta. */
    static final class Lembranca {
        final String visitada, tecla, frase;

        Lembranca(String visitada, String tecla, String frase) {
            this.visitada = visitada;
            this.tecla = tecla;
            this.frase = frase;
        }
    }

    /** Rótulo da pergunta: respostas possíveis. Visitada vazia vale quando nenhuma outra valeu. */
    final Map<String, List<Lembranca>> responde = new HashMap<>();
    /** Rótulo da pergunta: teclas que somem quando a parte foi visitada. */
    final Map<String, List<Lembranca>> esconde = new HashMap<>();
    /** Nome claro de uma tecla ou do rótulo para onde ela leva. */
    final Map<String, String> nomes = new HashMap<>();
    private final List<String[]> trocas = new ArrayList<>();

    private Correcoes() {
    }

    static Correcoes de(String arquivo) {
        Correcoes c = new Correcoes();
        String n = Jogo.simples(arquivo.replaceAll("(?i)\\.pro$", ""));
        if (n.contains("x com")) {
            c.troca("(?i)@3945\\b", "@39");
            c.troca("(?i)@esperateclaop", "@esperateclarop");
            c.troca("(?i)desvia\\s+@ajuda", "chama @ajuda");
            c.responde.put("OPÇÕES2", Arrays.asList(new Lembranca("9", "1", "Você está com o rifle."), new Lembranca("16", "2", "Você está com a pistola.")));
            List<Lembranca> kenner = Arrays.asList(new Lembranca("45", "1", "Kenner Wayne morreu na sala das luzes."),
                    new Lembranca("", "2", "Kenner Wayne não morreu na sala das luzes."));
            c.responde.put("OPÇÕES8", kenner);
            c.responde.put("OPÇÕES13", kenner);
            c.esconde.put("OPÇÕES5", Arrays.asList(new Lembranca("9", "12", ""), new Lembranca("16", "34", "")));
        } else if (n.contains("arsenal")) {
            // a parte 28 mandava ir a um número que não é a tecla
            c.troca("(?i)vá ao 9\\b", "tecle 1");
            c.troca("(?i)vá ao 6\\b", "tecle 2");
        } else if (n.startsWith("cdz")) {
            c.troca("(?i)(\\$golpelutador)(\\$complemento2)", "$1 $2");
            c.nome("CIMA1", "Outro lutador, para cima", "BAIXO1", "Outro lutador, para baixo", "BATALHA", "Lutar com este",
                    "SOCO", "Soco", "CHUTE", "Chute", "BLOQUEIO", "Bloquear", "SOCOS", "Sequência de socos", "CHUTES", "Sequência de chutes", "SOCOCOMSALTO", "Soco com salto", "CHUTECOMSALTO", "Chute com salto",
                    "SOCOAGAIXADO", "Soco de baixo para cima", "CHUTERASTEIRO", "Rasteira", "PODER1", "Poder 1", "PODER2", "Poder 2", "VIDA", "Pontos de vida",
                    "AGAIXAMENTO", "Abaixar", "ESQUERDA", "Desviar para a esquerda", "DIREITA", "Desviar para a direita", "r", "Ouvir de novo", "SALTO", "Saltar");
            c.esconde.put("OPÇÕES", Collections.singletonList(new Lembranca("", "!", "")));
        } else if (n.startsWith("labirinto")) {
            c.nome("e", "Quantas esferas", "m", "Quantos movimentos", "REPETIR", "Ouvir a sala de novo", "PEGAR", "Pegar o que há aqui", "ATACAR", "Arremessar esfera");
            c.troca("(?i)^escreve \"movimentos\"&$", "escreve \"movimentos \"&");
        } else if (n.startsWith("pedra papel")) {
            c.nome("1", "Pedra", "2", "Papel", "3", "Tesoura", "p", "Placar");
        } else if (n.startsWith("raciomat")) {
            c.troca("(?i)^l[eê] edita u$", "LÊ U");
        }
        return c;
    }

    private void troca(String de, String para) {
        trocas.add(new String[]{de, para});
    }

    private void nome(String... pares) {
        for (int i = 0; i < pares.length; i += 2) nomes.put(pares[i], pares[i + 1]);
    }

    List<String> aplica(String arquivo, List<String> linhas) {
        List<String> r = new ArrayList<>();
        boolean labirinto = Jogo.simples(arquivo).startsWith("labirinto");
        boolean aberto = false;
        for (String l : linhas) {
            for (String[] t : trocas) l = l.replaceAll(t[0], t[1]);
            // no labirinto, dois "se" de várias linhas não têm "fim se"
            if (labirinto && aberto && l.toLowerCase(java.util.Locale.ROOT).startsWith("se ")) {
                r.add("fim se");
                aberto = false;
            }
            if (l.equalsIgnoreCase("fim se")) aberto = false;
            if (labirinto && l.matches("(?i)se o == \"[em]\"")) aberto = true;
            r.add(l);
        }
        return r;
    }
}
