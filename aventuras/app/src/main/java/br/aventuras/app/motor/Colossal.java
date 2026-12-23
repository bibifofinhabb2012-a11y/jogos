package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/**
 * Caverna Colossal: porte do Pascal de Antonio Borges (DOSVOX, 2001), que vem de Crowther, Woods, Jaeger e Pohl.
 * As diferenças em relação ao Pascal estão no ANOTACOES.md, seção "Colossal: defeitos corrigidos".
 */
final class Colossal extends Jogo {
    private static final int LUGARES = 140, OBJETOS = 100, ANOES = 7;

    private static final int KEYS = 1, LAMP = 2, GRATE = 3, CAGE = 4, ROD = 5, ROD2 = 6, STEPS = 7, BIRD = 8, DOOR = 9,
            PILLOW = 10, SNAKE = 11, FISSURE = 12, TABLET = 13, CLAM = 14, OYSTER = 15, MAGAZINE = 16, DWARF = 17,
            KNIFE = 18, FOOD = 19, BOTTLE = 20, WATER = 21, OIL = 22, MIRROR = 23, PLANT = 24, PLANT2 = 25, AXE = 28,
            DRAGON = 31, CHASM = 32, TROLL = 33, TROLL2 = 34, BEAR = 35, MESSAGE = 36, VEND = 38, BATTERIES = 39,
            NUGGET = 50, COINS = 54, CHEST = 55, EGGS = 56, TRIDENT = 57, VASE = 58, EMERALD = 59, PYRAMID = 60,
            PEARL = 61, RUG = 62, SPICES = 63, CHAIN = 64;

    private static final int NULLX = 21, BACK = 8, LOOK = 57, CAVEX = 67, ENTRANCE = 64, DEPRESSION = 63, CLIMB = 56, UP = 29;

    private static final int TAKE = 1, DROP = 2, SAY = 3, OPEN = 4, NOTHING = 5, LOCK = 6, ON = 7, OFF = 8, WAVE = 9,
            CALM = 10, WALK = 11, KILL = 12, POUR = 13, EAT = 14, DRINK = 15, RUB = 16, THROW = 17, QUIT = 18, FIND = 19,
            INVENTORY = 20, FEED = 21, FILL = 22, BLAST = 23, SCORE = 24, FOO = 25, BRIEF = 26, READ = 27, BREAK = 28,
            WAKE = 29, SUSPEND = 30;

    private static final int LIGHT = 1, WATOIL = 2, LIQUID = 4, NOPIRAT = 8;
    private static final int MAXDIE = 3, MAXTRS = 79;

    private static final int[] MSG_VERBO = {0, 24, 29, 0, 33, 0, 33, 38, 38, 42, 14, 43, 110, 29, 110, 73, 75, 29, 13, 59, 59,
            174, 109, 67, 13, 147, 155, 195, 146, 110, 13, 13};

    /** Palavra que o app usa para falar de cada objeto nas ações prontas. */
    private static final String[] NOME = new String[OBJETOS];

    static {
        String[] n = {"1 as chaves", "2 a lanterna", "3 a grade", "4 a gaiola", "5 a varinha", "6 a varinha", "8 o pássaro", "9 a porta",
                "10 o travesseiro", "11 a serpente", "13 a tabuleta", "14 o molusco", "15 a ostra", "16 a revista", "17 o anão", "19 a comida",
                "20 a garrafa", "24 a planta", "28 o machado", "31 o dragão", "33 o gigante", "35 o urso", "36 a mensagem", "39 as pilhas",
                "50 o ouro", "51 os diamantes", "52 a prata", "53 as jóias", "54 as moedas", "55 o baú", "56 os ovos", "57 o tridente",
                "58 o vaso", "59 a esmeralda", "60 a pirâmide", "61 a pérola", "62 o tapete", "63 as especiarias", "64 a corrente"};
        for (String s : n) NOME[Integer.parseInt(s.substring(0, s.indexOf(' ')))] = s.substring(s.indexOf(' ') + 1);
    }

    private final TextosColossal t = TextosColossal.pega();

    final int[] cond = new int[LUGARES + 1];
    final int[] place = new int[OBJETOS + 1];
    final int[] fixed = new int[OBJETOS + 1];
    final int[] prop = new int[OBJETOS + 1];
    final boolean[] visited = new boolean[LUGARES + 1];
    final int[] dloc = new int[ANOES], odloc = new int[ANOES];
    final boolean[] dseen = new boolean[ANOES];

    int loc = 1, newloc = 1, oldloc = 1, oldloc2 = 1;
    int turns, dkill, holding, detail, limit, tally = 15, tally2, clock = 30, clock2 = 50, bonus, numdie, lmwarn, foobar;
    int knfloc, dflag;
    boolean gaveup, panic, closing, closed, wzdark, pistaLida;
    private final int chloc = 114, chloc2 = 140, daltloc = 18;
    private int verb, xobject, motion;
    private boolean descrever = true, fim;
    private String pergunta = "";
    private String[] ditas = {}, chaves = {};

    Colossal() {
        copia(cond, 1, 5, 1, 5, 5, 1, 1, 5, 17, 1, 1, 0, 0, 32, 0, 0, 2, 0, 0, 64, 2);
        copia(cond, 21, 2, 2, 0, 6, 0, 2, 0, 0, 0, 0, 2, 2, 0, 0, 0, 0, 0, 4, 0, 2, 0);
        copia(cond, 42, 128, 128, 128, 128, 136, 136, 136, 128, 128, 128, 128, 136, 128, 136, 0, 8, 0, 2);
        copia(cond, 79, 2, 128, 128, 136, 0, 0, 8, 136, 128, 0, 2, 2);
        copia(cond, 95, 4, 0, 0, 0, 0, 1);
        copia(cond, 113, 4, 0, 1, 1);
        copia(cond, 122, 8, 8, 8, 8, 8, 8, 8, 8, 8);
        copia(place, 1, 3, 3, 8, 10, 11, 0, 14, 13, 94, 96, 19, 17, 101, 103, 0, 106, 0, 0, 3, 3, 0, 0,
                109, 25, 23, 111, 35, 0, 97, 0, 119, 117, 117, 0, 130, 0, 126, 140, 0, 96);
        copia(place, 50, 18, 27, 28, 29, 30, 0, 92, 95, 97, 100, 101, 0, 119, 127, 130);
        copia(fixed, 3, 9, 0, 0, 0, 15, 0, -1, 0, -1, 27, -1, 0, 0, 0, -1, 0, 0, 0, 0, 0,
                -1, -1, 67, -1, 110, 0, -1, -1, 121, 122, 122, 0, -1, -1, -1, -1, 0, -1);
        fixed[RUG] = 121;
        fixed[CHAIN] = -1;
        copia(dloc, 1, 19, 27, 33, 44, 64, 114);
        for (int i = 50; i < OBJETOS; i++) prop[i] = -1;
    }

    private static void copia(int[] a, int inicio, int... v) {
        System.arraycopy(v, 0, a, inicio, v.length);
    }

    @Override public String id() {
        return "colossal";
    }

    @Override public String titulo() {
        return "Caverna Colossal";
    }

    @Override public int maximo() {
        return 350;
    }

    @Override public boolean temDiagonais() {
        return true;
    }

    // ---------------------------------------------------------------- começo, comandos e turno

    @Override protected void comeca() {
        rspeak(65);
        pergunta = "instrucoes";
        espera = Espera.SIM_NAO;
    }

    private void pergunta(String qual, int msg) {
        rspeak(msg);
        pergunta = qual;
        espera = Espera.SIM_NAO;
    }

    @Override protected void executa(String texto) {
        if (espera == Espera.SIM_NAO) {
            int r = simNao(texto);
            if (r < 0) {
                diz("Responda sim ou não.");
                return;
            }
            espera = Espera.COMANDO;
            respondeu(r == 1);
        } else {
            verb = xobject = motion = 0;
            if (!entende(texto)) return;
            if (motion != 0) {
                domove();
            } else if (xobject != 0) {
                doobj();
            } else {
                itverb();
            }
        }
        avanca();
    }

    private void respondeu(boolean sim) {
        String q = pergunta;
        pergunta = "";
        switch (q) {
            case "instrucoes":
                if (sim) rspeak(1);
                limit = sim ? 1000 : 330;
                break;
            case "morte":
                if (sim) rspeak(82 + numdie * 2);
                else rspeak(54);
                numdie++;
                if (numdie >= MAXDIE || !sim) {
                    normend();
                    return;
                }
                renasce();
                break;
            case "dragao":
                if (!sim) break;
                pspeak(DRAGON, 1);
                som("vitoria");
                prop[DRAGON] = 2;
                prop[RUG] = 0;
                fixed[DRAGON] = -1;
                fixed[RUG] = 0;
                xmove(DRAGON, 120);
                xmove(RUG, 120);
                for (int i = 1; i < OBJETOS; i++) if (place[i] == 119 || place[i] == 121) xmove(i, 120);
                newloc = 120;
                descrever = true;
                break;
            case "ostra":
                rspeak(sim ? 193 : 54);
                if (sim) pistaLida = true;
                break;
            case "abandonar":
                rspeak(54);
                gaveup = sim;
                if (sim) normend();
                break;
            default:
        }
    }

    /** Roda o jogo até precisar de outro comando. */
    private void avanca() {
        int voltas = 0;
        while (jogando && espera == Espera.COMANDO && turno()) {
            if (++voltas > 100) throw new IllegalStateException("O turno não termina no lugar " + loc + ".");
        }
    }

    /** Devolve verdadeiro se deve rodar de novo sem esperar comando. */
    private boolean turno() {
        if (newloc < 9 && newloc != 0 && closing) {
            rspeak(130);
            newloc = loc;
            if (!panic) clock2 = 15;
            panic = true;
        }
        if (newloc != loc && !forced(loc) && (cond[loc] & NOPIRAT) == 0) {
            for (int i = 1; i <= ANOES - 2; i++) {
                if (odloc[i] == newloc && dseen[i]) {
                    newloc = loc;
                    rspeak(2);
                    break;
                }
            }
        }
        dwarves();
        if (!jogando || espera != Espera.COMANDO) return false;

        boolean andou = loc != newloc;
        if (andou) {
            turns++;
            loc = newloc;
            descrever = true;
            mudou = true;
        }
        if (loc == 0) {
            death();
            return false;
        }
        if (forced(loc)) {
            describe();
            domove();
            return true;
        }
        if (andou && wzdark && dark() && sorte.porCento(35)) {
            rspeak(23);
            oldloc2 = loc;
            death();
            return false;
        }
        if (descrever) {
            descrever = false;
            describe();
            if (!dark()) {
                visited[loc] = true;
                descitem();
            }
        }
        if (closed) {
            if (prop[OYSTER] < 0 && toting(OYSTER)) pspeak(OYSTER, 1);
            for (int i = 1; i < OBJETOS; i++) if (toting(i) && prop[i] < 0) prop[i] = -1 - prop[i];
        }
        wzdark = dark();
        if (knfloc > 0 && knfloc != loc) knfloc = 0;
        return stimer();
    }

    // ---------------------------------------------------------------- vocabulário

    private int vocab(String w, int minimo) {
        TreeSet<Integer> c = t.palavras.get(w);
        if (c == null) return -1;
        Integer r = c.ceiling(minimo);
        return r == null ? -1 : r;
    }

    private boolean entende(String texto) {
        String limpo = simples(texto);
        // sozinhas, "o", "no" e "so" são direções; dentro de uma frase são artigos
        if (limpo.equals("o") || limpo.equals("ir o") || limpo.equals("ir para o")) limpo = "oeste";
        if (limpo.equals("no")) limpo = "noroeste";
        if (limpo.equals("so")) limpo = "sudoeste";
        List<String> nomes = new ArrayList<>(), ditos = new ArrayList<>();
        String[] originais = texto.replaceAll("[^\\p{L}\\p{N}?+]+", " ").trim().split(" ");
        String[] ps = limpo.isEmpty() ? new String[0] : limpo.split(" ");
        for (int i = 0; i < ps.length; i++) {
            if (t.ignoradas.contains(ps[i])) continue;
            nomes.add(ps[i]);
            ditos.add(originais.length == ps.length ? originais[i] : ps[i]);
        }
        if (nomes.isEmpty()) {
            rspeak(61);
            return false;
        }
        chaves = nomes.toArray(new String[0]);
        ditas = ditos.toArray(new String[0]);

        int c1 = analisa(0);
        if (c1 < 0) return false;
        int tipo1 = c1 / 1000, v1 = c1 % 1000;
        if (tipo1 == 2 && v1 == SAY) {
            if (chaves.length < 2) {
                verb = SAY;
                return true;
            }
            int c = vocab(chaves[1], 0);
            // palavra mágica dita em voz alta vale como palavra mágica
            if (c == 62 || c == 65 || c == 55 || c == 71 || c == 2000 + FOO) {
                chaves = new String[]{chaves[1]};
                ditas = new String[]{ditas[1]};
                c1 = c;
                tipo1 = c / 1000;
                v1 = c % 1000;
            } else {
                verb = SAY;
                xobject = 1;
                return true;
            }
        }
        int tipo2 = -1, v2 = -1;
        if (chaves.length > 1) {
            int c2 = analisa(1);
            if (c2 < 0) return false;
            tipo2 = c2 / 1000;
            v2 = c2 % 1000;
        }
        if (tipo1 == 3 || tipo2 == 3) {
            rspeak(tipo1 == 3 ? v1 : v2);
            return false;
        }
        if (tipo1 == 0 && tipo2 == 0) {
            // "descer cova", "entrar casa": vale a palavra que leva a algum lugar daqui
            motion = v1 == LOOK || leva(v1) || !leva(v2) ? v1 : v2;
        } else if (tipo1 == 0) {
            motion = v1 == UP && tipo2 == 1 && v2 == PLANT ? CLIMB : v1;
        } else if (tipo2 == 0) {
            motion = v2;
        } else if (tipo1 == tipo2) {
            diz(t.extras[1]);
            return false;
        } else if (tipo1 == 1) {
            xobject = v1;
            verb = tipo2 == 2 ? v2 : 0;
        } else {
            verb = v1;
            xobject = tipo2 == 1 ? v2 : 0;
        }
        return true;
    }

    private int analisa(int i) {
        int c = vocab(chaves[i], 0);
        if (c < 0) {
            int[] m = {60, 61, 13};
            rspeak(m[sorte.ate(3)]);
            diz("Não conheço a palavra \"" + ditas[i] + "\".");
        }
        return c;
    }

    private boolean leva(int mov) {
        for (int[] k : t.mapa[loc]) if (k[1] == mov) return true;
        return false;
    }

    /** A palavra que a pessoa usou para o objeto. */
    private String dito() {
        if (ditas.length == 0) return "";
        int c = vocab(chaves[0], 0);
        return c / 1000 == 1 || ditas.length == 1 ? ditas[0] : ditas[1];
    }

    private void needobj() {
        int c = vocab(chaves[0], 0);
        diz(maiuscula(c / 1000 == 2 || ditas.length == 1 ? ditas[0] : ditas[1]) + t.extras[3]);
    }

    // ---------------------------------------------------------------- textos

    private void rspeak(int n) {
        if (n == 54) {
            diz("Ok.");
            return;
        }
        diz(t.mensagens[n]);
        String s = somDaMensagem(n);
        if (s != null) som(s);
    }

    private static String somDaMensagem(int n) {
        switch (n) {
            case 2: case 4: case 47: case 48: case 149: return "anao";
            case 3: case 5: case 7: return "faca";
            case 8: return "voz";
            case 9: case 11: case 12: case 91: case 140: return "batida_seca";
            case 23: case 162: return "queda";
            case 30: return "passaro";
            case 35: case 36: case 171: case 172: return "chave";
            case 39: case 40: return "lanterna";
            case 72: case 168: return "comer";
            case 73: case 74: case 77: case 107: case 108: return "agua";
            case 82: case 84: return "magia";
            case 101: return "serpente";
            case 114: return "porta_abre";
            case 124: return "bau";
            case 127: return "passos_atras";
            case 128: case 186: return "pirata";
            case 129: case 130: case 132: return "sino";
            case 133: case 134: case 135: return "explosao";
            case 154: return "dragao";
            case 157: case 158: case 159: case 163: return "gigante";
            case 164: case 166: return "urso";
            case 183: case 184: case 187: case 188: case 189: return "lanterna_fraca";
            case 145: case 197: return "vidro";
            default: return null;
        }
    }

    private void pspeak(int obj, int estado) {
        diz(textoObjeto(obj, estado));
    }

    private String textoObjeto(int obj, int estado) {
        String[] p = t.objetos[obj];
        return p == null || estado + 1 >= p.length || estado < -1 ? "" : p[estado + 1];
    }

    private void actspk(int v) {
        if (v < 1 || v >= MSG_VERBO.length) {
            diz(t.extras[2]);
            return;
        }
        if (MSG_VERBO[v] != 0) rspeak(MSG_VERBO[v]);
    }

    // ---------------------------------------------------------------- estado das coisas

    private boolean forced(int l) {
        return cond[l] == 2;
    }

    private boolean toting(int o) {
        return o > 0 && place[o] == -1;
    }

    private boolean here(int o) {
        return o > 0 && (place[o] == loc || toting(o));
    }

    private boolean at(int o) {
        return o > 0 && (place[o] == loc || fixed[o] == loc);
    }

    private boolean dark() {
        return (cond[loc] & LIGHT) == 0 && (prop[LAMP] == 0 || !here(LAMP));
    }

    private void carry(int o) {
        if (place[o] == -1) return;
        place[o] = -1;
        holding++;
    }

    private void xdrop(int o, int onde) {
        if (place[o] == -1) holding--;
        place[o] = onde;
    }

    private void xmove(int o, int onde) {
        if (place[o] > 0) carry(o);
        xdrop(o, onde);
    }

    private int put(int o, int onde, int valor) {
        xmove(o, onde);
        return -1 - valor;
    }

    private void dstroy(int o) {
        xmove(o, 0);
    }

    private static int liquido(int p) {
        return p == 0 ? WATER : p == 2 ? OIL : 0;
    }

    private int liq() {
        return liquido(Math.max(prop[BOTTLE], -1 - prop[BOTTLE]));
    }

    private int liqloc() {
        return (cond[loc] & LIQUID) != 0 ? liquido(cond[loc] & WATOIL) : 0;
    }

    // ---------------------------------------------------------------- descrições

    private void describe() {
        if (toting(BEAR)) rspeak(141);
        if (dark()) rspeak(16);
        else diz(visited[loc] ? t.curtos[loc] : t.longos[loc]);
        if (loc == 33 && sorte.porCento(25) && !closing) rspeak(8);
    }

    private boolean aparece(int i) {
        return at(i) && !(i == STEPS && toting(NUGGET));
    }

    private void descitem() {
        for (int i = 1; i < OBJETOS; i++) {
            if (!aparece(i)) continue;
            if (prop[i] < 0) {
                if (closed) continue;
                prop[i] = i == RUG || i == CHAIN ? 1 : 0;
                tally--;
                som("tesouro");
            }
            pspeak(i, i == STEPS && loc == fixed[STEPS] ? 1 : prop[i]);
            if (i == SNAKE) som("serpente");
            if (i == DRAGON && prop[i] == 0) som("dragao");
            if (i == TROLL && prop[i] < 2) som("gigante");
            if (i == BEAR && prop[i] == 0) som("urso");
            if (i == BIRD) som("passaro");
        }
        if (tally == tally2 && tally != 0 && limit > 35) limit = 35;
    }

    // ---------------------------------------------------------------- movimento

    private void domove() {
        switch (motion) {
            case NULLX:
                rspeak(54);
                return;
            case BACK:
                goback();
                return;
            case LOOK:
                if (detail < 3) rspeak(15);
                detail++;
                wzdark = false;
                visited[loc] = false;
                descrever = true;
                return;
            case CAVEX:
                rspeak(loc < 8 ? 57 : 58);
                return;
            default:
                oldloc2 = oldloc;
                oldloc = loc;
                dotrav();
        }
    }

    private void goback() {
        int quer = forced(oldloc) ? oldloc2 : oldloc;
        oldloc2 = oldloc;
        oldloc = loc;
        if (quer == loc) {
            rspeak(91);
            return;
        }
        int via = -1;
        for (int[] k : t.mapa[loc]) {
            if (k[0] == quer) {
                motion = k[1];
                dotrav();
                return;
            }
            // passagem que só atravessa: serve se do outro lado cai aonde se quer ir
            if (via < 0 && k[0] > 0 && k[0] <= LUGARES && forced(k[0]) && t.mapa[k[0]][0][0] == quer) via = k[1];
        }
        if (via < 0) {
            rspeak(140);
            return;
        }
        motion = via;
        dotrav();
    }

    private void dotrav() {
        newloc = loc;
        boolean achou = false, pegou = false;
        int pctt = sorte.ate(100);
        int destino = 0;
        for (int[] k : t.mapa[loc]) {
            if (k[1] != 1 && k[1] != motion && !pegou) continue;
            pegou = true;
            int c = k[2], o = c % 100;
            switch (c / 100) {
                case 0:
                    achou = c == 0 || pctt < c;
                    break;
                case 1:
                    achou = o == 0 || toting(o);
                    break;
                case 2:
                    achou = toting(o) || at(o);
                    break;
                default:
                    achou = prop[o] != c / 100 - 3;
            }
            if (!achou) continue;
            destino = k[0];
            if (destino == 302) {
                // a esmeralda não passa pela palavra mágica: fica no chão e a pessoa segue viagem sem ela
                xdrop(EMERALD, loc);
                achou = false;
                continue;
            }
            break;
        }
        if (!achou) {
            badmove();
        } else if (destino > 500) {
            rspeak(destino - 500);
        } else if (destino > 300) {
            especial(destino - 300);
        } else {
            newloc = destino;
            descrever = true;
            if (motion == 62 || motion == 65 || motion == 55 || motion == 71) som("magia");
            else if (!forced(loc)) som("passos");
        }
    }

    private void badmove() {
        int m = 12;
        if (motion >= 43 && motion <= 50) m = 9;
        if (motion == 29 || motion == 30) m = 9;
        if (motion == 7 || motion == 36 || motion == 37) m = 10;
        if (motion == 11 || motion == 19) m = 11;
        if (verb == FIND || verb == INVENTORY) m = 59;
        if (motion == 62 || motion == 65) m = 42;
        if (motion == 17) m = 80;
        rspeak(m);
    }

    private void especial(int qual) {
        if (qual == 1) {
            if (holding == 0 || holding == 1 && toting(EMERALD)) {
                newloc = 199 - loc;
                som("passos");
            } else {
                rspeak(117);
            }
            return;
        }
        // ponte do gigante
        if (prop[TROLL] == 1) {
            pspeak(TROLL, 1);
            som("gigante");
            prop[TROLL] = 0;
            troll2(0, 0);
            troll(117, 122);
            newloc = loc;
            return;
        }
        newloc = loc == 117 ? 122 : 117;
        som("passos");
        if (prop[TROLL] == 0) prop[TROLL] = 1;
        if (!toting(BEAR)) return;
        rspeak(162);
        prop[CHASM] = 1;
        prop[TROLL] = 2;
        xdrop(BEAR, newloc);
        fixed[BEAR] = -1;
        prop[BEAR] = 3;
        if (prop[SPICES] < 0) tally2++;
        oldloc2 = newloc;
        death();
    }

    private void troll(int a, int b) {
        xmove(TROLL, a);
        fixed[TROLL] = b;
    }

    private void troll2(int a, int b) {
        xmove(TROLL2, a);
        fixed[TROLL2] = b;
    }

    // ---------------------------------------------------------------- anões e pirata

    private int dcheck() {
        for (int i = 1; i <= ANOES - 2; i++) if (dloc[i] == loc) return i;
        return 0;
    }

    private void dwarves() {
        if (closed || newloc == 0 || forced(newloc) || (cond[newloc] & NOPIRAT) != 0) return;
        if (dflag == 0) {
            if (newloc > 15) dflag = 1;
            return;
        }
        if (dflag == 1) {
            if (newloc < 15 || sorte.porCento(95)) return;
            dflag = 2;
            for (int i = 1; i <= 2; i++) if (sorte.porCento(50)) dloc[sorte.ate(5) + 1] = 0;
            for (int i = 1; i < ANOES; i++) {
                if (dloc[i] == newloc && i != 6) dloc[i] = daltloc;
                odloc[i] = dloc[i];
            }
            rspeak(3);
            xdrop(AXE, newloc);
            if (newloc == loc) descrever = true;
            return;
        }
        int total = 0, ataques = 0, acertos = 0;
        for (int i = 1; i < ANOES; i++) {
            if (dloc[i] == 0) continue;
            int j = passeio(i);
            odloc[i] = dloc[i];
            dloc[i] = j;
            dseen[i] = dseen[i] && newloc >= 15 || dloc[i] == newloc || odloc[i] == newloc;
            if (!dseen[i]) continue;
            dloc[i] = newloc;
            if (i == 6) {
                pirata();
                continue;
            }
            total++;
            if (odloc[i] == dloc[i]) {
                ataques++;
                if (knfloc >= 0) knfloc = newloc;
                if (sorte.ate(1000) < 95 * (dflag - 2)) acertos++;
            }
        }
        if (total == 0) return;
        if (total > 1) {
            diz(total + t.extras[5]);
            som("anao");
        } else {
            rspeak(4);
        }
        if (ataques == 0) return;
        if (dflag == 2) dflag = 3;
        int k;
        if (ataques > 1) {
            diz(ataques + t.extras[6]);
            som("faca");
            k = 6;
        } else {
            rspeak(5);
            k = 52;
        }
        if (acertos <= 1) {
            rspeak(acertos + k);
            if (acertos == 0) return;
        } else {
            diz(acertos + t.extras[7]);
        }
        oldloc2 = newloc;
        death();
    }

    /**
     * Cada anão anda para um lugar vizinho, sem voltar por onde veio se tiver outra saída (regra de Crowther e Woods).
     * O pirata, que é o 6, surge em qualquer lugar permitido, como no Pascal.
     */
    private int passeio(int i) {
        if (i == 6) {
            int d;
            do d = sorte.ate(106) + 15; while (d == odloc[i] || d == dloc[i] || (cond[d] & NOPIRAT) != 0);
            return d;
        }
        TreeSet<Integer> saidas = new TreeSet<>();
        for (int[] k : t.mapa[dloc[i]]) {
            int d = k[0];
            if (d < 15 || d > LUGARES || d == odloc[i] || d == dloc[i] || k[2] == 100 || forced(d)) continue;
            saidas.add(d);
        }
        if (saidas.isEmpty()) return odloc[i];
        return new ArrayList<>(saidas).get(sorte.ate(saidas.size()));
    }

    private void pirata() {
        if (newloc == chloc || prop[CHEST] >= 0) return;
        boolean carregado = false, porPerto = false;
        for (int j = 50; j <= MAXTRS; j++) {
            if (!roubavel(j)) continue;
            if (toting(j)) carregado = true;
            else if (place[j] == newloc) porPerto = true;
        }
        if (carregado) {
            rspeak(128);
            if (place[MESSAGE] == 0) xmove(CHEST, chloc);
            xmove(MESSAGE, chloc2);
            for (int j = 50; j <= MAXTRS; j++) {
                if (roubavel(j) && j != CHEST && (toting(j) || place[j] == newloc && fixed[j] == 0)) xmove(j, chloc);
            }
            recolhePirata();
        } else if (tally == tally2 + 1 && !porPerto && place[CHEST] == 0 && toting(LAMP) && prop[LAMP] == 1) {
            rspeak(186);
            xmove(CHEST, chloc);
            xmove(MESSAGE, chloc2);
            recolhePirata();
        } else if (odloc[6] != dloc[6] && sorte.porCento(20)) {
            rspeak(127);
        }
    }

    private boolean roubavel(int j) {
        return j != PYRAMID || newloc != place[PYRAMID] && newloc != place[EMERALD];
    }

    private void recolhePirata() {
        dloc[6] = chloc;
        odloc[6] = chloc;
        dseen[6] = false;
    }

    // ---------------------------------------------------------------- morte, fim e pontos

    private void death() {
        if (!jogando || espera != Espera.COMANDO) return;
        som("morte");
        if (!closing) {
            pergunta("morte", 81 + numdie * 2);
            return;
        }
        rspeak(131);
        numdie++;
        normend();
    }

    private void renasce() {
        place[WATER] = 0;
        place[OIL] = 0;
        if (toting(LAMP)) prop[LAMP] = 0;
        int onde = oldloc2 > 0 ? oldloc2 : 3;
        for (int i = OBJETOS - 1; i >= 1; i--) if (toting(i)) xdrop(i, i == LAMP ? 1 : onde);
        newloc = 3;
        oldloc = loc;
        descrever = true;
    }

    /** Acordou os anões no depósito. */
    private void dwarfend() {
        rspeak(136);
        death();
    }

    private void normend() {
        if (!jogando) return;
        jogando = false;
        fim = true;
        showScore();
        int s = pontos();
        som(s >= 200 ? "vitoria" : "fim");
        diz(t.extras[29] + s + t.extras[30] + maximo() + t.extras[31] + turns + t.extras[32]);
        for (int i = 0; i < t.avaliacoes.size(); i++) {
            if (t.limites.get(i)[0] < s) continue;
            diz(t.avaliacoes.get(i));
            if (i + 1 < t.avaliacoes.size()) {
                int falta = t.limites.get(i)[0] - s + 1;
                diz(t.extras[16] + t.extras[17] + falta + (falta == 1 ? " ponto a mais." : t.extras[18]));
            } else {
                diz(t.extras[20]);
            }
            return;
        }
    }

    private int tesouros() {
        int p = 0;
        for (int i = 50; i <= CHAIN; i++) {
            int k = i == CHEST ? 14 : i > CHEST ? 16 : 12;
            if (prop[i] >= 0) p += 2;
            if (place[i] == 3 && prop[i] == 0) p += k - 2;
        }
        return p;
    }

    private int pontosBonus() {
        return !closed ? 0 : bonus == 135 ? 25 : bonus == 134 ? 30 : bonus == 133 ? 45 : 10;
    }

    @Override public int pontos() {
        return tesouros() + (MAXDIE - numdie) * 10 + (gaveup ? 0 : 4) + (dflag != 0 ? 25 : 0) + (closing ? 25 : 0)
                + pontosBonus() + (place[MAGAZINE] == 108 ? 1 : 0) + 2 - (pistaLida ? 10 : 0);
    }

    private void showScore() {
        parcela(10, tesouros(), true);
        parcela(11, (MAXDIE - numdie) * 10, false);
        parcela(12, dflag != 0 ? 25 : 0, false);
        parcela(13, closing ? 25 : 0, false);
        parcela(14, pontosBonus(), closed);
        parcela(15, pontos(), true);
    }

    private void parcela(int nome, int v, boolean sempre) {
        if (v != 0 || sempre) diz(t.extras[nome].trim() + " " + v);
    }

    // ---------------------------------------------------------------- relógio da caverna e da lanterna

    /** Verdadeiro quando a caverna fecha de vez e o turno tem de recomeçar. */
    private boolean stimer() {
        foobar = foobar > 0 ? -foobar : 0;
        if (tally == 0 && loc >= 15 && loc != 33) clock--;
        if (clock == 0) {
            prop[GRATE] = 0;
            prop[FISSURE] = 0;
            Arrays.fill(dseen, false);
            troll(0, 0);
            troll2(117, 122);
            if (prop[BEAR] != 3) dstroy(BEAR);
            prop[CHAIN] = 0;
            fixed[CHAIN] = 0;
            prop[AXE] = 0;
            fixed[AXE] = 0;
            rspeak(129);
            clock = -1;
            closing = true;
            return false;
        }
        if (clock < 0) clock2--;
        if (clock2 == 0) {
            prop[BOTTLE] = put(BOTTLE, 115, 1);
            prop[PLANT] = put(PLANT, 115, 0);
            prop[OYSTER] = put(OYSTER, 115, 0);
            prop[LAMP] = put(LAMP, 115, 0);
            prop[ROD] = put(ROD, 115, 0);
            prop[DWARF] = put(DWARF, 115, 0);
            loc = oldloc = newloc = 115;
            put(GRATE, 116, 0);
            prop[SNAKE] = put(SNAKE, 116, 1);
            prop[BIRD] = put(BIRD, 116, 1);
            prop[CAGE] = put(CAGE, 116, 0);
            prop[ROD2] = put(ROD2, 116, 0);
            prop[PILLOW] = put(PILLOW, 116, 0);
            prop[MIRROR] = put(MIRROR, 115, 0);
            fixed[MIRROR] = 116;
            for (int i = 1; i < OBJETOS; i++) if (toting(i)) dstroy(i);
            rspeak(132);
            closed = true;
            descrever = true;
            mudou = true;
            return true;
        }
        if (prop[LAMP] == 1) limit--;
        if (limit <= 30 && here(BATTERIES) && prop[BATTERIES] == 0 && here(LAMP)) {
            rspeak(188);
            prop[BATTERIES] = 1;
            if (toting(BATTERIES)) xdrop(BATTERIES, loc);
            limit += 2500;
            lmwarn = 0;
            return false;
        }
        if (limit == 0) {
            limit = -1;
            prop[LAMP] = 0;
            if (here(LAMP)) rspeak(184);
            return false;
        }
        if (limit < 0 && loc <= 8) {
            rspeak(185);
            gaveup = true;
            normend();
            return false;
        }
        if (limit <= 30 && lmwarn == 0 && here(LAMP)) {
            lmwarn = 1;
            rspeak(prop[BATTERIES] == 1 ? 189 : place[BATTERIES] == 0 ? 183 : 187);
        }
        return false;
    }

    // ---------------------------------------------------------------- verbos com objeto

    private void doobj() {
        int o = xobject;
        if (verb == SAY || fixed[o] == loc || here(o)) {
            trobj();
        } else if (o == GRATE) {
            if (loc == 1 || loc == 4 || loc == 7) {
                motion = DEPRESSION;
                domove();
            } else if (loc > 9 && loc < 15) {
                motion = ENTRANCE;
                domove();
            } else {
                naoHa();
            }
        } else if (o == DWARF && dcheck() > 0 && dflag >= 2) {
            trobj();
        } else if (liq() == o && here(BOTTLE) || liqloc() == o) {
            trobj();
        } else if (o == PLANT && at(PLANT2) && prop[PLANT2] != 0) {
            xobject = PLANT2;
            trobj();
        } else if (o == KNIFE && knfloc == loc) {
            rspeak(116);
            knfloc = -1;
        } else if (o == ROD && here(ROD2)) {
            xobject = ROD2;
            trobj();
        } else if (o == TROLL && at(TROLL2)) {
            pspeak(TROLL2, 0);
        } else if (verb == FIND || verb == INVENTORY) {
            vfind();
        } else {
            naoHa();
        }
    }

    private void naoHa() {
        diz(t.extras[8] + dito() + t.extras[9]);
    }

    private void trobj() {
        if (verb != 0) trverb();
        else diz(t.extras[4] + dito() + "?");
    }

    private void trverb() {
        switch (verb) {
            case TAKE: vtake(); break;
            case DROP: vdrop(); break;
            case OPEN: case LOCK: vopen(); break;
            case SAY:
                diz("Ok. " + maiuscula(ditas[1]) + ".");
                break;
            case NOTHING: rspeak(54); break;
            case ON: von(); break;
            case OFF: voff(); break;
            case WAVE: vwave(); break;
            case KILL: vkill(); break;
            case POUR: vpour(); break;
            case EAT: veat(); break;
            case DRINK: vdrink(); break;
            case RUB:
                if (xobject != LAMP) rspeak(76);
                else actspk(RUB);
                break;
            case THROW: vthrow(); break;
            case FEED: vfeed(); break;
            case FIND: case INVENTORY: vfind(); break;
            case FILL: vfill(); break;
            case READ: vread(); break;
            case BLAST: vblast(); break;
            case BREAK: vbreak(); break;
            case WAKE: vwake(); break;
            default: actspk(verb);
        }
    }

    private void vtake() {
        if (toting(xobject)) {
            actspk(verb);
            return;
        }
        int m = 25;
        if (xobject == PLANT && prop[PLANT] <= 0) m = 115;
        if (xobject == BEAR && prop[BEAR] == 1) m = 169;
        if (xobject == CHAIN && prop[BEAR] != 0) m = 170;
        if (fixed[xobject] != 0) {
            rspeak(m);
            return;
        }
        if (xobject == WATER || xobject == OIL) {
            if (!here(BOTTLE) || liq() != xobject) {
                xobject = BOTTLE;
                if (toting(BOTTLE) && prop[BOTTLE] == 1) {
                    vfill();
                    return;
                }
                if (prop[BOTTLE] != 1) m = 105;
                if (!toting(BOTTLE)) m = 104;
                rspeak(m);
                return;
            }
            xobject = BOTTLE;
            if (toting(BOTTLE)) {
                actspk(verb);
                return;
            }
        }
        if (holding >= 7) {
            rspeak(92);
            return;
        }
        if (xobject == BIRD && prop[BIRD] == 0) {
            if (toting(ROD)) {
                rspeak(26);
                som("passaro");
                return;
            }
            if (!toting(CAGE)) {
                rspeak(27);
                return;
            }
            prop[BIRD] = 1;
        }
        if ((xobject == BIRD || xobject == CAGE) && prop[BIRD] != 0) carry(BIRD + CAGE - xobject);
        carry(xobject);
        if (xobject == BOTTLE && liq() != 0) place[liq()] = -1;
        som(xobject == KEYS ? "chave" : xobject >= 50 ? "moeda" : "pegar");
        rspeak(54);
    }

    private void vdrop() {
        if (toting(ROD2) && xobject == ROD && !toting(ROD)) xobject = ROD2;
        if (!toting(xobject)) {
            actspk(verb);
            return;
        }
        boolean disse = true;
        if (xobject == BIRD && here(SNAKE)) {
            rspeak(30);
            if (closed) {
                dwarfend();
                return;
            }
            dstroy(SNAKE);
            prop[SNAKE] = -1;
        } else if (xobject == COINS && here(VEND)) {
            dstroy(COINS);
            som("moeda");
            xdrop(BATTERIES, loc);
            pspeak(BATTERIES, 0);
            return;
        } else if (xobject == BIRD && at(DRAGON) && prop[DRAGON] == 0) {
            rspeak(154);
            dstroy(BIRD);
            prop[BIRD] = 0;
            if (place[SNAKE] != 0) tally2++;
            return;
        } else if (xobject == BEAR && at(TROLL)) {
            rspeak(163);
            troll(0, 0);
            troll2(117, 122);
            prop[TROLL] = 2;
        } else if (xobject == VASE && loc != 96) {
            prop[VASE] = at(PILLOW) ? 0 : 2;
            pspeak(VASE, prop[VASE] + 1);
            if (prop[VASE] != 0) {
                fixed[VASE] = -1;
                som("vidro");
            }
        } else {
            disse = false;
        }
        if (!disse) {
            som("largar");
            rspeak(54);
        }
        int l = liq();
        if (l == xobject) xobject = BOTTLE;
        if (xobject == BOTTLE && l != 0) place[l] = 0;
        if (xobject == CAGE && prop[BIRD] != 0) xdrop(BIRD, loc);
        if (xobject == BIRD) prop[BIRD] = 0;
        xdrop(xobject, loc);
    }

    private void vopen() {
        int m;
        switch (xobject) {
            case CLAM: case OYSTER: {
                int k = xobject == OYSTER ? 1 : 0;
                if (verb == LOCK) {
                    m = 61;
                } else if (!toting(TRIDENT)) {
                    m = 122 + k;
                } else if (toting(xobject)) {
                    m = 120 + k;
                } else {
                    m = 124 + k;
                    if (k == 0) {
                        dstroy(CLAM);
                        xdrop(OYSTER, loc);
                        xdrop(PEARL, 105);
                    }
                }
                break;
            }
            case DOOR: m = prop[DOOR] == 1 ? 54 : 111; break;
            case CAGE: m = 32; break;
            case KEYS: m = 55; break;
            case CHAIN:
                if (!here(KEYS)) {
                    m = 31;
                } else if (verb == LOCK) {
                    if (prop[CHAIN] != 0) {
                        m = 34;
                    } else if (loc != 130) {
                        m = 173;
                    } else {
                        prop[CHAIN] = 2;
                        if (toting(CHAIN)) xdrop(CHAIN, loc);
                        fixed[CHAIN] = -1;
                        m = 172;
                    }
                } else if (prop[BEAR] == 0) {
                    m = 41;
                } else if (prop[CHAIN] == 0) {
                    m = 37;
                } else {
                    prop[CHAIN] = 0;
                    fixed[CHAIN] = 0;
                    if (prop[BEAR] != 3) prop[BEAR] = 2;
                    fixed[BEAR] = 2 - prop[BEAR];
                    m = 171;
                }
                break;
            case GRATE:
                if (!here(KEYS)) {
                    m = 31;
                } else if (closing) {
                    if (!panic) {
                        clock2 = 15;
                        panic = true;
                    }
                    m = 130;
                } else {
                    m = 34 + prop[GRATE];
                    prop[GRATE] = verb == LOCK ? 0 : 1;
                    m += 2 * prop[GRATE];
                }
                break;
            default: m = 33;
        }
        rspeak(m);
    }

    private void von() {
        if (!here(LAMP)) {
            actspk(verb);
        } else if (limit < 0) {
            rspeak(184);
        } else {
            boolean estava = dark();
            prop[LAMP] = 1;
            rspeak(39);
            if (estava) {
                wzdark = false;
                descrever = true;
            }
        }
    }

    private void voff() {
        if (!here(LAMP)) {
            actspk(verb);
        } else {
            prop[LAMP] = 0;
            rspeak(40);
            if (dark()) rspeak(16);
        }
    }

    private void vwave() {
        if (!toting(xobject) && (xobject != ROD || !toting(ROD2))) {
            rspeak(29);
        } else if (xobject != ROD || !at(FISSURE) || !toting(xobject) || closing) {
            if (xobject == ROD || xobject == ROD2) som("varinha");
            actspk(verb);
        } else {
            som("varinha");
            som("magia");
            prop[FISSURE] = 1 - prop[FISSURE];
            pspeak(FISSURE, 2 - prop[FISSURE]);
        }
    }

    private void vkill() {
        int m;
        switch (xobject) {
            case BIRD:
                if (closed) {
                    m = 137;
                } else {
                    dstroy(BIRD);
                    prop[BIRD] = 0;
                    if (place[SNAKE] == 19) tally2++;
                    m = 45;
                }
                break;
            case 0: m = 44; break;
            case CLAM: case OYSTER: m = 150; break;
            case SNAKE: m = 46; som("serpente"); break;
            case DWARF:
                if (closed) {
                    dwarfend();
                    return;
                }
                m = 49;
                break;
            case TROLL: m = 157; break;
            case BEAR: m = 165 + (prop[BEAR] + 1) / 2; break;
            case DRAGON:
                if (prop[DRAGON] != 0) {
                    rspeak(167);
                    return;
                }
                som("dragao");
                pergunta("dragao", 49);
                return;
            default:
                actspk(verb);
                return;
        }
        rspeak(m);
    }

    private void vpour() {
        if (xobject == BOTTLE || xobject == PLANT || xobject == PLANT2 || xobject == DOOR || xobject == 0) xobject = liq();
        if (xobject == 0) {
            needobj();
            return;
        }
        if (!toting(xobject)) {
            actspk(verb);
            return;
        }
        if (xobject != OIL && xobject != WATER) {
            rspeak(78);
            return;
        }
        prop[BOTTLE] = 1;
        place[xobject] = 0;
        som("agua");
        if (at(PLANT)) {
            if (xobject != WATER) {
                rspeak(112);
                return;
            }
            pspeak(PLANT, prop[PLANT] + 1);
            som("planta");
            prop[PLANT] = (prop[PLANT] + 2) % 6;
            prop[PLANT2] = prop[PLANT] / 2;
            descrever = true;
        } else if (at(DOOR)) {
            prop[DOOR] = xobject == OIL ? 1 : 0;
            rspeak(113 + prop[DOOR]);
        } else {
            rspeak(77);
        }
    }

    private void veat() {
        switch (xobject) {
            case FOOD:
                dstroy(FOOD);
                rspeak(72);
                break;
            case BIRD: case SNAKE: case CLAM: case OYSTER: case DWARF: case DRAGON: case TROLL: case BEAR:
                rspeak(71);
                break;
            default:
                actspk(verb);
        }
    }

    private void vdrink() {
        if (xobject != WATER && !(xobject == BOTTLE && liq() == WATER)) {
            rspeak(110);
        } else if (liq() != WATER || !here(BOTTLE)) {
            actspk(verb);
        } else {
            prop[BOTTLE] = 1;
            place[WATER] = 0;
            rspeak(74);
        }
    }

    private void vthrow() {
        if (toting(ROD2) && xobject == ROD && !toting(ROD)) xobject = ROD2;
        if (!toting(xobject)) {
            actspk(verb);
            return;
        }
        if (at(TROLL) && xobject >= 50) {
            rspeak(159);
            xdrop(xobject, 0);
            troll(0, 0);
            troll2(117, 122);
            return;
        }
        if (xobject == FOOD && here(BEAR)) {
            xobject = BEAR;
            vfeed();
            return;
        }
        if (xobject != AXE) {
            vdrop();
            return;
        }
        int m, i = dcheck();
        if (i != 0 && dflag >= 2) {
            m = 48;
            if (sorte.porCento(67)) {
                dseen[i] = false;
                dloc[i] = 0;
                dkill++;
                m = dkill == 1 ? 149 : 47;
            }
        } else if (at(DRAGON) && prop[DRAGON] == 0) {
            m = 152;
        } else if (at(TROLL)) {
            m = 158;
        } else if (here(BEAR) && prop[BEAR] == 0) {
            rspeak(164);
            xdrop(AXE, loc);
            fixed[AXE] = -1;
            prop[AXE] = 1;
            return;
        } else {
            verb = KILL;
            xobject = 0;
            ivkill(true);
            return;
        }
        som("faca");
        rspeak(m);
        xdrop(AXE, loc);
        pspeak(AXE, 0);
    }

    private void vfind() {
        if (toting(xobject)) {
            rspeak(24);
        } else if (closed) {
            rspeak(138);
        } else if (dcheck() > 0 && dflag >= 2 && xobject == DWARF || at(xobject) || liq() == xobject && here(BOTTLE)
                || xobject == liqloc()) {
            rspeak(94);
        } else {
            actspk(verb);
        }
    }

    private void vfill() {
        if (xobject == BOTTLE) {
            if (liq() != 0) {
                rspeak(105);
            } else if (liqloc() == 0) {
                rspeak(106);
            } else {
                prop[BOTTLE] = cond[loc] & WATOIL;
                int i = liq();
                if (toting(BOTTLE)) place[i] = -1;
                rspeak(i == OIL ? 108 : 107);
            }
        } else if (xobject == VASE) {
            if (liqloc() == 0) {
                rspeak(144);
            } else if (!toting(VASE)) {
                rspeak(29);
            } else {
                rspeak(145);
                prop[VASE] = 2;
                fixed[VASE] = -1;
                xdrop(VASE, loc);
            }
        } else {
            rspeak(29);
        }
    }

    private void vfeed() {
        int m;
        switch (xobject) {
            case BIRD: m = 100; break;
            case DWARF:
                if (!here(FOOD)) {
                    actspk(verb);
                    return;
                }
                dflag++;
                m = 103;
                break;
            case BEAR:
                if (!here(FOOD)) {
                    if (prop[BEAR] == 0) {
                        m = 102;
                    } else if (prop[BEAR] == 3) {
                        m = 110;
                    } else {
                        actspk(verb);
                        return;
                    }
                    break;
                }
                dstroy(FOOD);
                if (prop[BEAR] == 0) prop[BEAR] = 1;
                fixed[AXE] = 0;
                prop[AXE] = 0;
                m = 168;
                break;
            case DRAGON: m = prop[DRAGON] != 0 ? 110 : 102; break;
            case TROLL: m = 182; break;
            case SNAKE:
                if (closed || !here(BIRD)) {
                    m = 102;
                } else {
                    m = 101;
                    dstroy(BIRD);
                    prop[BIRD] = 0;
                    tally2++;
                }
                break;
            default: m = 14;
        }
        rspeak(m);
    }

    private void vread() {
        if (dark()) {
            naoHa();
            return;
        }
        switch (xobject) {
            case MAGAZINE: rspeak(190); break;
            case TABLET: rspeak(196); break;
            case MESSAGE: rspeak(191); break;
            case OYSTER:
                if (!toting(OYSTER) || !closed) actspk(verb);
                else if (pistaLida) rspeak(194);
                else pergunta("ostra", 192);
                break;
            default: actspk(verb);
        }
    }

    private void vblast() {
        if (prop[ROD2] < 0 || !closed) {
            actspk(verb);
            return;
        }
        bonus = 133;
        if (loc == 115) bonus = 134;
        if (here(ROD2)) bonus = 135;
        rspeak(bonus);
        normend();
    }

    private void vbreak() {
        if (xobject == MIRROR) {
            if (!closed) {
                rspeak(148);
                return;
            }
            rspeak(197);
            dwarfend();
        } else if (xobject == VASE && prop[VASE] == 0) {
            rspeak(198);
            som("vidro");
            if (toting(VASE)) xdrop(VASE, loc);
            prop[VASE] = 2;
            fixed[VASE] = -1;
        } else {
            actspk(verb);
        }
    }

    private void vwake() {
        if (xobject != DWARF || !closed) {
            actspk(verb);
        } else {
            rspeak(199);
            dwarfend();
        }
    }

    // ---------------------------------------------------------------- verbos sem objeto

    private void itverb() {
        switch (verb) {
            case TAKE: ivtake(); break;
            case OPEN: case LOCK: ivopen(); break;
            case NOTHING: rspeak(54); break;
            case ON: case OFF: case POUR: trverb(); break;
            case WALK: actspk(verb); break;
            case KILL: ivkill(false); break;
            case EAT:
                if (!here(FOOD)) {
                    needobj();
                } else {
                    xobject = FOOD;
                    veat();
                }
                break;
            case DRINK:
                if (liqloc() != WATER && (liq() != WATER || !here(BOTTLE))) {
                    needobj();
                } else {
                    xobject = WATER;
                    vdrink();
                }
                break;
            case QUIT: pergunta("abandonar", 22); break;
            case FILL:
                if (!here(BOTTLE)) {
                    needobj();
                } else {
                    xobject = BOTTLE;
                    vfill();
                }
                break;
            case BLAST: vblast(); break;
            case SCORE: showScore(); break;
            case FOO: ivfoo(); break;
            case BRIEF: rspeak(156); break;
            case READ: ivread(); break;
            case SUSPEND: diz("Use o botão Salvar para guardar este ponto. O jogo também se guarda sozinho a cada comando."); break;
            case INVENTORY: ivinventory(); break;
            case DROP: case SAY: case WAVE: case CALM: case RUB: case THROW: case FIND: case FEED: case BREAK: case WAKE:
                needobj();
                break;
            default: diz(t.extras[2]);
        }
    }

    private void ivtake() {
        int achado = 0;
        for (int i = 1; i < OBJETOS; i++) {
            if (place[i] != loc) continue;
            if (achado != 0) {
                needobj();
                return;
            }
            achado = i;
        }
        if (achado == 0 || dcheck() > 0 && dflag >= 2) {
            needobj();
            return;
        }
        xobject = achado;
        vtake();
    }

    private void ivopen() {
        if (here(CLAM)) xobject = CLAM;
        if (here(OYSTER)) xobject = OYSTER;
        if (at(DOOR)) xobject = DOOR;
        if (at(GRATE)) xobject = GRATE;
        if (here(CHAIN)) {
            if (xobject != 0) {
                needobj();
                return;
            }
            xobject = CHAIN;
        }
        if (xobject == 0) rspeak(28);
        else vopen();
    }

    private void ivkill(boolean jogou) {
        List<Integer> alvos = new ArrayList<>();
        if (dcheck() > 0 && dflag >= 2) alvos.add(DWARF);
        if (here(SNAKE)) alvos.add(SNAKE);
        if (at(DRAGON) && prop[DRAGON] == 0) alvos.add(DRAGON);
        if (at(TROLL)) alvos.add(TROLL);
        if (here(BEAR) && prop[BEAR] == 0) alvos.add(BEAR);
        if (alvos.isEmpty()) {
            if (here(BIRD) && !jogou) alvos.add(BIRD);
            if (here(CLAM) || here(OYSTER)) alvos.add(CLAM);
        }
        if (alvos.size() > 1) {
            needobj();
            return;
        }
        xobject = alvos.isEmpty() ? 0 : alvos.get(0);
        vkill();
    }

    /** As quatro palavras do gigante, uma por vez e na ordem. */
    private void ivfoo() {
        int k = vocab(chaves[0], 3000) % 1000;
        if (foobar != 1 - k) {
            rspeak(foobar != 0 ? 151 : 42);
            return;
        }
        foobar = k;
        if (k != 4) {
            rspeak(54);
            return;
        }
        foobar = 0;
        if (place[EGGS] == 92 || toting(EGGS) && loc == 92) {
            rspeak(42);
            return;
        }
        if (place[EGGS] == 0 && place[TROLL] == 0 && prop[TROLL] == 0) prop[TROLL] = 1;
        k = here(EGGS) ? 1 : loc == 92 ? 0 : 2;
        som("magia");
        xmove(EGGS, 92);
        pspeak(EGGS, k);
    }

    private void ivread() {
        int n = 0;
        for (int o : new int[]{MAGAZINE, TABLET, MESSAGE}) {
            if (here(o)) {
                xobject = o;
                n++;
            }
        }
        if (n == 0 && closed && toting(OYSTER)) {
            xobject = OYSTER;
            n = 1;
        }
        if (n != 1 || dark()) needobj();
        else vread();
    }

    private void ivinventory() {
        boolean algo = false;
        for (int i = 1; i < OBJETOS; i++) {
            if (i == BEAR || !toting(i)) continue;
            if (!algo) rspeak(99);
            algo = true;
            diz(textoObjeto(i, -1) + ".");
        }
        if (toting(BEAR)) rspeak(141);
        else if (!algo) rspeak(98);
    }

    // ---------------------------------------------------------------- o que a tela precisa saber

    @Override public String lugar() {
        if (fim) return "Fim da partida";
        if (loc < 1) return "Lugar nenhum";
        if (dark()) return "Escuro absoluto";
        String s = t.curtos[loc].replace('\n', ' ');
        s = s.replaceFirst("^Você (está|rastejou) (de novo )?", "$1 ").replaceFirst("^está ", "");
        int p = s.indexOf(s.contains("labirinto") ? ". " : s.contains(", ") ? ", " : ". ");
        if (p > 0) s = s.substring(0, p);
        return maiuscula(s.replaceFirst("\\.$", ""));
    }

    @Override public String ambiente() {
        if (loc < 1 || fim) return "silencio";
        if (loc == 3) return "casa";
        if (loc == 1 || loc == 4 || loc == 7) return "riacho";
        if (loc < 9) return "floresta";
        if (dark()) return "caverna";
        if (loc == 95 || loc == 113) return "cachoeira";
        if (loc >= 124 && loc <= 127) return "vulcao";
        if (loc == 38 || loc == 79) return "riacho";
        if (loc == 14 || loc == 15 || loc == 17 || loc == 27 || loc == 41 || loc == 98 || loc == 117 || loc == 122 || loc == 109) return "vento";
        return "caverna";
    }

    @Override public int salaIgual() {
        if (dark()) return 0;
        if (loc >= 42 && loc <= 58 || loc >= 80 && loc <= 87 || loc == 107 || loc == 112 || loc >= 131 && loc <= 140 || loc == 114) return loc;
        return 0;
    }

    @Override public List<Acao> acoes() {
        List<Acao> r = new ArrayList<>();
        if (!jogando || espera != Espera.COMANDO) return r;
        boolean escuro = dark();
        if (!escuro && dcheck() > 0 && dflag >= 2) {
            r.add(new Acao("atacar o anão", "atacar anão"));
            if (toting(AXE)) r.add(new Acao("jogar o machado", "jogar machado"));
        }
        for (int i = 1; i < OBJETOS && !escuro; i++) {
            if (NOME[i] == null || !aparece(i) || prop[i] < 0 || toting(i)) continue;
            String nome = NOME[i], so = nome.substring(nome.indexOf(' ') + 1);
            switch (i) {
                case GRATE: case CLAM: case OYSTER: case CHAIN: case DOOR:
                    r.add(new Acao("abrir " + nome, "abrir " + so));
                    if (i == GRATE && prop[GRATE] == 1) r.add(new Acao("trancar a grade", "trancar grade"));
                    break;
                case SNAKE: case DRAGON: case TROLL: case BEAR:
                    if (i == TROLL && prop[i] == 2 || i == DRAGON && prop[i] != 0 || i == BEAR && prop[i] == 3) continue;
                    if (i != BEAR || prop[i] == 0) r.add(new Acao("atacar " + nome, "atacar " + so));
                    if (toting(FOOD)) r.add(new Acao("alimentar " + nome, "alimentar " + so));
                    break;
                case TABLET: case MESSAGE:
                    r.add(new Acao("ler " + nome, "ler " + so));
                    break;
                default:
            }
            if (fixed[i] == 0) r.add(new Acao("pegar " + nome, "pegar " + so));
        }
        if (here(LAMP)) {
            r.add(prop[LAMP] == 1 ? new Acao("apagar a lanterna", "apagar lanterna") : new Acao("acender a lanterna", "acender lanterna"));
        }
        if (toting(BOTTLE)) {
            if (liq() == 0 && liqloc() != 0 && !escuro) r.add(new Acao("encher a garrafa", "encher garrafa"));
            if (liq() == WATER) r.add(new Acao("beber a água", "beber água"));
            if (liq() != 0) r.add(new Acao("derramar a garrafa", "derramar garrafa"));
        } else if (liqloc() == WATER && !escuro) {
            r.add(new Acao("beber água", "beber água"));
        }
        if (toting(MAGAZINE) && !escuro) r.add(new Acao("ler a revista", "ler revista"));
        if (toting(ROD) || toting(ROD2)) r.add(new Acao("sacudir a varinha", "sacudir varinha"));
        if (at(TROLL) && !escuro && prop[TROLL] != 2) {
            for (int i = 50; i <= CHAIN; i++) if (toting(i)) r.add(acao("jogar ", i));
        }
        for (int i = 1; i < OBJETOS; i++) if (toting(i) && NOME[i] != null) r.add(acao("largar ", i));
        return r;
    }

    private static Acao acao(String verbo, int i) {
        return new Acao(verbo + NOME[i], verbo + NOME[i].substring(NOME[i].indexOf(' ') + 1));
    }

    @Override protected void troca(Cofre c) {
        c.v("place", place);
        c.v("fixed", fixed);
        c.v("prop", prop);
        c.v("visited", visited);
        c.v("dloc", dloc);
        c.v("odloc", odloc);
        c.v("dseen", dseen);
        int[] n = {loc, newloc, oldloc, oldloc2, turns, dkill, holding, detail, limit, tally, tally2, clock, clock2, bonus,
                numdie, lmwarn, foobar, knfloc, dflag};
        c.v("numeros", n);
        int k = 0;
        loc = n[k++]; newloc = n[k++]; oldloc = n[k++]; oldloc2 = n[k++]; turns = n[k++]; dkill = n[k++]; holding = n[k++];
        detail = n[k++]; limit = n[k++]; tally = n[k++]; tally2 = n[k++]; clock = n[k++]; clock2 = n[k++]; bonus = n[k++];
        numdie = n[k++]; lmwarn = n[k++]; foobar = n[k++]; knfloc = n[k++]; dflag = n[k];
        boolean[] b = {gaveup, panic, closing, closed, wzdark, pistaLida, descrever, fim};
        c.v("marcas", b);
        gaveup = b[0]; panic = b[1]; closing = b[2]; closed = b[3]; wzdark = b[4]; pistaLida = b[5]; descrever = b[6]; fim = b[7];
        pergunta = c.s("pergunta", pergunta);
        if (loc < 0 || loc > LUGARES || newloc < 0 || newloc > LUGARES) throw new IllegalArgumentException("Lugar errado no jogo salvo.");
    }
}
