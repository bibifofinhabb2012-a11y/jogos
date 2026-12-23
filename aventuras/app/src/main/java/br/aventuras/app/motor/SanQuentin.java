package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.List;

/**
 * Fuga de San Quentin: porte do Pascal do DOSVOX, de Yuri Melo, reescrito por Antonio Borges.
 * As diferenças em relação ao Pascal estão no ANOTACOES.md, seção "San Quentin: defeitos corrigidos".
 */
final class SanQuentin extends Jogo {
    static final int COLHER = 1, LENCOL = 2, ESCADA = 3, SERRA = 4, LIVRO = 5, CRUCIFIXO = 6, CORDA = 7, OSSO = 8, UNIFORME = 9,
            MOEDA = 10, CANIVETE = 11, LANTERNA = 12, CHAVE = 13, GUARDA = 14;
    static final int COM_VOCE = -1;

    private static final String[] NOME = {"", "colher", "lençol", "escada", "serra", "livro", "crucifixo", "corda", "osso", "uniforme",
            "moeda", "canivete", "lanterna", "chave", "guarda"};

    private static final String[] O_NOME = {"", "a colher", "o lençol", "a escada", "a serra", "o livro", "o crucifixo", "a corda", "o osso",
            "o uniforme", "a moeda", "o canivete", "a lanterna", "a chave", "o guarda"};

    private static final String[] A_VISTA = {"", "Há uma colher de prata no chão.", "Há um lindo lençol bordado a ouro aqui.",
            "Tem uma pequena escada ali naquele canto escuro.", "Tem uma serra por aqui.",
            "Há um livro no alto de uma prateleira. Parece valioso.", "Tem um crucifixo dourado aqui.", "Aqui tem uma corda.",
            "Tem um osso enorme no chão. Talvez seja uma boa arma.", "Tem um uniforme de guarda aqui.",
            "Veja! Tem uma moeda de ouro muito rara ali!", "Tem um canivete ali.",
            "Cuidado com a lanterna no chão. Não vá pisá-la.", "Achou a chave! Será esta?", "Há um guarda aqui."};

    private static final String[] LUGAR = {"", "Sua cela", "Corredor de celas", "Refeitório", "Enfermaria", "Almoxarifado", "Horta",
            "Biblioteca", "Salão de visitas", "Cozinha", "Capela", "Túnel secreto", "Geladeira do necrotério", "Sala do diretor",
            "Corredor", "Pátio", "Oficina", "Beira do rio", "Guarita leste", "Cela surda", "Lavanderia", "Guarita sul", "", "",
            "Portão de saída"};

    private static final String[] DESCRICAO = {"", "Você está na sua cela.", "Você se encontra em um longo corredor de celas.",
            "Refeitório. A longa mesa de madeira ainda contém os pratos do jantar.", "Você entra na enfermaria na ponta dos pés.",
            "Você está no almoxarifado.", "Você está na horta. Cuidado, não pise nos legumes.", "Você está na biblioteca.",
            "Você está no salão de visitas.", "Você está na cozinha.", "Você está na capela. Reze para não ser pego.",
            "Você achou um túnel secreto com várias passagens.", "Você está na geladeira do necrotério.",
            "Não pare, pois você está na sala do diretor.", "Você está agora atravessando um corredor.",
            "Você está no pátio. Cuidado, ou os holofotes o denunciarão.", "Você acaba de entrar na oficina.",
            "Você está à beira de um grande rio.", "Você está passando pela guarita leste. Cuidado, é muito arriscado.",
            "Cela surda, onde os presos são castigados.", "Você entrou na lavanderia.", "Muita atenção, você está diante da guarita sul.",
            "", "", "Conseguiu chegar ao portão de saída! Você nota que está trancado com um cadeado impossível de arrombar."};

    /** Saídas fixas de cada lugar. A cela, o túnel e a geladeira mudam: ver saidas(). */
    private static final String[] SAIDAS = {"", "L", "LSO", "LSO", "SO", "LS", "SO", "LS", "NSO", "N", "NL", "NO", "", "NS", "NLS",
            "LSO", "O", "NO", "NLS", "N", "N", "N", "", "", "N"};

    /** Lugares aonde se chega andando, menos a cela. O original sorteava também o 22 e o 23, sem entrada. */
    private static final int[] SORTEAVEIS = {2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 24};

    final int[] onde = new int[15];
    int lugar = 1;
    private int temp = 36;
    boolean celaAberta, tunelCavado, lanternaAcesa, alarme;
    private boolean livroNoAlto = true;
    /** Direção por onde se entrou na geladeira e saídas que o frio deixa perceber. */
    private String entrada = "", saidasFrio = "";

    SanQuentin() {
        int[] inicio = {0, 3, 4, 5, 1, 7, 10, 16, 19, 20, 0, 0, 0, 0, 0};
        System.arraycopy(inicio, 0, onde, 0, onde.length);
    }

    @Override public String id() {
        return "sanquentin";
    }

    @Override public String titulo() {
        return "Fuga de San Quentin";
    }

    @Override public String lugar() {
        return jogando ? LUGAR[lugar] : "Fim da partida";
    }

    @Override public int pontos() {
        return 0;
    }

    @Override public int maximo() {
        return 0;
    }

    @Override public boolean temDiagonais() {
        return false;
    }

    @Override public boolean temCimaBaixo() {
        return false;
    }

    @Override public int salaIgual() {
        return 0;
    }

    @Override public String ambiente() {
        if (!jogando) return "silencio";
        if (lugar == 11 || lugar == 19) return "caverna";
        if (lugar == 17) return "riacho";
        if (lugar == 6 || lugar == 12 || lugar == 15 || lugar == 18 || lugar == 21 || lugar == 24) return "vento";
        return "casa";
    }

    private boolean tem(int o) {
        return onde[o] == COM_VOCE;
    }

    private int carregados() {
        int n = 0;
        for (int i = 1; i < GUARDA; i++) if (tem(i)) n++;
        return n;
    }

    String saidas() {
        if (lugar == 1) return celaAberta ? "L" : "";
        if (lugar == 11) return tunelCavado && tem(COLHER) ? "NSLO" : "NO";
        if (lugar == 12) return tem(LANTERNA) && lanternaAcesa ? "NSO" : saidasFrio;
        return SAIDAS[lugar];
    }

    private int sorteia(int proibido) {
        int l;
        do l = SORTEAVEIS[sorte.ate(SORTEAVEIS.length)];
        while (l == proibido);
        return l;
    }

    @Override protected void comeca() {
        onde[LANTERNA] = sorteia(0);
        onde[CHAVE] = sorteia(0);
        onde[CANIVETE] = sorteia(0);
        onde[GUARDA] = sorteia(lugar);
        diz("Fuga de San Quentin.");
        diz("Scarpi Lantra, conhecido político americano, foi acusado injustamente de ter assassinado barbaramente sua esposa, "
                + "e condenado à prisão perpétua. Encontra-se no presídio de San Quentin, de onde jurou escapar para encontrar "
                + "e punir os reais culpados.");
        diz("Certa noite, valendo-se de um blecaute proveniente de um curto-circuito na casa de força do presídio, "
                + "Scarpi Lantra julgou chegado o momento exato para empreender a fuga e assim alcançar a sonhada liberdade.");
        diz("Seu plano é roubar um uniforme da lavanderia e assim despistar os guardas, tentando percorrer o difícil caminho "
                + "até o portão de saída. Mas você sabe que pode ser necessário encontrar uma arma para enfrentá-los. "
                + "Deve também levar os objetos valiosos que achar, para usar após a fuga.");
        diz("Você vai acompanhá-lo nessa difícil e perigosa empreitada.");
        descreve();
    }

    // ---------------------------------------------------------------- um comando

    @Override protected void executa(String texto) {
        List<String> p = new ArrayList<>();
        for (String s : simples(texto).split(" ")) if (!s.isEmpty()) p.add(s);
        while (p.size() > 1 && (p.get(0).equals("ir") || p.get(0).equals("para") || p.get(0).equals("pra") || p.get(0).equals("o"))) p.remove(0);
        for (int i = p.size() - 1; i > 0; i--) if (p.get(i).matches("o|a|os|as|no|na|um|uma")) p.remove(i);
        String verbo = p.isEmpty() ? "" : p.get(0);
        String objeto = p.size() > 1 ? p.get(1) : "";
        String direcao = direcao(verbo);

        // perguntas sobre o jogo não gastam turno: o guarda não age
        if (verbo.startsWith("olha")) {
            descreve();
            return;
        }
        if (verbo.equals("i") || verbo.startsWith("invent") || verbo.startsWith("listar")) {
            listar();
            return;
        }
        if (verbo.startsWith("pont")) {
            diz("Este jogo não conta pontos. O que vale é fugir. Em objetos de valor, você leva " + valor() + " dólares.");
            return;
        }
        if (verbo.isEmpty() || verbo.startsWith("ajud") || verbo.startsWith("dica")) {
            ajudar();
            return;
        }

        int antes = lugar;
        boolean matar = verbo.startsWith("matar") || verbo.startsWith("atirar");
        if (!guarda(matar)) {
            if (direcao != null) anda(direcao);
            else if (matar) matar();
            else if (verbo.startsWith("pegar") || verbo.startsWith("apanhar") || verbo.startsWith("carregar")) pegar(objeto);
            else if (verbo.startsWith("colocar") || verbo.startsWith("deixar") || verbo.startsWith("largar")) deixar(objeto);
            else if (verbo.startsWith("cavar")) cavar();
            else if (verbo.startsWith("abrir")) abrir();
            else if (verbo.startsWith("serrar")) serrar();
            else if (verbo.startsWith("nadar")) nadar();
            else if (verbo.startsWith("acender")) acender(objeto);
            else if (verbo.startsWith("apagar")) apagar(objeto);
            else if (verbo.startsWith("desist")) perde("Você desistiu.", "fim");
            else diz("Não sei o que é " + verbo + ". Diga ajudar para ouvir exemplos.");
        }
        if (!jogando) return;
        if (lugar == 15 && tem(LANTERNA) && lanternaAcesa) {
            perde("Você está no pátio com a lanterna acesa! Foi fuzilado!", "explosao");
            return;
        }
        if (lugar == 12) frio(antes != 12);
        if (jogando && lugar != antes) descreve();
    }

    private static String direcao(String v) {
        if (v.equals("n") || v.equals("norte")) return "N";
        if (v.equals("s") || v.equals("sul")) return "S";
        if (v.equals("l") || v.equals("e") || v.equals("leste")) return "L";
        if (v.equals("o") || v.equals("w") || v.equals("oeste")) return "O";
        return null;
    }

    private void descreve() {
        som("bipe");
        diz(DESCRICAO[lugar]);
        if (lugar == 1) {
            if (!celaAberta) diz("Está preso.");
            if (alarme) {
                alarme = false;
                diz("O alarme parou de soar.");
            }
        }
        if (lugar == 6) som("planta");
        if (lugar == 10) som("sino");
        if (lugar == 11 && !(tunelCavado && tem(COLHER))) diz("Algumas estão parcialmente bloqueadas, mas parece fácil cavar.");
        if (lugar == 18 && !alarme) {
            alarme = true;
            diz("Você passou por um detector! Os alarmes do presídio dispararam!");
        }
        if (alarme) {
            diz("Um alarme ensurdecedor soa no presídio.");
            som("sirene");
        }
        for (int i = 1; i <= GUARDA; i++) if (onde[i] == lugar) diz(A_VISTA[i]);
        if (lugar != 12 || (tem(LANTERNA) && lanternaAcesa)) direcoes();
    }

    private void direcoes() {
        String s = saidas();
        if (s.isEmpty()) return;
        List<String> n = new ArrayList<>();
        if (s.contains("N")) n.add("norte");
        if (s.contains("S")) n.add("sul");
        if (s.contains("L")) n.add("leste");
        if (s.contains("O")) n.add("oeste");
        diz("Pode seguir para: " + String.join(", ", n) + ".");
    }

    private void frio(boolean chegou) {
        if (tem(LANTERNA) && lanternaAcesa) {
            temp = 36;
            return;
        }
        saidasFrio = "";
        if (temp == 36) {
            diz("Está horrivelmente frio e escuro.");
            if (entrada.equals("N")) saidasFrio = "S";
            if (entrada.equals("S")) saidasFrio = "N";
            if (entrada.equals("L")) saidasFrio = "O";
            if (entrada.equals("O")) saidasFrio = "L";
        }
        if (tem(LENCOL)) {
            if (temp == 36) diz("Felizmente você tem o lençol, que o protege um pouco do frio.");
            temp -= 2;
        } else {
            temp -= 5;
        }
        diz("Sua temperatura corporal baixou para " + temp + " graus.");
        if (temp < 10) {
            perde("Você desmaia de frio. Seu corpo é encontrado no dia seguinte. Você está morto.", "morte");
            return;
        }
        diz(temp > 25 ? "Sua noção de direção está seriamente prejudicada." : "Você rodopia. Continue caminhando, pode ser que dê sorte.");
        String d = String.valueOf("NSO".charAt(sorte.ate(3)));
        if (!saidasFrio.contains(d)) saidasFrio += d;
        if (chegou) {
            for (int i = 1; i <= GUARDA; i++) if (onde[i] == lugar) diz(A_VISTA[i]);
        }
    }

    /** Verdadeiro se o guarda consumiu o turno. */
    private boolean guarda(boolean matar) {
        if (lugar == 1) return false;
        if (onde[GUARDA] != lugar) {
            if (sorte.ate(20) == 1 || (alarme && sorte.ate(4) == 1)) {
                diz("Um guarda! Cuidado!");
                som("batida_seca");
                onde[GUARDA] = lugar;
            }
            return false;
        }
        if (matar) return false;
        if (tem(UNIFORME)) {
            diz("Ele viu você de uniforme e pensou que era outro guarda. Foi embora.");
            som("passos");
            onde[GUARDA] = sorteia(lugar);
            return true;
        }
        List<Integer> meus = new ArrayList<>();
        for (int i = 1; i < GUARDA; i++) if (tem(i)) meus.add(i);
        if (meus.isEmpty()) {
            perde("Você não tem nada para subornar este guarda. Ele prende você, em nome da lei!", "ferro");
            return true;
        }
        int k = meus.get(sorte.ate(meus.size()));
        onde[k] = 0;
        onde[GUARDA] = sorteia(lugar);
        diz("Você conseguiu subornar o guarda com o seguinte objeto: " + NOME[k] + ".");
        som("moeda");
        return true;
    }

    private void anda(String d) {
        if (!saidas().contains(d)) {
            diz("Você está dando cabeçadas na parede. Tente outro caminho.");
            som("batida");
            return;
        }
        lugar += d.equals("N") ? -6 : d.equals("S") ? 6 : d.equals("L") ? 1 : -1;
        entrada = d;
        som("passos");
    }

    private static int objeto(String nome) {
        if (nome.isEmpty()) return 0;
        for (int i = 1; i <= GUARDA; i++) if (simples(NOME[i]).startsWith(nome) || nome.startsWith(simples(NOME[i]))) return i;
        return 0;
    }

    private void pegar(String nome) {
        if (nome.isEmpty()) {
            diz("Pegar o quê?");
            return;
        }
        int g = objeto(nome);
        if (g == 0 || g == GUARDA) {
            diz(g == 0 ? "Não sei o que é " + nome + "." : "O guarda não é coisa que se pegue.");
        } else if (tem(g)) {
            diz("Você já pegou este objeto.");
        } else if (onde[g] != lugar) {
            diz("Este objeto não está aqui.");
        } else if (carregados() >= 3 && !tem(CORDA) && g != CORDA) {
            diz("Você não tem como carregar tantos objetos. Só se tivesse uma corda para amarrar. "
                    + "Vai ter que deixar um objeto para pegar este.");
        } else if (g == LIVRO && livroNoAlto && !tem(ESCADA)) {
            diz("O livro está numa prateleira muito alta, você precisaria de uma escada.");
        } else {
            if (g == LIVRO && livroNoAlto) {
                diz("Que sorte você ter uma escada, assim pôde pegar o livro.");
                livroNoAlto = false;
            }
            onde[g] = COM_VOCE;
            diz("Certo, você pegou " + O_NOME[g] + ".");
            som("pegar");
        }
    }

    private void deixar(String nome) {
        if (nome.isEmpty()) {
            diz("Largar o quê?");
            return;
        }
        int g = objeto(nome);
        if (g == 0) {
            diz("Não sei o que é " + nome + ".");
        } else if (!tem(g)) {
            diz("Você não pode largar o que não tem.");
        } else {
            onde[g] = lugar;
            diz("Certo, você largou " + O_NOME[g] + ".");
            som("largar");
        }
    }

    private void matar() {
        if (!tem(CANIVETE) && !tem(OSSO)) {
            diz("Você não tem nenhum objeto cortante consigo.");
            if (onde[GUARDA] == lugar) {
                diz("O guarda viu você e deu o alarme!");
                som("sirene");
                alarme = true;
            }
        } else if (onde[GUARDA] != lugar) {
            diz("Matar quem?");
        } else {
            diz("Você matou este guarda!");
            som("faca");
            onde[GUARDA] = 0;
        }
    }

    private void cavar() {
        if (lugar != 11 || tunelCavado) {
            diz("Cavar onde?");
        } else if (tem(ESCADA)) {
            perde("Horrível distração! A escada fez com que você se entalasse no túnel.", "batida");
        } else if (!tem(COLHER)) {
            diz("Você não tem a colher!");
        } else {
            tunelCavado = true;
            diz("Certo, o túnel está aberto.");
            som("cavar");
            direcoes();
        }
    }

    private void abrir() {
        if (lugar != 24) {
            diz("O quê? Não tem como fazer isso aqui.");
        } else if (!tem(CHAVE)) {
            diz("Abrir com o quê?");
        } else if (tem(OSSO)) {
            perde("Você fugiu! Mas, por causa do osso que carregava, os cães farejaram você.", "latido");
        } else {
            jogando = false;
            som("porta_abre");
            som("vitoria");
            diz("Parabéns!!! Você conseguiu a liberdade!");
            if (tem(LIVRO)) diz("Está com um livro raríssimo que vale 80.000 dólares!");
            if (tem(CRUCIFIXO)) diz("Está com um crucifixo que vale 25.000 dólares!");
            if (tem(MOEDA)) diz("Está com uma moeda de ouro que vale 8.000 dólares!");
            diz("Use ao máximo sua liberdade! E lembre-se de que o crime não compensa!");
        }
    }

    private void serrar() {
        if (lugar != 1 || celaAberta) {
            diz("Serrar o quê?");
        } else if (!tem(SERRA)) {
            diz("Você não tem a serra.");
        } else {
            celaAberta = true;
            diz("Certo, você serrou a grade. A cela está aberta.");
            som("serrote");
            direcoes();
        }
    }

    private void nadar() {
        if (lugar != 17) {
            diz("Nadar onde?");
            return;
        }
        if (tem(SERRA)) {
            diz("Não é possível nadar carregando tudo isso.");
            return;
        }
        som("agua");
        if (!tem(MOEDA)) {
            onde[MOEDA] = COM_VOCE;
            diz("Você achou uma moeda de ouro! Mas volte! A correnteza está muito forte.");
            som("moeda");
        } else {
            onde[MOEDA] = 0;
            diz("Você engoliu muita água, a correnteza é tremenda! Não há como sair deste jeito. Você perdeu a moeda na correnteza.");
        }
    }

    private void acender(String nome) {
        if (nome.isEmpty()) diz("Acender o quê?");
        else if (objeto(nome) != LANTERNA) diz("Isso não acende.");
        else if (!tem(LANTERNA)) diz("Você não pode acender o que não tem.");
        else if (lanternaAcesa) diz("Já está acesa.");
        else {
            lanternaAcesa = true;
            diz("Certo, a lanterna está acesa.");
            som("lanterna");
        }
    }

    private void apagar(String nome) {
        if (nome.isEmpty()) diz("Apagar o quê?");
        else if (objeto(nome) != LANTERNA) diz("Isso não apaga.");
        else if (!tem(LANTERNA)) diz("Você não pode apagar o que não tem.");
        else if (!lanternaAcesa) diz("Já está apagada.");
        else {
            lanternaAcesa = false;
            diz("Certo, a lanterna está apagada.");
            som("lanterna_fraca");
        }
    }

    private void listar() {
        List<String> n = new ArrayList<>();
        for (int i = 1; i < GUARDA; i++) if (tem(i)) n.add(NOME[i] + (i == LANTERNA && lanternaAcesa ? " acesa" : ""));
        diz(n.isEmpty() ? "Você não está carregando nada." : "Você está carregando: " + String.join(", ", n) + ".");
    }

    private String valor() {
        int v = (tem(LIVRO) ? 80 : 0) + (tem(CRUCIFIXO) ? 25 : 0) + (tem(MOEDA) ? 8 : 0);
        return v == 0 ? "zero" : v + ".000";
    }

    private void ajudar() {
        if (lugar == 17 && tem(SERRA)) diz("Alguns objetos podem ser pesados demais!");
        else if (lugar == 14 && tem(LANTERNA) && lanternaAcesa) diz("Cuidado! Certos objetos chamam muita atenção!");
        else if (lugar == 12 && !tem(LANTERNA)) diz("Você não devia ter entrado aqui sem uma lanterna!");
        if (alarme) diz("Se você conseguir voltar para sua cela, o alarme vai parar.");
        diz("Exemplos de comandos: pegar serra, serrar, largar serra, acender lanterna, abrir, listar, olhar. "
                + "Para andar, diga norte, sul, leste ou oeste, ou só a primeira letra.");
    }

    private void perde(String motivo, String efeito) {
        jogando = false;
        som(efeito);
        som("fim");
        diz(motivo);
        diz("Sua tentativa de fuga não funcionou. Fim do jogo.");
    }

    @Override public List<Acao> acoes() {
        List<Acao> r = new ArrayList<>();
        if (!jogando) return r;
        if (onde[GUARDA] == lugar && (tem(CANIVETE) || tem(OSSO))) r.add(new Acao("matar o guarda", "matar guarda"));
        if (lugar == 1 && !celaAberta && tem(SERRA)) r.add(new Acao("serrar a grade", "serrar"));
        if (lugar == 11 && !tunelCavado && tem(COLHER)) r.add(new Acao("cavar", "cavar"));
        if (lugar == 17) r.add(new Acao("nadar", "nadar"));
        if (lugar == 24) r.add(new Acao("abrir o portão", "abrir"));
        for (int i = 1; i < GUARDA; i++) if (onde[i] == lugar) r.add(new Acao("pegar " + O_NOME[i], "pegar " + NOME[i]));
        if (tem(LANTERNA)) {
            r.add(lanternaAcesa ? new Acao("apagar a lanterna", "apagar lanterna") : new Acao("acender a lanterna", "acender lanterna"));
        }
        for (int i = 1; i < GUARDA; i++) if (tem(i)) r.add(new Acao("largar " + O_NOME[i], "largar " + NOME[i]));
        return r;
    }

    @Override protected void troca(Cofre c) {
        c.v("onde", onde);
        lugar = c.i("lugar", lugar);
        temp = c.i("temperatura", temp);
        entrada = c.s("entrada", entrada);
        saidasFrio = c.s("frio", saidasFrio);
        boolean[] b = {celaAberta, tunelCavado, lanternaAcesa, alarme, livroNoAlto};
        c.v("marcas", b);
        celaAberta = b[0];
        tunelCavado = b[1];
        lanternaAcesa = b[2];
        alarme = b[3];
        livroNoAlto = b[4];
        if (lugar < 1 || lugar > 24 || LUGAR[lugar].isEmpty()) throw new IllegalArgumentException("Lugar errado no jogo salvo.");
    }
}
