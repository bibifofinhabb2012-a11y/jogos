package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.List;

/**
 * Ilha do Pirata: porte do Pascal de Antonio Borges (DOSVOX, 2001; contribuições de Paulo Santos Ramos, 2006)
 * do jogo em BASIC de David Meny (1985, Menco).
 * As diferenças em relação ao Pascal estão no ANOTACOES.md, seção "Pirata: defeitos corrigidos".
 */
final class Pirata extends Jogo {
    /** N, S, L, O, cima, baixo de cada lugar. */
    private static final int[][] MAPA = {
            {}, {0, 0, 0, 0, 0, 6}, {2, 2, 3, 2, 0, 0}, {2, 3, 4, 0, 6, 0}, {0, 0, 0, 3, 8, 0}, {0, 5, 10, 9, 0, 0},
            {0, 0, 12, 11, 1, 3}, {0, 17, 0, 0, 0, 0}, {0, 0, 0, 0, 0, 4}, {5, 10, 13, 9, 0, 0}, {5, 19, 10, 9, 0, 0},
            {6, 15, 12, 0, 0, 0}, {6, 16, 0, 11, 0, 0}, {9, 0, 0, 18, 0, 0}, {0, 19, 14, 20, 0, 0}, {0, 0, 0, 0, 0, 0},
            {12, 0, 17, 15, 0, 0}, {7, 22, 18, 16, 0, 0}, {13, 0, 0, 17, 0, 0}, {14, 18, 19, 10, 0, 0}, {0, 0, 21, 14, 0, 0},
            {0, 0, 0, 20, 0, 0}, {17, 39, 43, 43, 43, 43}, {0, 0, 0, 0, 21, 0}, {0, 0, 29, 28, 0, 0}, {0, 29, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 0}, {0, 31, 0, 0, 0, 0}, {24, 32, 29, 0, 0, 0}, {0, 33, 24, 28, 0, 0}, {0, 0, 31, 0, 0, 0},
            {27, 37, 0, 30, 33, 0}, {28, 38, 33, 0, 0, 0}, {29, 39, 0, 32, 0, 31}, {0, 0, 0, 0, 0, 32}, {0, 0, 0, 0, 0, 33},
            {0, 40, 37, 0, 0, 0}, {31, 41, 0, 36, 39, 0}, {32, 42, 39, 0, 0, 0}, {33, 0, 0, 38, 0, 37}, {36, 0, 0, 0, 0, 0},
            {37, 0, 0, 0, 0, 0}, {38, 0, 0, 0, 0, 0}, {0, 0, 0, 0, 0, 0}, {0, 0, 11, 0, 0, 45}, {0, 0, 0, 0, 44, 0}};

    private static final int PICARETA = 1, CAPITAO = 2, CHAVE = 3, ALHO = 4, LIVRO = 5, ESPADA = 6, BAU = 7, COZINHEIRO = 8,
            MOEDA = 9, BANDEJA = 10, CAIXA = 11, BAIONETA = 12, GRADE = 13, SACO = 14;
    private static final int COM_VOCE = 200, NENHUM = 255;
    private static final int LATITUDE = 45, LONGITUDE = 29;

    private static final String[] NOME = {"", "a picareta", "o capitão", "a chave", "o alho", "o livro", "a espada", "o baú",
            "o cozinheiro", "a moeda", "a bandeja", "a caixa", "a baioneta", "a grade", "a bolsa"};

    private static final String[] A_VISTA = {"", "Existe uma picareta velha aqui.", "O capitão do navio está aqui.",
            "Há uma chave brilhante próxima a você.", "Há um dente de alho próximo de você.", "Há um livro encadernado aqui.",
            "Existe uma espada afiada aqui.", "Existe um baú velho de pirata aqui.",
            "O cozinheiro do navio está aqui, cozinhando um guisado.", "Existe uma moeda espanhola aqui.",
            "Existe uma bandeja aqui completa de comida descartada.", "Próximo de você, há uma caixa pequena.",
            "Há uma baioneta aqui.", "Há uma grade de metal aqui.", "Existe uma bolsa de moedas de prata aqui."};

    private static final String[] LEVANDO = {"", "uma picareta", "", "uma chave", "um dente de alho", "um livro", "uma espada afiada",
            "", "", "uma moeda de ouro", "uma bandeja", "uma caixa", "uma baioneta", "", "uma bolsa de moedas de prata"};

    private static final String[] LUGAR = {"", "Precipício alto", "Floresta tropical", "Floresta tropical", "Caminho pequeno",
            "Floresta espessa", "Precipício próximo", "Rocha", "Em cima de uma árvore", "Floresta espessa", "Floresta espessa",
            "Enseada interior", "Prado", "Floresta espessa", "Pântano", "Areia movediça", "Caminho da praia", "Praia com areia",
            "Pântano", "Pântano", "Caverna escura", "Caverna de morcegos", "Enseada rasa", "Caverna secreta", "Timão",
            "Camarote do capitão", "Sua cabine", "Corredor", "Tombadilho de abordagem", "Tombadilho de abordagem",
            "Cabine da tripulação", "Corredor", "Tombadilho do meio", "Tombadilho do meio", "Vigia da gávea", "Vigia da gávea",
            "Refeitório", "Corredor", "Tombadilho de estibordo", "Tombadilho de estibordo", "Galera", "Corredor",
            "Biblioteca do navio", "Debaixo d'água", "Parte superior da baía", "Parte inferior da baía"};

    private static final String FLORESTA = "Esta é uma floresta espessa coberta por muitas árvores, das quais nenhuma é escalável.";
    private static final String PANTANO = "Este é um pântano muito escuro, onde as criaturas horrorosas se escondem quando não estão à caça. "
            + "Um caminho conduz para o oeste.";
    private static final String VIGIA = "Você está na vigia da gávea, um lugar para observar a terra, tempestades e outros navios.";

    private static final String[] DESCRICAO = {"",
            "Você está no topo de um precipício alto mirando as águas azuis do oceano. Um caminho conduz para baixo. A terra está úmida aqui.",
            "Você está em uma grande floresta tropical.",
            "Você está em uma grande floresta tropical.",
            "Você está em um caminho pequeno que conduz para fora de uma grande floresta tropical em direção a oeste. "
                    + "No centro do caminho há uma árvore grande.",
            FLORESTA,
            "Você está de pé abaixo de um grande precipício. Um caminho sobe para o precipício, "
                    + "enquanto um caminho leste/oeste se dirige para uma enseada e um prado.",
            "Você está perto de uma pedra grande que provavelmente está aqui há muitas centenas de anos. Um pequeno caminho conduz ao sul.",
            "Você está em uma árvore grande acima de um pequeno caminho. As muitas folhas e galhos impedem você de ir mais para cima, "
                    + "enquanto um tronco grande se dirige para baixo.",
            FLORESTA,
            FLORESTA,
            "Você está em pé na orla de uma enseada interior. As águas claras, azuis, do oceano vêm do leste, "
                    + "enquanto um cheiro estranho vem do sul. A terra é úmida aqui.",
            "Você está de pé em um grande prado onde os pássaros cantam e cervos brincam. "
                    + "Parte da grama alta e luxuriante embaixo de você está ceifada, formando um caminho para o norte, sul e oeste.",
            FLORESTA,
            PANTANO,
            "Você está em pé, ou quase em pé, em uma grande lagoa de areia movediça.",
            "Você está andando ao longo de um caminho na praia que cerca a parte sudoeste da ilha. "
                    + "Para o leste você pode ver uma praia, enquanto do oeste vem um cheiro estranho.",
            "Esta é uma praia com areia saindo da água. As palmeiras se enfileiram na orla e um caminho conduz para o oeste e para o leste. "
                    + "Outro caminho vai para o norte.",
            PANTANO,
            PANTANO,
            "Você está de pé em uma caverna escura na beirada de um pântano. Do leste se escutam barulhos rechinantes. "
                    + "Talvez haja mais alguém nesta ilha.",
            "Você está em uma caverna com muitos morcegos. O chão é úmido aqui.",
            "Você está em uma enseada rasa, tão rasa que você pode ficar em pé. Para o norte existe uma praia com areia, "
                    + "enquanto para todas as outras direções a água é profunda.",
            "Você está em uma caverna secreta embaixo de uma grade. Lá de cima você pode ouvir barulhos rechinantes.",
            "Este é o timão do navio, de onde o navio é dirigido. Um marinheiro está aqui conduzindo o navio pela água azul do oceano.",
            "Você está nos aposentos do capitão, um quarto grande com muitos equipamentos, inclusive uma bússola e relíquias velhas feitas de ouro. "
                    + "Existe aqui uma escrivaninha grande de madeira contendo informações ultrassecretas.",
            "Você está em sua cabine, um quarto pequeno com pouco mobiliário. As únicas mobílias são uma cama e um pequeno armário com só uma gaveta. "
                    + "Uma porta de madeira grande está na parede a leste.",
            "Você está na extremidade norte de um corredor conduzindo de norte para sul.",
            "Você está na seção de abordagem do tombadilho do navio. Para o norte está o timão do navio. "
                    + "Também o tombadilho central está no sul.",
            "Você está no tombadilho de abordagem do navio. Para o oeste existe outro tombadilho de abordagem e para o sul existe o tombadilho central. "
                    + "Para o leste existe um passadiço principal que conduz ao timão, "
                    + "e para o norte existe uma porta grande principal que leva aos aposentos do capitão.",
            "Você está na parte de cabine da tripulação do navio. Existem muitos beliches e ferramentas aqui que pertencem a outras pessoas, "
                    + "logo não toque nelas.",
            "Este é um corredor levando de norte para sul. Para o oeste está a cabine da tripulação, enquanto para cima está o tombadilho central.",
            "Você está no tombadilho central do navio. Um outro tombadilho central está no outro lado para o leste, "
                    + "enquanto os tombadilhos de abordagem e estibordo do navio estão do outro lado para o norte e sul. "
                    + "Existe um mastro grande aqui com uma vigia de gávea em cima dele.",
            "Você está em um dos dois tombadilhos centrais. Este tombadilho central tem uma escada principal até os tombadilhos abaixo. "
                    + "O de abordagem e o de estibordo estão do outro lado para o norte e sul, enquanto um mastro grande está acima de você. "
                    + "No topo desse mastro, existe uma vigia de gávea.",
            VIGIA,
            VIGIA,
            "Você está no refeitório do navio, onde todo dia tripulantes famintos são alimentados. "
                    + "Para o sul está a galera e para o leste está um corredor.",
            "Você está em um corredor que conduz do norte para sul. Para o oeste está o refeitório do navio.",
            "Você está no tombadilho de estibordo do navio. Para o leste está outro tombadilho de estibordo, "
                    + "enquanto para o norte está um tombadilho central. Para o sul está a biblioteca do navio.",
            "Este é o tombadilho de estibordo do navio. Existe uma escada aqui, conduzindo até um corredor, "
                    + "e um tombadilho para o norte e para o oeste.",
            "Esta é a galera do navio, onde a comida é preparada. Um fogão grande se apoia contra a parede sul, com muitos ingredientes "
                    + "aguardando ser colocados no guisado que o cozinheiro está fazendo.",
            "Você está na extremidade sul de um corredor que se dirige de norte para sul.",
            "Você está na biblioteca do navio, com muitos livros enfileirados na parede. Um catálogo de cartões está aqui, "
                    + "e uma nota de referência está alfinetada em cima do catálogo.",
            "Você está debaixo da água.",
            "Você está nadando sobre a água em uma enseada interior. Para o leste está a orla da enseada.",
            "Você está na parte inferior de uma enseada. A areia aqui é firme, deste modo você não afunda."};

    private final int[] onde = new int[15];
    private int ro = 26, bonus, mv;
    private boolean partiu, coordenadas, capitaoVisto, ancorou, pisouNaIlha, achouGrutaSecreta, gaveta, caixaAberta, portaAberta;
    private boolean pontosPicareta, pontosBaioneta, pontosMoeda, comprouAlho, gradeAberta, bauAberto, resumido;
    private int longitudeDita;
    private boolean descrever = true;
    private String pergunta = "";

    Pirata() {
        java.util.Arrays.fill(onde, NENHUM);
        onde[PICARETA] = 35;
        onde[CAPITAO] = 25;
        onde[CHAVE] = 8;
        onde[ALHO] = 40;
        onde[BAU] = 23;
        onde[COZINHEIRO] = 40;
        onde[BANDEJA] = 36;
        onde[CAIXA] = 45;
    }

    @Override public String id() {
        return "pirata";
    }

    @Override public String titulo() {
        return "Ilha do Pirata";
    }

    @Override public int maximo() {
        return 200;
    }

    @Override public int pontos() {
        return bonus;
    }

    @Override public boolean temDiagonais() {
        return false;
    }

    @Override public String lugar() {
        return jogando ? LUGAR[ro] : "Fim da partida";
    }

    @Override public int salaIgual() {
        return ro == 2 || ro == 3 || ro == 5 || ro == 9 || ro == 10 || ro == 13 || ro == 14 || ro == 18 || ro == 19 ? ro : 0;
    }

    @Override public String ambiente() {
        if (!jogando) return "silencio";
        if (ro == 21) return "morcegos";
        if (ro == 20 || ro == 23) return "caverna";
        if (ro == 43 || ro == 45) return "submerso";
        if (ro == 11 || ro == 16 || ro == 17 || ro == 22 || ro == 44 || ro == 1) return "mar";
        if (ro == 14 || ro == 15 || ro == 18 || ro == 19) return "pantano";
        if (ro < 24) return "floresta";
        return "navio";
    }

    private boolean tem(int o) {
        return onde[o] == COM_VOCE;
    }

    private boolean aqui(int o) {
        return onde[o] == ro;
    }

    // ---------------------------------------------------------------- laço

    @Override protected void comeca() {
        diz("Em seu sono, você sonha com piratas de muita coragem que velejam através dos mares, achando tesouros secretos escondidos em ilhas perigosas. "
                + "Você sonha com aventuras e lutas até a morte entre piratas, envolvendo estátuas de ouro e baús com moedas de ouro muito antigas.");
        diz("Você sonha, sonha até o balanço do mar acordar você a bordo do navio \"O Ninho da Águia\", um navio pirata!");
        som("navio");
        som("mar");
        turno();
    }

    @Override protected void executa(String texto) {
        if (espera == Espera.NUMERO) {
            longitude(texto);
            if (espera == Espera.COMANDO) turno();
            return;
        }
        if (espera == Espera.TEXTO) {
            String q = pergunta;
            espera = Espera.COMANDO;
            pergunta = "";
            String com = objeto(simples(texto).split(" "), 0);
            switch (q) {
                case "cavar": cavar(com); break;
                case "bater": bater(com); break;
                case "grade": destrancaGrade(com); break;
                case "bau": destrancaBau(com); break;
                case "comprar": paga(com); break;
                default:
            }
        } else if (espera == Espera.SIM_NAO) {
            int r = simNao(texto);
            if (r < 0) {
                diz("Responda sim ou não.");
                return;
            }
            espera = Espera.COMANDO;
            if (r == 1) {
                acaba();
                return;
            }
            diz("Ok.");
        } else {
            if (simples(texto).isEmpty()) {
                diz("O quê?");
                return;
            }
            entende(simples(texto).split(" "));
        }
        if (jogando && espera == Espera.COMANDO) turno();
    }

    private void turno() {
        if (descrever) {
            descrever = false;
            descreve();
            if (!jogando || espera != Espera.COMANDO) return;
        }
        if (!partiu || mv >= 10) return;
        mv++;
        if (mv < 10) return;
        diz("O capitão caminha até você.");
        som("passos");
        if (!coordenadas) {
            diz("\"Que idiotice! Nós temos velejado por dias e até agora não achamos a Ilha do Pirata. "
                    + "Eu não devia ter confiado em você, mesmo sendo da minha família.\"");
            diz("O capitão então retira seu alfanje e decapita você.");
            morre();
            return;
        }
        diz("Parabéns! Nós chegamos à praia da antiga Ilha do Pirata. Agora desembarque pelo tombadilho de estibordo a leste.");
        diz("O capitão então dá a você uma bolsa de prata. \"Gaste isto com juízo. É seu pagamento SE você não voltar.\"");
        som("ancora");
        som("moeda");
        ancorou = true;
        onde[SACO] = COM_VOCE;
    }

    private void morre() {
        som("morte");
        acaba();
    }

    private void acaba() {
        if (!jogando) return;
        placar();
        if (bonus >= 150) som("vitoria");
        jogando = false;
    }

    private void placar() {
        diz("Do máximo de 200 pontos, você conseguiu " + bonus + (bonus == 1 ? " ponto." : " pontos."));
        diz("Isso dá a você a qualificação de " + (bonus == 0 ? "Clandestinidade no Navio" : bonus < 50 ? "Ajudante de Tombadilho"
                : bonus < 100 ? "Gente do Mar" : bonus < 150 ? "Pirata de Respeito" : "Comandante do Mar") + ".");
    }

    private void vai(int lugar) {
        ro = lugar;
        descrever = true;
        mudou = true;
    }

    private void descreve() {
        if (resumido) diz(LUGAR[ro] + ".");
        else diz(DESCRICAO[ro]);
        switch (ro) {
            case 15:
                diz("Você está lentamente... lentamente... lentamente... afundando.");
                diz("Você morreu. Que azar.");
                som("areia");
                morre();
                return;
            case 43:
                diz("Você está afundando na areia macia...");
                diz("Você morreu. Que azar.");
                som("agua");
                morre();
                return;
            case 21:
                som("morcegos");
                if (tem(ALHO)) {
                    diz("Os morcegos, sentindo o odor do seu alho, ficam longe lá atrás.");
                    break;
                }
                diz("Os morcegos veem você e atacam. Você recebe muitas mordidas de morcego e lentamente... lentamente... lentamente morre.");
                diz("Você morreu. Que azar.");
                morre();
                return;
            case 22:
                pisouNaIlha = true;
                break;
            case 25:
                diz("O capitão olha para você, então diz: \"Bem, qual é a longitude da Ilha do Pirata?\"");
                espera = Espera.NUMERO;
                pergunta = "longitude";
                return;
            case 39:
                if (pisouNaIlha) {
                    voltaAoNavio();
                    return;
                }
                break;
            default:
        }
        for (int i = 1; i < onde.length; i++) if (aqui(i)) diz(A_VISTA[i]);
    }

    private void voltaAoNavio() {
        diz("Quando você volta para bordo do navio, o capitão saúda você: \"Que bom ter você a bordo de novo!\"");
        if (tem(MOEDA)) {
            diz("\"Parabéns, você achou a moeda. Agora todos nós vamos ficar ricos!\"");
            bonus += 55;
            som("tesouro");
            acaba();
        } else {
            diz("\"O quê? Você não achou a moeda! Eu matarei você por isto!\"");
            diz("O capitão então tira sua espada e mata você!");
            morre();
        }
    }

    private void longitude(String texto) {
        String n = texto.replaceAll("[^0-9]+", " ").trim();
        if (n.isEmpty()) n = porExtenso(texto);
        if (n.isEmpty() || n.contains(" ") || n.length() > 6) {
            diz("Diga só um número, em graus.");
            return;
        }
        int v = Integer.parseInt(n);
        if (pergunta.equals("longitude")) {
            longitudeDita = v;
            pergunta = "latitude";
            diz("Ok, agora qual é a latitude?");
            return;
        }
        pergunta = "";
        espera = Espera.COMANDO;
        diz("\"É melhor estar certo, ou você vai lamentar ter acordado esta manhã! Agora vá embora.\"");
        partiu = true;
        coordenadas = longitudeDita == LONGITUDE && v == LATITUDE;
        som("porta_fecha");
        vai(29);
    }

    /** "vinte e nove" vira "29"; o que não for número vira vazio. */
    private static String porExtenso(String texto) {
        String[] menores = {"zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze", "treze",
                "quatorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove"};
        String[] dezenas = {"", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa"};
        int v = 0;
        boolean achou = false;
        for (String w : simples(texto).split(" ")) {
            for (int i = 0; i < menores.length; i++) {
                if (w.equals(menores[i])) {
                    v += i;
                    achou = true;
                }
            }
            for (int i = 2; i < dezenas.length; i++) {
                if (w.equals(dezenas[i])) {
                    v += i * 10;
                    achou = true;
                }
            }
        }
        return achou ? Integer.toString(v) : "";
    }

    // ---------------------------------------------------------------- comandos

    private static boolean um(String p, String... opcoes) {
        for (String o : opcoes) if (p.equals(o)) return true;
        return false;
    }

    private static boolean ligacao(String p) {
        return um(p, "para", "pra", "com", "ate", "uma", "um", "no", "na", "do", "da", "de", "o", "a", "os", "as", "em", "ao", "por", "sobre", "pelo", "pela", "meu", "minha");
    }

    /** O nome do objeto a partir de uma posição da frase, sem artigos e com sinônimos resolvidos. */
    private static String objeto(String[] p, int de) {
        StringBuilder resto = new StringBuilder();
        for (int i = de; i < p.length; i++) if (!ligacao(p[i])) resto.append(resto.length() == 0 ? "" : " ").append(p[i]);
        String r = resto.toString();
        if (r.contains("prata") || r.startsWith("bolsa") || r.startsWith("saco") || r.equals("dinheiro")) return "saco";
        String w = r.split(" ")[0];
        if (w.equals("dente") && r.contains("alho")) return "alho";
        if (w.equals("moedas")) return "moeda";
        if (w.equals("armario")) return "gaveta";
        return w;
    }

    private static int numero(String obj) {
        for (int i = 1; i < NOME.length; i++) if (simples(NOME[i]).substring(2).equals(obj)) return i;
        return obj.equals("saco") ? SACO : 0;
    }

    /** Coluna do mapa para uma palavra de direção, ou -1. */
    private static int direcao(String w) {
        switch (w) {
            case "n": case "norte": return 0;
            case "s": case "sul": return 1;
            case "e": case "l": case "leste": case "este": return 2;
            case "w": case "o": case "oeste": return 3;
            case "u": case "c": case "cima": case "acima": case "subir": case "suba": return 4;
            case "d": case "b": case "baixo": case "abaixo": case "descer": case "desca": return 5;
            default: return -1;
        }
    }

    private void entende(String[] p) {
        String v = p[0], c = objeto(p, 1);
        if (p.length == 1 && direcao(v) >= 0) {
            anda(direcao(v));
            return;
        }
        switch (v) {
            case "ajuda": case "ajudar": case "socorro": case "help": case "?": ajuda(); return;
            case "voltar": diz("Se você não sabe onde está, eu também não sei."); return;
            case "procurar": case "pesquisar": case "consultar": procura(p); return;
            case "inventario": case "i": inventario(); return;
            case "pontos": case "pontuacao": placar(); return;
            case "cavar": case "escavar":
                cavarCom(c);
                return;
            case "bater": pergunteOu(c, "bater", "Onde você quer bater?"); return;
            case "abandonar": case "fim": case "desistir":
                diz("Você realmente quer abandonar agora?");
                espera = Espera.SIM_NAO;
                return;
            case "olhar": case "ver": case "descrever": case "examinar": olha(c); return;
            case "nadar": case "mergulhar": nada(); return;
            case "subir": case "trepar": case "escalar": case "cima": case "c": sobe(c); return;
            case "descer": case "baixo": case "b": desce(c); return;
            case "ir": case "vai": case "va": case "mover": case "andar": case "caminhar": case "seguir": case "entrar": case "sair": vaiPara(v, p); return;
            case "pegar": case "tomar": case "apanhar": case "agarrar": case "levar": pega(c); return;
            case "deixar": case "largar": case "soltar": case "botar": larga(c); return;
            case "abrir": abre(c); return;
            case "config": case "configuracao": case "configurar": config(p); return;
            case "resumido": case "resumo": resumido = true; diz("Descrições resumidas."); return;
            case "detalhado": resumido = false; diz("Descrições detalhadas."); return;
            case "destrancar": case "rebentar": case "arrombar": destranca(p); return;
            case "comprar": compra(p); return;
            case "pagar":
                if (ro == 40 && !comprouAlho) compra(c.isEmpty() ? new String[]{"comprar", "alho"} : new String[]{"comprar", "alho", "com", c});
                else diz("Não há nada para pagar aqui.");
                return;
            case "ler": le(c); return;
            case "salvar": case "suspender":
                diz("Use o botão Salvar para guardar este ponto. O jogo também se guarda sozinho a cada comando.");
                return;
            default:
                diz("Eu não conheço esta palavra.");
        }
    }

    private void pergunteOu(String c, String qual, String texto) {
        if (c.isEmpty()) {
            diz(texto);
            pergunta = qual;
            espera = Espera.TEXTO;
        } else if (qual.equals("bater")) {
            bater(c);
        } else {
            cavar(c);
        }
    }

    private void cavarCom(String c) {
        // "cavar chão" é o mesmo que "cavar"
        pergunteOu(um(c, "chao", "terra", "buraco", "aqui", "areia") ? "" : c, "cavar", "Com o que vai cavar?");
    }

    private void vaiPara(String v, String[] p) {
        for (int i = 1; i < p.length; i++) {
            if (direcao(p[i]) < 0 || p[i].equals("o") && i + 1 < p.length) continue;
            anda(direcao(p[i]));
            return;
        }
        if (v.equals("entrar") || v.equals("sair")) diz("Diga a direção: norte, sul, leste, oeste, cima ou baixo.");
        else diz(p.length == 1 ? "Para onde? Diga uma direção." : "Impossível ir nesta direção.");
    }

    private void anda(int d) {
        if (d == 2 && ro == 26 && !portaAberta || d == 0 && ro == 29) {
            diz("A porta está fechada.");
            som("batida_seca");
            return;
        }
        int para = MAPA[ro][d];
        if (ro == 26 && d == 2) para = 27;
        if (ro == 27 && d == 3) para = 26;
        if (ro == 21 && d == 5 && gradeAberta) para = 23;
        if (ro == 39 && d == 1) {
            if (!ancorou) {
                diz("Não acredito que você queira pular na água.");
                return;
            }
            para = 22;
            som("agua");
        }
        if (para == 0) {
            diz("Impossível ir nesta direção.");
            som("batida_seca");
            return;
        }
        som("passos");
        vai(para);
        if (ro == 22 && !pisouNaIlha) bonus += 20;
        if (ro == 23 && !achouGrutaSecreta) {
            bonus += 15;
            achouGrutaSecreta = true;
        }
    }

    private void sobe(String c) {
        if (c.isEmpty() || direcao(c) == 4) {
            anda(4);
        } else if (c.equals("mastro")) {
            if (ro != 32 && ro != 33) {
                diz("Eu não posso ver nenhum mastro aqui.");
                return;
            }
            diz("Você sobe o mastro... Logo você está na vigia da gávea.");
            som("navio");
            vai(ro + 2);
        } else if (c.equals("escada")) {
            if (ro == 31 || ro == 37) anda(4);
            else if (ro == 33 || ro == 39) diz("Se você quer descer a escada, então diga.");
            else diz("Eu não vejo nenhuma escada aqui.");
        } else if (c.equals("arvore") && ro == 4) {
            anda(4);
        } else {
            diz("Você não pode subir nisto!");
        }
    }

    private void desce(String c) {
        boolean serve = c.isEmpty() || direcao(c) == 5 || c.equals("mastro") && (ro == 34 || ro == 35)
                || c.equals("escada") && (ro == 33 || ro == 39) || c.equals("arvore") && ro == 8 || c.equals("grade") && ro == 21;
        if (serve) anda(5);
        else diz("Você não pode descer por isto!");
    }

    private void nada() {
        if (ro == 44 || ro == 45) {
            diz("Você nada ao redor por algum tempo e acaba voltando para onde você está agora.");
            som("agua");
        } else if (ro == 22) {
            diz("A água é muito rasa para nadar aqui.");
        } else if (ro == 11) {
            diz("Você nada para fora na baía...");
            som("agua");
            vai(44);
        } else {
            diz("Você não pode nadar aqui!");
        }
    }

    private void olha(String c) {
        int o = numero(c);
        if (o > 0 && tem(o)) {
            diz("Você está levando isto.");
        } else {
            boolean r = resumido;
            resumido = false;
            descreve();
            resumido = r;
        }
    }

    private void inventario() {
        diz("É isto que você está levando:");
        boolean algo = false;
        for (int i = 1; i < onde.length; i++) {
            if (!tem(i)) continue;
            diz(maiuscula(LEVANDO[i]) + ".");
            algo = true;
        }
        if (!algo) diz("Nada.");
    }

    private void cavar(String com) {
        if (!com.equals("picareta")) {
            diz("Você não pode usar isso para cavar.");
        } else if (!tem(PICARETA)) {
            diz("Você não possui uma picareta.");
        } else if (ro == 1) {
            som("cavar");
            diz("Você cava no chão... Você bate em algo! É um caixão!");
            diz("Quando você abre o caixão, um esqueleto salta para fora, com uma faca estendida, apunhalando você! O caixão era uma armadilha!");
            som("faca");
            morre();
        } else if (ro == 11) {
            som("cavar");
            diz("Você cava, mas não acha nada.");
        } else if (ro == 21) {
            som("cavar");
            if (onde[GRADE] == 21) {
                diz("Você já achou a grade aqui.");
                return;
            }
            diz("Ao cavar na terra úmida você acidentalmente encontra uma grade no chão!");
            som("ferro");
            onde[GRADE] = 21;
        } else if (ro > 23 && ro < 43) {
            diz("Se você cavar no navio, pode causar um vazamento.");
        } else {
            diz("O chão é muito duro aqui.");
        }
    }

    private void bater(String em) {
        if (!em.equals("porta")) {
            diz("Que atitude estranha!");
        } else if (ro != 26 && ro != 27 && ro != 29) {
            diz("Eu não vejo nenhuma porta aqui.");
        } else {
            som("batida");
            if (ro != 29) {
                diz("Nada acontece.");
            } else if (capitaoVisto) {
                diz("Não há resposta.");
            } else {
                diz("Você bate na porta e espera. Logo o capitão abre e permite que você entre.");
                som("porta_abre");
                capitaoVisto = true;
                vai(25);
            }
        }
    }

    private void pega(String c) {
        if (c.isEmpty()) {
            diz("Pegar o quê?");
            return;
        }
        int o = numero(c);
        if (o == BAU && ro == 23) {
            diz("O baú é muito grande e pesado para você levar.");
            return;
        }
        if (o == CAPITAO && ro == 25) {
            diz("O capitão se esquiva quando você tenta erguê-lo. \"Eh, que tara é essa?\"");
            return;
        }
        if (o == COZINHEIRO && ro == 40) {
            diz("O cozinheiro segura sua mão. \"Não agora, alguém poderia nos ver.\"");
            return;
        }
        if (c.equals("guisado") && ro == 40) {
            diz("O cozinheiro segura sua mão. \"Espere o guisado ficar pronto.\"");
            return;
        }
        if (o == ALHO && ro == 40 && aqui(ALHO) && !coordenadas && !comprouAlho) {
            diz("\"Ninguém vai estragar o meu guisado.\"");
            diz("O cozinheiro puxa uma faca e corta sua garganta. Ao morrer, você ouve o murmúrio do cozinheiro: \"Isso vai servir de lição para sempre.\"");
            som("faca");
            morre();
            return;
        }
        if (o == GRADE && aqui(GRADE)) {
            diz("A grade está bem presa.");
            return;
        }
        if (o > 0 && tem(o)) {
            diz("Você já está levando isto.");
            return;
        }
        int levando = 0;
        for (int x : onde) if (x == COM_VOCE) levando++;
        if (levando > 6) {
            diz("Você não pode levar nada mais.");
            return;
        }
        if (o == 0 || !aqui(o)) {
            diz("Não há nada assim por aqui.");
            return;
        }
        onde[o] = COM_VOCE;
        som(o == CHAVE ? "chave" : o == MOEDA || o == SACO ? "moeda" : "pegar");
        diz("Ok.");
        if (o == PICARETA && !pontosPicareta) {
            bonus += 15;
            pontosPicareta = true;
        }
        if (o == BAIONETA && !pontosBaioneta) {
            bonus += 35;
            pontosBaioneta = true;
        }
        if (o == MOEDA && !pontosMoeda) {
            bonus += 60;
            pontosMoeda = true;
            som("tesouro");
        }
    }

    private void larga(String c) {
        if (c.isEmpty()) {
            diz("Soltar o quê?");
            return;
        }
        int o = numero(c);
        if (o == 0 || !tem(o)) {
            diz("Você não tem isto!");
            return;
        }
        onde[o] = ro;
        som("largar");
        diz("Ok.");
    }

    private void abre(String c) {
        switch (c) {
            case "":
                diz("Abrir o quê?");
                return;
            case "gaveta":
                if (ro != 26) {
                    diz("Eu não vejo nenhuma gaveta aqui.");
                } else if (gaveta) {
                    diz("A gaveta já está aberta.");
                } else {
                    diz("A gaveta está agora aberta. Dentro dela você vê seu livro de pirata e sua espada.");
                    som("gaveta");
                    onde[LIVRO] = ro;
                    onde[ESPADA] = ro;
                    gaveta = true;
                }
                return;
            case "caixa":
                if (!tem(CAIXA)) {
                    diz("Você nem mesmo tem uma caixa.");
                } else if (caixaAberta) {
                    diz("A caixa já está aberta.");
                } else {
                    diz("Ok, a caixa está agora aberta. Você acha uma baioneta dentro.");
                    som("gaveta");
                    onde[BAIONETA] = ro;
                    caixaAberta = true;
                }
                return;
            case "bau":
                if (ro != 23) diz("Eu não vejo o baú aqui.");
                else diz(bauAberto ? "O baú já está aberto." : "Você deve destrancar o baú.");
                return;
            case "grade":
                if (!aqui(GRADE)) diz("Eu não vejo nenhuma grade aqui.");
                else diz(gradeAberta ? "A grade já está aberta." : "Você deve destrancar a grade.");
                return;
            case "porta":
                if (ro == 29) {
                    diz("A porta está trancada.");
                    som("batida_seca");
                } else if (ro != 26 && ro != 27) {
                    diz("Não existe nenhuma porta aqui.");
                } else if (portaAberta) {
                    diz("A porta já está aberta.");
                } else {
                    diz("A porta se abre mostrando uma passagem para o leste.");
                    som("porta_abre");
                    portaAberta = true;
                }
                return;
            default:
                diz("Não tem nada assim por aqui.");
        }
    }

    private void config(String[] p) {
        String o = p.length > 1 ? p[p.length - 1] : "";
        if (o.isEmpty()) {
            diz("Você não informou a opção de config a ativar ou desativar.");
            return;
        }
        // simples() troca o sinal de menos por espaço, então só sobra o de mais
        boolean liga = o.startsWith("+");
        if (!o.replace("+", "").equals("entrour")) {
            diz("Eu não conheço esta opção.");
        } else if (resumido == liga) {
            diz(liga ? "Este config já está ativado." : "Este config já está desativado.");
        } else {
            resumido = liga;
            diz(liga ? "Descrições resumidas." : "Descrições detalhadas.");
        }
    }

    private void destranca(String[] p) {
        String c = objeto(p, 1);
        if (c.isEmpty()) {
            diz("Destrancar o quê?");
            return;
        }
        if (um(c, "porta", "caixa")) {
            diz("Você não precisa destrancar isto!");
            return;
        }
        if (!um(c, "bau", "grade")) {
            diz("Eu não vou destrancar nada assim aqui.");
            return;
        }
        if (c.equals("bau") && ro != 23 || c.equals("grade") && !aqui(GRADE)) {
            diz(c.equals("bau") ? "Eu não vejo o baú aqui." : "Eu não vejo nenhuma grade aqui.");
            return;
        }
        String com = depoisDeCom(p);
        if (com.isEmpty()) {
            diz("Com o quê?");
            pergunta = c;
            espera = Espera.TEXTO;
        } else if (c.equals("bau")) {
            destrancaBau(com);
        } else {
            destrancaGrade(com);
        }
    }

    private static String depoisDeCom(String[] p) {
        for (int i = 1; i < p.length - 1; i++) if (p[i].equals("com")) return objeto(p, i + 1);
        return "";
    }

    private boolean naoTemFerramenta(String com) {
        int o = numero(com);
        if (o == 0 || tem(o)) return false;
        diz("Você não tem isto!");
        return true;
    }

    private void destrancaGrade(String com) {
        if (naoTemFerramenta(com)) return;
        if (com.equals("chave")) {
            diz("A chave não se encaixa na grade.");
        } else if (!com.equals("picareta")) {
            diz("Você não conseguirá destrancar a grade com isso! Está muito enferrujada.");
        } else if (gradeAberta) {
            diz("A grade já está destrancada!");
        } else {
            diz("A grade está agora destrancada e aberta! A grade revela uma passagem descendente.");
            som("ferro");
            gradeAberta = true;
        }
    }

    private void destrancaBau(String com) {
        if (naoTemFerramenta(com)) return;
        if (com.equals("picareta") || com.equals("baioneta")) {
            diz("A " + com + " não entra na fechadura do baú.");
        } else if (!com.equals("chave")) {
            diz("Você não pode usar isso para destrancar o baú!");
        } else if (bauAberto) {
            diz("O baú já está destrancado!");
        } else {
            diz("O baú está agora destrancado e aberto! O baú revela uma enorme moeda de ouro espanhola!");
            som("chave");
            som("bau");
            bauAberto = true;
            onde[MOEDA] = 23;
        }
    }

    private void compra(String[] p) {
        int fim = java.util.Arrays.asList(p).indexOf("com");
        String c = objeto(fim > 0 ? java.util.Arrays.copyOf(p, fim) : p, 1);
        if (c.isEmpty()) {
            diz("Comprar o quê?");
        } else if (!c.equals("alho")) {
            diz("O que você quer realmente não pode ser comprado!");
        } else if (comprouAlho) {
            diz("Mas você já comprou alho!");
        } else if (ro != 40 || tem(ALHO)) {
            diz(tem(ALHO) ? "Você já está levando o alho." : "Eu não vejo nenhum alho à venda aqui.");
        } else {
            String com = depoisDeCom(p);
            if (com.isEmpty()) {
                diz("Com o que vai pagar?");
                pergunta = "comprar";
                espera = Espera.TEXTO;
            } else {
                paga(com);
            }
        }
    }

    private void paga(String com) {
        if (!com.equals("saco")) {
            diz("\"Que bobagem! Pensou que eu iria aceitar menos que prata por meu alho? Por isso vou cortar sua cabeça!\"");
            som("faca");
            morre();
        } else if (!tem(SACO)) {
            diz("\"Você quis me enganar, você não tem bolsa de prata nenhuma!\"");
            diz("O cozinheiro pega uma faca e corta sua garganta. No fim de sua vida você escuta uma voz distante dizer: "
                    + "\"Isso ensinará você a nunca enganar cozinheiros.\"");
            som("faca");
            morre();
        } else {
            diz("O cozinheiro considera cuidadosamente e então diz: \"Bem, acho que é um bom negócio.\"");
            diz("Então o cozinheiro entrega a você o dente de alho e pega sua bolsa de prata.");
            som("moeda");
            onde[ALHO] = COM_VOCE;
            onde[SACO] = NENHUM;
            comprouAlho = true;
        }
    }

    private void le(String c) {
        if (um(c, "nota", "catalogo", "referencia", "cartao", "cartoes")) {
            if (ro != 42) {
                diz("Você não acha nenhuma nota aqui.");
                return;
            }
            som("papel");
            diz("Para achar um livro entre os muitos livros de nossa maravilhosa biblioteca, basta procurar pelo assunto e então vai achar o livro.");
            diz("Eu espero que os livros entretenham você e alarguem seus horizontes. E não deixe de pô-los de volta na estante, ou então!");
            diz("Jonny, o Capitão.");
            return;
        }
        if (!c.isEmpty() && !c.equals("livro")) {
            diz("Você não pode ler isto!");
            return;
        }
        if (!tem(LIVRO)) {
            diz("Você não está levando nenhum livro!");
            return;
        }
        som("papel");
        diz("Este é o livro sobre piratas de Julius o Pirata. Inclui muitas informações sobre outros piratas, navios e tesouros.");
        diz("Você folheia rapidamente o livro até achar um longo trecho sobre uma moeda espanhola antiga, no valor de milhares de dólares "
                + "e localizada em uma ilha perto daqui. A latitude é 45 graus e a longitude é 24 graus.");
        diz("Você nota que na parte inferior da última página existe algo mais escrito: "
                + "\"Para outras referências sobre Julius o Pirata, procure por Julius no catálogo de cartões que se encontra na biblioteca do navio.\"");
    }

    private void procura(String[] p) {
        if (ro != 42) {
            diz("Você não pode achar mais informações sobre isto aqui. Tente a biblioteca do navio, está aberta 24 horas por dia!");
            return;
        }
        String tudo = " " + String.join(" ", p) + " ";
        som("papel");
        if (tudo.contains(" julius ") || tudo.contains(" julio ")) {
            diz("Você examina o catálogo de cartões, acha um livro sobre Julius o Pirata, vai pegá-lo nas prateleiras e encontra este trecho:");
            diz("Julius o Pirata era um grande pirata, conhecido por suas aventuras ousadas, e que conquistou tesouros raros e valiosos. "
                    + "Seu tesouro escondido mais famoso foi uma moeda de ouro espanhola, uma moeda original, já que só havia sido cunhada uma, em 1635.");
            diz("Julius morreu antes de poder recuperar a moeda, mas registrou os graus da ilha em que a moeda famosa deveria estar em seu livro de pirata, "
                    + "herdado por várias gerações de descendentes. O último herdeiro conhecido do livro foi Humphry Goodfellow, "
                    + "que morreu em um incêndio em sua casa. O paradeiro do livro é desconhecido.");
            diz("Você lê até achar o último parágrafo, e a seguinte observação causa um choque:");
            diz("Julius o Pirata era um grande pirata, mas tinha um problema com seu olho esquerdo, que o fez pôr as marcas 5 graus para oeste "
                    + "nos originais dos mapas de longitude e latitude.");
        } else if (tudo.contains(" ilha ")) {
            diz("A Ilha do Pirata é uma das ilhas mais assustadoras de todo o oceano. O nome da ilha dava frio na espinha de muitos jovens marinheiros. "
                    + "Os capitães mais valentes ficaram longe da ilha só para ficar fora dos horrores que a superstição propala.");
            diz("As lendas também dizem que uma moeda de ouro espanhola valiosíssima está na Ilha do Pirata, "
                    + "mas até hoje ninguém sequer tentou achar a moeda. Entretanto, não existem registros de todas as viagens!");
        } else if (tudo.contains(" david ")) {
            diz("David Meny é um dos maiores piratas dos sete mares! Ele fugiu de uma cela de prisão e achou a Moeda de Prata Espanhola, "
                    + "a segunda em valor, perdendo só para a moeda de ouro famosa feita pelos espanhóis. "
                    + "Ele continua a vagar mundo afora à procura de aventura e intrigas.");
        } else if (tudo.contains(" antonio ")) {
            diz("Antonio Borges era o imediato de Julius o Pirata. Ele era a única pessoa a bordo que sabia escrever. "
                    + "Todos os registros tinham sido feitos por ele, inclusive a localização de todos os tesouros. "
                    + "Ele foi morto por Julius devido a uma intriga da tripulação.");
        } else {
            diz("Bem... Esta informação não está registrada aqui. Talvez você deva procurar outras palavras-chave, por exemplo: procurar David.");
        }
    }

    private void ajuda() {
        diz("Muito bem, jovem pirata! Bons ventos tragam você! Foi seu grande avô, realmente grande, quem deu nome a você, em homenagem ao velho Moby Dick. Bem, vamos aos negócios.");
        diz("Você deve achar a localização, longitude e latitude, da amedrontadora Ilha do Pirata, explorá-la e trazer de volta "
                + "a famosa moeda espanhola que supostamente está lá.");
        diz("Não tente enganar ninguém da minha tripulação, ou então! Não tente especialmente me enganar! "
                + "É melhor você achar a moeda antes de voltar ao meu navio, ou então este alfanje será seu último desejo!");
        diz("Você começa no meu navio, \"O Ninho da Águia\", e tem que primeiro localizar a longitude e a latitude da ilha, "
                + "usando informações que deve buscar em algum lugar no meu navio. "
                + "Quando você alcançar a ilha, se você conseguir, vai explorá-la até achar a moeda e então trazê-la para meu navio. Tenha um bom dia!");
        diz("Comandos importantes. Para andar, use norte, sul, leste e oeste, ou só a primeira letra. Para subir e descer, use cima e baixo. "
                + "Olhar, para conhecer o lugar. Pegar e deixar, com o nome do objeto. Nadar. Abrir. Destrancar. Bater. Comprar. "
                + "Ler. Procurar. Inventário, para saber o que você está levando. Pontos, para saber como está indo.");
        diz("Para receber descrições curtas dos lugares, diga resumido. Para voltar às completas, diga detalhado.");
    }

    // ---------------------------------------------------------------- o que a tela precisa saber

    @Override public List<Acao> acoes() {
        List<Acao> r = new ArrayList<>();
        if (!jogando || espera != Espera.COMANDO) return r;
        if (ro == 26 && !gaveta) r.add(new Acao("abrir a gaveta", "abrir gaveta"));
        if (ro == 26 && !portaAberta || ro == 29) r.add(new Acao("abrir a porta", "abrir porta"));
        if (ro == 26 || ro == 29) r.add(new Acao("bater na porta", "bater na porta"));
        if (ro == 32 || ro == 33) r.add(new Acao("subir no mastro", "subir no mastro"));
        if (ro == 42) r.add(new Acao("ler a nota", "ler nota"));
        if (ro == 11 || ro == 22 || ro == 44 || ro == 45) r.add(new Acao("nadar", "nadar"));
        for (int i = 1; i < onde.length; i++) {
            if (!aqui(i)) continue;
            if (i == BAU || i == GRADE) {
                r.add(new Acao("abrir " + NOME[i], "abrir " + NOME[i].substring(2)));
                r.add(new Acao("destrancar " + NOME[i], "destrancar " + NOME[i].substring(2)));
            }
            r.add(new Acao("pegar " + NOME[i], "pegar " + NOME[i].substring(2)));
        }
        if (tem(LIVRO)) r.add(new Acao("ler o livro", "ler livro"));
        if (tem(CAIXA) && !caixaAberta) r.add(new Acao("abrir a caixa", "abrir caixa"));
        if (tem(PICARETA)) r.add(new Acao("cavar com a picareta", "cavar com picareta"));
        for (int i = 1; i < onde.length; i++) if (tem(i)) r.add(new Acao("largar " + NOME[i], "largar " + NOME[i].substring(2)));
        return r;
    }

    @Override protected void troca(Cofre c) {
        c.v("onde", onde);
        ro = c.i("lugar", ro);
        bonus = c.i("pontos", bonus);
        mv = c.i("mv", mv);
        longitudeDita = c.i("longitude", longitudeDita);
        pergunta = c.s("pergunta", pergunta);
        boolean[] b = {partiu, coordenadas, capitaoVisto, ancorou, pisouNaIlha, achouGrutaSecreta, gaveta, caixaAberta, portaAberta,
                pontosPicareta, pontosBaioneta, pontosMoeda, comprouAlho, gradeAberta, bauAberto, resumido, descrever};
        c.v("marcas", b);
        int k = 0;
        partiu = b[k++]; coordenadas = b[k++]; capitaoVisto = b[k++]; ancorou = b[k++]; pisouNaIlha = b[k++]; achouGrutaSecreta = b[k++];
        gaveta = b[k++]; caixaAberta = b[k++]; portaAberta = b[k++]; pontosPicareta = b[k++]; pontosBaioneta = b[k++]; pontosMoeda = b[k++];
        comprouAlho = b[k++]; gradeAberta = b[k++]; bauAberto = b[k++]; resumido = b[k++]; descrever = b[k];
        if (ro < 1 || ro > 45) throw new IllegalArgumentException("Lugar errado no jogo salvo.");
    }
}
