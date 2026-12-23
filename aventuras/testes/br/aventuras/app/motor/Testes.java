package br.aventuras.app.motor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

/** Joga os dois jogos até o fim e confere regras, textos e jogo salvo. */
public final class Testes {
    private static int falhas, feitos;
    private static boolean mostra;

    public static void main(String[] a) {
        mostra = a.length > 0 && a[0].equals("-v");
        pirataMaximo();
        pirataRegras();
        colossalTextos();
        colossalRegras();
        colossalMaximo(a.length > 1 ? Integer.parseInt(a[1]) : 60);
        sanQuentin();
        partida();
        sons();
        roteiroProprio();
        roteirosLocais();
        tabuleiros();
        aleatorio("pirata");
        aleatorio("colossal");
        aleatorio("sanquentin");
        System.out.println(feitos + " conferências, " + falhas + " falhas.");
        System.exit(falhas == 0 ? 0 : 1);
    }

    private static void confere(boolean ok, String oque) {
        feitos++;
        if (ok) return;
        falhas++;
        System.out.println("FALHOU: " + oque);
    }

    private static String faz(Jogo j, String... comandos) {
        String r = "";
        for (String c : comandos) {
            r = j.comando(c).texto;
            if (mostra) System.out.println("> " + c + "\n" + r);
        }
        return r;
    }

    private static void contem(Jogo j, String comando, String esperado) {
        String r = faz(j, comando);
        confere(r.contains(esperado), "\"" + comando + "\" devia dizer \"" + esperado + "\" e disse \"" + r + "\"");
    }

    /** Salva, abre em outro jogo e devolve o aberto. */
    private static Jogo copia(Jogo j) {
        Cofre c = new Cofre();
        j.estado(c);
        Jogo n = Jogo.novo(j.id());
        n.estado(Cofre.de(c.texto()));
        Cofre d = new Cofre();
        n.estado(d);
        if (!d.texto().equals(c.texto())) confere(false, "jogo salvo de " + j.id() + " volta diferente");
        return n;
    }

    // ---------------------------------------------------------------- Pirata

    private static final String[] ATE_O_CAPITAO = {"abrir gaveta", "pegar livro", "ler o livro", "abrir a porta", "leste", "sul", "cima", "subir mastro",
            "pegar picareta", "descer", "norte", "bater na porta"};

    private static Jogo pirata(String... comandos) {
        Jogo j = Jogo.novo("pirata");
        j.inicia(7);
        faz(j, comandos);
        return j;
    }

    private static void pirataMaximo() {
        Jogo j = pirata(ATE_O_CAPITAO);
        confere(j.espera() == Jogo.Espera.NUMERO, "o capitão devia perguntar a longitude");
        String[] resto = {"29", "quarenta e cinco", "S", "D", "S", "O", "S", "olhar", "olhar", "olhar", "olhar", "comprar o alho com a bolsa de prata",
                "n", "l", "c", "s", "n", "o", "n", "n", "baixo", "l", "subir árvore", "pegar a chave", "descer", "w", "u", "o", "nadar", "b",
                "pegar caixa", "abrir caixa", "pegar baioneta", "c", "l", "l", "s", "l", "l", "n", "n", "s", "s", "n", "o", "l"};
        for (String c : resto) {
            faz(j, c);
            j = copia(j);
            confere(!j.acabou(), "o Pirata acabou cedo em \"" + c + "\"");
        }
        confere(j.lugar().equals("Caverna de morcegos"), "devia estar na caverna de morcegos, está em " + j.lugar());
        faz(j, "cavar com a picareta", "destrancar grade com picareta", "descer", "destrancar baú", "chave", "pegar moeda", "c", "o", "o", "s", "s", "o", "s");
        confere(j.pontos() == 145, "antes de voltar ao navio devia ter 145 pontos, tem " + j.pontos());
        faz(j, "sul");
        confere(j.acabou() && j.pontos() == 200, "o Pirata devia acabar com 200 pontos, acabou com " + j.pontos());
    }

    private static void pirataRegras() {
        Jogo j = pirata();
        contem(j, "leste", "A porta está fechada");
        contem(j, "abrir armário", "gaveta está agora aberta");
        contem(j, "xyz", "não conheço");
        contem(j, "config +entrour", "resumidas");
        contem(j, "olhar", "sua cabine");
        contem(j, "config -entrour", "detalhadas");
        faz(j, "abrir porta", "l", "s", "c", "o");
        contem(j, "subir no mastro", "vigia da gávea");
        contem(j, "descer mastro", "tombadilho central");
        faz(j, "s", "s");
        contem(j, "ler nota", "Jonny");
        contem(j, "procurar por Julius", "5 graus para oeste");
        contem(j, "destrancar baú", "não vejo o baú");
        // sem as coordenadas certas, o capitão mata no décimo comando
        j = pirata(ATE_O_CAPITAO);
        faz(j, "24", "45");
        contem(j, "bater na porta", "Não há resposta");
        for (int i = 0; i < 8; i++) faz(j, "olhar");
        confere(j.acabou(), "coordenadas erradas deviam acabar a partida");
        // partida nova depois disso começa do zero
        j = pirata("abrir porta", "l", "s", "s", "o", "s");
        contem(j, "pegar alho", "corta sua garganta");
        // descrições curtas não impedem o fim do jogo (no original impediam)
        j = pirata(ATE_O_CAPITAO);
        faz(j, "29", "45", "resumido", "s", "s", "n", "n", "s", "s", "n", "s");
        faz(j, "sul", "norte", "sul");
        contem(j, "sul", "Eu matarei você");
        // o saco volta para a mão depois de largado (no original não voltava)
        j = pirata(ATE_O_CAPITAO);
        faz(j, "29", "45", "olhar", "olhar", "olhar", "olhar", "olhar", "olhar", "olhar", "olhar", "olhar");
        contem(j, "largar bolsa", "Ok");
        contem(j, "pegar bolsa", "Ok");
    }

    // ---------------------------------------------------------------- Colossal

    private static void colossalTextos() {
        TextosColossal t = TextosColossal.pega();
        for (int i = 1; i <= 140; i++) {
            if (i != 31) confere(t.longos[i] != null && !t.longos[i].isEmpty() && t.curtos[i] != null && !t.curtos[i].isEmpty(), "falta o texto do lugar " + i);
            confere(t.mapa[i] != null, "falta o mapa do lugar " + i);
            for (int[] k : t.mapa[i]) {
                if (k[0] > 500) confere(t.mensagens[k[0] - 500] != null, "mensagem do mapa " + k[0]);
                else confere(k[0] <= 140 || k[0] >= 301 && k[0] <= 303, "destino errado no lugar " + i + ": " + k[0]);
            }
        }
        for (int i = 1; i <= 201; i++) confere(t.mensagens[i] != null, "falta a mensagem " + i);
        TreeSet<Integer> semPalavra = new TreeSet<>();
        for (int i = 1; i <= 140; i++) {
            for (int[] k : t.mapa[i]) if (k[1] != 1 && k[1] != 109 && palavra(k[1]) == null) semPalavra.add(k[1]);
        }
        confere(semPalavra.isEmpty(), "movimentos do mapa sem palavra: " + semPalavra);
    }

    private static String palavra(int codigo) {
        String melhor = null;
        for (Map.Entry<String, TreeSet<Integer>> e : TextosColossal.pega().palavras.entrySet()) {
            if (e.getValue().first() == codigo && (melhor == null || e.getKey().compareTo(melhor) < 0)) melhor = e.getKey();
        }
        return melhor;
    }

    private static Colossal colossal(long semente, String... comandos) {
        Colossal j = new Colossal();
        j.inicia(semente);
        faz(j, "sim");
        faz(j, comandos);
        return j;
    }

    private static void colossalRegras() {
        Colossal j = colossal(3, "entrar casa");
        confere(j.loc == 3, "\"entrar casa\" devia entrar na casa");
        contem(j, "listar", "não está levando nada");
        faz(j, "pegar a lanterna", "pegar chaves", "pegar garrafa", "pegar comida");
        contem(j, "i", "Lanterna de metal");
        contem(j, "beber água", "vazia");
        contem(j, "dizer oi", "Ok. Oi.");
        faz(j, "acender luz", "xyzzy");
        confere(j.loc == 11, "xyzzy devia levar à sala de escombros");
        faz(j, "dizer xizi");
        confere(j.loc == 3, "dizer a palavra mágica devia valer");
        faz(j, "sair", "a jusante");
        confere(j.loc == 4, "a jusante devia seguir o riacho, está em " + j.loc);
        faz(j, "jusante", "s");
        confere(j.loc == 8, "devia estar na grade");
        contem(j, "descer", "grade");
        contem(j, "abrir grade", "destrancada");
        faz(j, "descer", "volta", "o", "pegar gaiola", "voltar");
        confere(j.loc == 9, "voltar devia levar para baixo da grade, está em " + j.loc);
        contem(j, "debug", "Não conheço");
        contem(j, "ler", "o quê?");
        // o = oeste quando sozinho
        faz(j, "o");
        confere(j.loc == 10, "\"o\" devia ser oeste");
        // morrer larga tudo, inclusive as chaves (no original as chaves sumiam)
        j = colossal(3, "casa", "pegar chaves", "pegar lanterna", "acender lanterna", "xyzzy", "o", "o", "o", "descer", "o");
        contem(j, "frente", "Você não fez isto");
        confere(j.espera() == Jogo.Espera.SIM_NAO, "devia perguntar se quer reencarnar");
        faz(j, "talvez");
        confere(j.espera() == Jogo.Espera.SIM_NAO, "talvez não é resposta");
        faz(j, "sim");
        confere(j.loc == 3 && j.place[1] == 17 && j.place[2] == 1, "depois de reencarnar: lugar " + j.loc + ", chaves " + j.place[1]);
        contem(j, "abandonar", "abandonar");
        contem(j, "sim", "Pontuação");
        confere(j.acabou(), "abandonar devia acabar");
    }

    /** Joga sozinho: acha caminho pelo mapa e luta com os anões. */
    private static final class Robo {
        final Colossal j;
        final TextosColossal t = TextosColossal.pega();
        int passos;

        Robo(long semente) {
            j = colossal(semente);
        }

        void diz(String c) {
            if (++passos > 3000 || j.acabou()) throw new IllegalStateException("perdido em " + j.loc);
            faz(j, c);
            if (j.espera() == Jogo.Espera.SIM_NAO && !c.startsWith("atacar dra")) throw new IllegalStateException("morreu em " + j.loc);
        }

        void luta() {
            for (int k = 0; k < 60; k++) {
                boolean anao = false;
                for (int i = 1; i <= 5; i++) anao |= j.dloc[i] == j.loc && j.dseen[i];
                if (j.dflag >= 2 && j.place[28] == j.loc && j.fixed[28] == 0 && j.holding < 7) diz("pegar machado");
                else if (anao && j.dflag >= 2 && j.place[28] == -1) diz("jogar machado");
                else return;
            }
        }

        void vai(int destino, int... evitar) {
            for (int k = 0; k < 400 && j.loc != destino; k++) {
                luta();
                String p = passo(destino, evitar);
                if (p == null) throw new IllegalStateException("sem caminho de " + j.loc + " para " + destino);
                diz(p);
            }
            if (j.loc != destino) throw new IllegalStateException("não chegou a " + destino);
            luta();
        }

        /** Busca em largura pelo estado atual das portas, pontes e objetos. */
        String passo(int destino, int... evitar) {
            Map<Integer, String> primeiro = new HashMap<>();
            ArrayDeque<Integer> fila = new ArrayDeque<>();
            fila.add(j.loc);
            primeiro.put(j.loc, "");
            while (!fila.isEmpty()) {
                int l = fila.poll();
                TreeSet<Integer> movs = new TreeSet<>();
                for (int[] k : t.mapa[l]) if (k[1] != 1) movs.add(k[1]);
                for (int m : movs) {
                    if (palavra(m) == null) continue;
                    int d = destino(l, m, 0);
                    if (d <= 0 || primeiro.containsKey(d)) continue;
                    boolean fora = false;
                    for (int e : evitar) fora |= e == d;
                    if (fora) continue;
                    primeiro.put(d, l == j.loc ? palavra(m) : primeiro.get(l));
                    if (d == destino) return primeiro.get(d);
                    fila.add(d);
                }
            }
            return null;
        }

        int destino(int l, int m, int nivel) {
            boolean pegou = false;
            for (int[] k : t.mapa[l]) {
                if (k[1] != 1 && k[1] != m && !pegou) continue;
                pegou = true;
                int c = k[2], o = c % 100;
                if (c > 0 && c < 100) {
                    // caminho incerto: só serve no labirinto do Witt, tratado à parte
                    continue;
                }
                boolean ok = c < 100 || c / 100 == 1 && (o == 0 || j.place[o] == -1)
                        || c / 100 == 2 && (j.place[o] == -1 || j.place[o] == l || j.fixed[o] == l) || c >= 300 && j.prop[o] != c / 100 - 3;
                if (!ok) continue;
                int d = k[0];
                if (d == 301) return j.holding == 0 || j.holding == 1 && j.place[59] == -1 ? 199 - l : 0;
                if (d == 303) return j.prop[33] == 1 ? 0 : l == 117 ? 122 : 117;
                if (d > 140) return 0;
                if (j.cond[d] == 2) return nivel > 3 ? 0 : destino(d, 1, nivel + 1);
                return d;
            }
            return 0;
        }

        void pega(String o, int n) {
            for (int k = 0; k < 30 && j.place[n] != -1; k++) {
                luta();
                if (j.place[n] == 114 && n >= 50 && j.loc != 114) return; // o pirata levou
                if (j.place[n] != j.loc) throw new IllegalStateException(o + " não está em " + j.loc + ", está em " + j.place[n]);
                diz("pegar " + o);
            }
            if (j.place[n] != -1) throw new IllegalStateException("não pegou " + o);
        }

        /** Vai buscar onde estiver, mesmo que o pirata leve de novo. */
        void busca(int n) {
            for (int k = 0; k < 12 && j.place[n] != -1; k++) {
                if (j.place[n] <= 0) throw new IllegalStateException(NOMES.get(n) + " sumiu");
                vai(j.place[n]);
                if (j.place[n] == j.loc) pega(NOMES.get(n), n);
            }
        }

        void larga(int n) {
            if (j.place[n] == -1) diz("largar " + NOMES.get(n));
        }

        void largaTudo() {
            for (int i = 1; i < 100; i++) if (NOMES.containsKey(i)) larga(i);
        }

        /** Guarda na casa tudo que é tesouro. */
        void guarda() {
            vai(3);
            for (int i = 50; i <= 64; i++) if (i != 58 || j.place[10] == 3) larga(i);
        }

        void joga() {
            vai(3);
            busca(2);
            busca(1);
            diz("acender lanterna");
            vai(8);
            diz("abrir grade");
            larga(1);
            busca(4);
            busca(8);
            busca(5);
            vai(19);
            diz("largar pássaro");
            confere(j.prop[11] == -1, "o pássaro devia espantar a serpente");
            larga(4);
            vai(17);
            diz("sacudir varinha");
            larga(5);
            for (int o : new int[]{51, 50, 53}) busca(o);
            guarda();
            for (int o : new int[]{54, 52}) busca(o);
            guarda();
            // pirâmide: entra e sai pela palavra, com a lanterna
            vai(33);
            diz("codorniz");
            busca(60);
            vai(100);
            diz("codorniz");
            guarda();
            // esmeralda: só passa pelo túnel de mãos vazias
            vai(99);
            largaTudo();
            diz("leste");
            pega("esmeralda", 59);
            for (int k = 0; k < 9 && j.loc != 99; k++) diz("oeste");
            confere(j.loc == 99, "devia sair do quarto da codorniz só com a esmeralda");
            busca(2);
            if (j.place[28] == j.loc) busca(28);
            guarda();
            // pé de feijão, porta enferrujada
            busca(20);
            vai(25);
            diz("regar planta");
            vai(38);
            diz("encher garrafa");
            vai(25);
            diz("regar planta");
            vai(24);
            diz("encher garrafa");
            vai(94);
            diz("derramar garrafa");
            confere(j.prop[9] == 1, "o óleo devia soltar a porta");
            larga(20);
            busca(57);
            for (int k = 0; k < 9 && j.place[61] == 0; k++) {
                busca(57);
                vai(103);
                diz("abrir molusco");
            }
            busca(61);
            guarda();
            busca(10);
            vai(3);
            larga(10);
            busca(58);
            guarda();
            confere(j.prop[58] == 0 && j.fixed[58] == 0, "o vaso devia ficar inteiro no travesseiro");
            vai(119);
            diz("atacar dragão");
            diz("sim");
            busca(62);
            guarda();
            // ponte do gigante, urso, corrente e especiarias
            busca(19);
            busca(1);
            busca(56);
            vai(117);
            diz("jogar ovos");
            vai(130);
            diz("alimentar urso");
            diz("abrir corrente");
            diz("pegar urso");
            pega("corrente", 64);
            larga(1);
            busca(63);
            vai(122);
            for (int k = 0; k < 9 && j.place[33] != 117; k++) diz("sudoeste");
            diz("largar urso");
            confere(j.prop[33] == 2, "o urso devia espantar o gigante");
            vai(117);
            diz("fra");
            diz("fru");
            diz("fri");
            diz("fro");
            confere(j.place[56] == 92, "os ovos deviam voltar");
            guarda();
            busca(56);
            guarda();
            // o que o pirata levou, e o baú dele
            for (int k = 0; k < 400 && j.place[55] == 0; k++) vai(j.loc == 60 ? 61 : 60);
            for (int k = 0; k < 20; k++) {
                boolean falta = false;
                for (int i = 50; i <= 64; i++) {
                    if (j.place[i] == 3) continue;
                    falta = true;
                    if (j.holding < 7) busca(i);
                }
                if (!falta) break;
                guarda();
            }
            busca(16);
            vai(106);
            diz("leste");
            larga(16);
            for (int k = 0; k < 400 && j.loc == 108; k++) {
                luta();
                diz("leste");
            }
            for (int k = 0; k < 200 && !j.closed; k++) {
                luta();
                diz(j.loc == 60 ? "oeste" : j.loc == 61 ? "leste" : passo(60));
            }
            confere(j.closed && j.loc == 115, "a caverna devia fechar");
            diz("sudoeste");
            diz("pegar varinha");
            diz("nordeste");
            diz("largar varinha");
            diz("sudoeste");
            diz("explodir");
        }
    }

    // ---------------------------------------------------------------- San Quentin

    /** Anda pelo caminho mais curto; o guarda pode atrapalhar, e aí a volta recalcula. */
    private static boolean vai(SanQuentin j, int destino) {
        for (int n = 0; n < 60 && !j.acabou(); n++) {
            if (j.lugar == destino) return true;
            int[] de = new int[25];
            char[] por = new char[25];
            List<Integer> fila = new ArrayList<>(Arrays.asList(j.lugar));
            for (int i = 0; i < fila.size() && por[destino] == 0; i++) {
                int l = fila.get(i), antes = j.lugar;
                j.lugar = l;
                String s = l == 12 && !j.lanternaAcesa ? "NSO" : j.saidas();
                j.lugar = antes;
                for (char d : s.toCharArray()) {
                    int v = l + (d == 'N' ? -6 : d == 'S' ? 6 : d == 'L' ? 1 : -1);
                    if (v == antes || por[v] != 0 || (v == 15 && j.lanternaAcesa)) continue;
                    por[v] = d;
                    de[v] = l;
                    fila.add(v);
                }
            }
            if (por[destino] == 0) return false;
            int v = destino;
            while (de[v] != j.lugar) v = de[v];
            j.comando(String.valueOf(por[v]));
        }
        return j.lugar == destino;
    }

    private static boolean busca(SanQuentin j, int o, String nome) {
        for (int n = 0; n < 6 && !j.acabou() && j.onde[o] != SanQuentin.COM_VOCE; n++) {
            if (j.onde[o] <= 0 || !vai(j, j.onde[o])) return false;
            j.comando("pegar " + nome);
        }
        return j.onde[o] == SanQuentin.COM_VOCE;
    }

    private static boolean foge(SanQuentin j) {
        if (!busca(j, SanQuentin.SERRA, "serra")) return false;
        j.comando("serrar");
        j.comando("largar serra");
        if (!j.celaAberta) return false;
        if (!busca(j, SanQuentin.UNIFORME, "uniforme") || !busca(j, SanQuentin.LANTERNA, "lanterna")) return false;
        if (!busca(j, SanQuentin.CHAVE, "a chave")) return false;
        if (j.lugar == 15) j.comando("n");
        j.comando("acender lanterna");
        if (j.lugar != 12 && !vai(j, 12)) return false;
        j.comando("s");
        if (j.lugar == 18) j.comando("s");
        if (j.lugar != 24 || j.onde[SanQuentin.CHAVE] != SanQuentin.COM_VOCE) return false;
        j.comando("abrir");
        return j.acabou();
    }

    private static void sanQuentin() {
        int livres = 0;
        for (int s = 1; s <= 100; s++) {
            SanQuentin j = new SanQuentin();
            j.inicia(s);
            if (foge(j) && j.comando("olhar").texto.contains("acabou") && !j.lugar().isEmpty()) livres++;
        }
        confere(livres > 20, "San Quentin: o robô só fugiu em " + livres + " de 100 partidas");
        System.out.println("San Quentin: " + livres + " fugas em 100 partidas do robô.");
        SanQuentin j = new SanQuentin();
        j.inicia(3);
        contem(j, "leste", "cabeçadas");
        contem(j, "pegar serra", "você pegou a serra");
        contem(j, "serrar", "A cela está aberta");
        contem(j, "i", "serra");
        contem(j, "pegar banana", "Não sei o que é banana");
        contem(j, "ir para o leste", "Corredor".toLowerCase());
        copia(j);
    }

    private static final Map<Integer, String> NOMES = new HashMap<>();

    static {
        String[] n = {"ouro", "diamantes", "prata", "jóias", "moedas", "baú", "ovos", "tridente", "vaso", "esmeralda", "pirâmide", "pérola", "tapete", "especiarias", "corrente"};
        for (int i = 0; i < n.length; i++) NOMES.put(50 + i, n[i]);
        String[] m = {"1 chaves", "2 lanterna", "4 gaiola", "5 varinha", "8 pássaro", "10 travesseiro", "16 revista", "19 comida", "20 garrafa", "28 machado"};
        for (String x : m) NOMES.put(Integer.parseInt(x.split(" ")[0]), x.split(" ")[1]);
    }

    private static void colossalMaximo(int sementes) {
        int maximo = 0, quantos = 0;
        Map<String, Integer> motivos = new HashMap<>();
        for (int s = 1; s <= sementes; s++) {
            Robo r = new Robo(s);
            try {
                r.joga();
            } catch (IllegalStateException e) {
                motivos.merge(e.getMessage(), 1, Integer::sum);
                continue;
            }
            confere(r.j.acabou(), "a explosão devia acabar a partida, semente " + s);
            maximo = Math.max(maximo, r.j.pontos());
            if (r.j.pontos() == 350) quantos++;
            else motivos.merge(r.j.pontos() + " pontos", 1, Integer::sum);
        }
        System.out.println("Colossal: " + quantos + " de " + sementes + " partidas do robô com 350 pontos. Outras: " + motivos);
        confere(maximo == 350, "o Colossal devia chegar a 350 pontos, chegou a " + maximo);
    }

    /** Roteiro inventado aqui, que passa por toda a linguagem. */
    private static void roteiroProprio() {
        String t = String.join("\r\n",
                "* teste", "randomiza", "k := 2", "seja $nome \"Ana\"", "abre #1 \"c:\\pasta\\lista.txt\"", "enquanto l <> \"fim\"", "  lê #1 l", "  checa c",
                "  se c = 0 e l <> \"fim\" escreve \"li \" l", "fim enquanto", "fecha #1", "Mostra (\"@um\", 3)", "seja $cores = [\"azul\", \"verde\"]",
                "seja $cores[] \"rosa\"", "ordena $cores", "escreve lista $cores", "escreve |$cores| \" cores, \", $cores[1]", "repete i 3", "se i = 2", "escreve \"dois\"",
                "senão", "escreve i&", "fim se", "fim repete", "escreve", "seja x k * (3 + 1) - 1", "escreve \"x=\" x", "seja p \"a9\"", "soma p 1", "escreve p",
                "@volta", "escreve", "escreve \"Se quiser sair, tecle 1.\"", "escreve \"Se prefere ficar, tecle 2.\"", "le o &", "se o = \"1\" desvia @fora", "se o = \"2\" chama @fica",
                "se o = \"#0#59\" chama @fica", "desvia @volta", "@fica", "escreve \"ficou\"", "retorna", "@fora", "escreve \"Seu nome?\"", "lê n",
                "se n = \"bia\" ou n = \"lia\" escreve \"oi \" n", "Pula ()", "escreve \"não chega aqui\"", "@depois", "abre #2 \"novo.txt\" &", "escreve #2 \"guardado\"",
                "fecha #2", "abre #2 \"novo.txt\"", "le #2 a", "escreve a", "termina \"acabou\"",
                "função Mostra (texto, vezes)", "escreve texto \" \" vezes", "fim função", "função Pula ()", "desvia @depois", "fim função");
        java.util.Map<String, String> arq = new java.util.HashMap<>();
        arq.put("Lista.txt", "a\r\nb\r\nfim\r\n");
        Roteiro.biblioteca = i -> new Roteiro(i, "Teste", "teste.pro", t, arq);
        Partida p = Partida.nova("roteiro-teste", 3);
        String r = p.ultima();
        confere(r.contains("li a\nli b\n@um 3\nazul\nrosa\nverde\n3 cores,  rosa\n1dois\n3\nx=7\na10"), "roteiro próprio começou errado:\n" + r);
        List<Acao> a = p.jogo.acoes();
        confere(a.size() == 3 && a.get(0).rotulo.equals("1, Se quiser sair") && a.get(1).rotulo.equals("2, Se prefere ficar"), "nomes das teclas: " + rotulos(a));
        confere(p.comando("prefere ficar").texto.startsWith("ficou"), "voz por trecho da opção");
        confere(p.comando("abacate").texto.startsWith("Não entendi"), "palavra desconhecida não vai ao roteiro");
        p = Partida.abre(p.salva());
        p.comando("um");
        confere(p.jogo.espera() == Jogo.Espera.TEXTO, "devia pedir o nome");
        r = p.comando("Lia").texto;
        confere(r.equals("oi Lia\nguardado\nacabou") && p.jogo.acabou(), "fim do roteiro próprio: " + r);
        Roteiro q = new Roteiro("roteiro-x", "x", "x.pro", "escreve \"oi\"\ndesvia @nada", arq);
        confere(q.inicia(1).texto.contains("não existe o rótulo @nada") && q.acabou() && q.desviosPerdidos().size() == 1, "erro do roteiro explicado");
        q = new Roteiro("roteiro-x", "x", "x.pro", "@a\ndesvia @a", arq);
        confere(q.inicia(1).texto.contains("dando voltas"), "laço sem fim é interrompido");
    }

    private static String rotulos(List<Acao> l) {
        StringBuilder s = new StringBuilder();
        for (Acao a : l) s.append(a.comando).append('=').append(a.rotulo).append(" | ");
        return s.toString();
    }

    /** Os roteiros de outras pessoas não vão para o repositório; o teste roda se estiverem na pasta local. */
    private static void roteirosLocais() {
        java.nio.file.Path base = java.nio.file.Paths.get(System.getProperty("roteiros", ""));
        if (!java.nio.file.Files.exists(base.resolve("indice.txt"))) {
            System.out.println("Roteiros locais: não estão aqui, teste pulado.");
            return;
        }
        try {
            for (String l : java.nio.file.Files.readAllLines(base.resolve("indice.txt"))) {
                String[] c = l.split(";");
                java.util.Map<String, String> arq = new java.util.HashMap<>();
                try (java.util.stream.Stream<java.nio.file.Path> fs = java.nio.file.Files.list(base.resolve(c[0]))) {
                    for (java.nio.file.Path f : (Iterable<java.nio.file.Path>) fs::iterator) arq.put(f.getFileName().toString(), new String(java.nio.file.Files.readAllBytes(f), "windows-1252"));
                }
                Roteiro.biblioteca = i -> new Roteiro(i, c[2], c[1], arq.get(c[1]), arq);
                Roteiro r = (Roteiro) Jogo.novo("roteiro-" + c[0]);
                confere(r.desviosPerdidos().isEmpty(), c[0] + ": desvios perdidos " + r.desviosPerdidos());
                long t0 = System.nanoTime();
                if (r.aventura()) percorre(c[0]);
                long t1 = System.nanoTime();
                sorteia(c[0]);
                System.out.println(c[0] + ": " + (t1 - t0) / 1000000 + " e " + (System.nanoTime() - t1) / 1000000 + " ms");
            }
        } catch (java.io.IOException e) {
            confere(false, "roteiros locais: " + e);
        }
    }

    /** Busca em largura por todas as escolhas: quantos finais se alcançam e qual o caminho da vitória. */
    private static void percorre(String id) {
        ArrayDeque<String[]> fila = new ArrayDeque<>();
        java.util.Set<String> vistos = new java.util.HashSet<>(), partes = new TreeSet<>();
        java.util.Map<String, String> finais = new java.util.TreeMap<>();
        java.util.Map<String, Boolean> possiveis = null;
        fila.add(new String[]{Partida.nova("roteiro-" + id, 1).salva(), ""});
        while (!fila.isEmpty()) {
            String[] n = fila.poll();
            Partida p = Partida.abre(n[0]);
            Roteiro r = (Roteiro) p.jogo;
            possiveis = r.finais();
            for (Acao a : r.acoes()) {
                Partida q = Partida.abre(n[0]);
                Resposta x = q.comando(a.comando);
                Roteiro k = (Roteiro) q.jogo;
                confere(!x.texto.contains("O roteiro parou") && !x.texto.contains("Erro!"), id + ", " + n[1] + a.comando + ": " + x.texto.replaceAll("(?s).*(O roteiro parou.*)", "$1"));
                if (!k.parte().isEmpty()) partes.add(k.parte());
                if (!k.finalAgora().isEmpty()) {
                    finais.putIfAbsent(k.finalAgora(), n[1] + a.comando);
                    continue;
                }
                if (k.acabou()) continue;
                String salvo = q.salva();
                Cofre c = Cofre.de(salvo);
                String marca = c.s("atual", "") + " " + salvo.matches("(?s).*\nvisitadas\\.\\d+=9\n.*") + salvo.matches("(?s).*\nvisitadas\\.\\d+=45\n.*");
                if (vistos.add(marca)) fila.add(new String[]{salvo, n[1] + a.comando + " "});
            }
        }
        boolean venceu = false;
        for (String f : finais.keySet()) venceu |= possiveis.get(f);
        confere(venceu, id + ": nenhum final vencedor alcançado");
        System.out.println(id + ": " + finais.size() + " de " + possiveis.size() + " finais alcançados " + finais);
    }

    private static void sorteia(String id) {
        Random d = new Random(4);
        for (int v = 0; v < 12; v++) {
            Partida p = Partida.nova("roteiro-" + id, v + 1);
            for (int k = 0; k < 150 && !p.jogo.acabou(); k++) {
                List<Acao> a = p.jogo.acoes();
                a.removeIf(x -> x.comando.equals("#27"));
                String c = p.jogo.espera() == Jogo.Espera.TEXTO ? String.valueOf(2 + d.nextInt(4)) : a.isEmpty() ? "" : a.get(d.nextInt(a.size())).comando;
                if (k % 40 == 7) p = Partida.abre(p.salva());
                Resposta r = p.comando(c);
                confere(!r.texto.contains("O roteiro parou") && !r.texto.contains("Não entendi"), id + " com \"" + c + "\": " + r.texto);
                for (Acao x : p.jogo.acoes()) confere(!x.rotulo.startsWith("Tecla"), id + ": tecla sem nome, " + x.rotulo);
                if (System.getProperty("mostra", "").equals(id) && v == 0 && k < 25) System.out.println("> " + c + "\n" + r.texto + "\n  [" + rotulos(p.jogo.acoes()) + "]");
            }
        }
    }

    private static void tabuleiros() {
        Soma15 s = (Soma15) Tabuleiro.novo("soma15");
        int[] alvo = {2, 7, 6, 9, 5, 1, 4, 3, 8};
        for (int i = 0; i < 9; i++) {
            int k = i;
            while (s.casas[k] != alvo[i]) k++;
            if (k == i) continue;
            s.toca(i);
            s.toca(k);
        }
        confere(s.venceu() && s.situacao().contains("Vitória"), "soma 15 resolvida");
        s.desfaz();
        confere(!s.venceu(), "soma 15 desfeita");
        Resta1 r = (Resta1) Tabuleiro.novo("resta1");
        String antes = r.salva();
        r.toca(16);
        confere(r.toca(24).startsWith("Não vale") && r.salva().equals(antes), "diagonal não mexe no tabuleiro");
        confere(r.toca(22).startsWith("Peça escolhida") && r.toca(24).startsWith("Pulou") && r.casas[23] == 0, "primeira jogada");
        r.desfaz();
        confere(r.salva().equals(antes), "resta 1 desfeito");
        confere(resolve(r, new java.util.HashSet<>()) && r.venceu(), "resta 1 resolvido");
        Tabuleiro q = Tabuleiro.novo("resta1");
        q.abre(r.salva());
        confere(q.salva().equals(r.salva()), "resta 1 salvo e aberto");
    }

    private static boolean resolve(Resta1 r, java.util.Set<String> ruins) {
        if (r.venceu()) return true;
        String marca = Arrays.toString(r.casas);
        if (!ruins.add(marca)) return false;
        for (int c = 0; c < 49; c++) {
            if (r.casas[c] != 1) continue;
            for (int d : new int[]{-14, -2, 2, 14}) {
                int p = c + d;
                if (p < 0 || p >= 49 || r.casas[c] != 1 || !r.existe(p) || r.casas[p] != 0) continue;
                r.escolhida = -1;
                r.toca(c);
                if (!r.toca(p).startsWith("Pulou")) continue;
                if (resolve(r, ruins)) return true;
                r.desfaz();
            }
        }
        return false;
    }

    private static void partida() {
        for (String id : new String[]{"pirata", "colossal"}) {
            Partida p = Partida.nova(id, 9);
            p.comando("não");
            p.comando("abrir \\ porta = \n x");
            p.comando("olhar");
            Partida q = Partida.abre(p.salva());
            confere(q.salva().equals(p.salva()) && q.ultima().equals(p.ultima()) && q.mensagens().equals(p.mensagens()), "partida de " + id + " volta diferente");
            boolean recusou = false;
            try {
                Partida.abre(p.salva().substring(0, 300));
            } catch (IllegalArgumentException e) {
                recusou = true;
            }
            confere(recusou, "arquivo cortado de " + id + " devia ser recusado");
        }
    }

    /** Todo som e todo ambiente que os motores pedem existe e não estoura. */
    private static void sons() {
        TreeSet<String> pedidos = new TreeSet<>();
        for (String f : new String[]{"Pirata", "Colossal"}) {
            try {
                String t = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("fonte"), f + ".java")), "UTF-8");
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:som\\(|return |\\? |: )\"([a-z_]+)\"").matcher(t);
                while (m.find()) if (!Arrays.asList("pirata", "colossal", "zero", "nada", "alho", "saco").contains(m.group(1))) pedidos.add(m.group(1));
            } catch (java.io.IOException e) {
                confere(false, "não li a fonte: " + e);
            }
        }
        for (String n : pedidos) {
            boolean amb = Arrays.asList(Sintetizador.AMBIENTES).contains(n), efe = Arrays.asList(Sintetizador.EFEITOS).contains(n);
            confere(amb || efe, "falta o som \"" + n + "\"");
        }
        for (String n : Sintetizador.AMBIENTES) confereSom(n, Sintetizador.ambiente(n), n.equals("silencio"));
        for (String n : Sintetizador.EFEITOS) confereSom(n, Sintetizador.efeito(n), false);
        for (int i = 1; i <= 140; i++) confereSom("sala " + i, Sintetizador.sala(i), false);
    }

    private static void confereSom(String nome, short[] s, boolean mudo) {
        double soma = 0;
        int pico = 0;
        for (short v : s) {
            soma += (double) v * v;
            pico = Math.max(pico, Math.abs(v));
        }
        double rms = Math.sqrt(soma / Math.max(1, s.length));
        confere(mudo || s.length > 500 && rms > 250 && pico < 32000, "som " + nome + ": tamanho " + s.length + ", volume " + (int) rms + ", pico " + pico);
    }

    /** Milhares de comandos ao acaso: nada pode travar, e o jogo salvo tem de continuar igual. */
    private static void aleatorio(String id) {
        java.util.Random r = new java.util.Random(5);
        List<String> soltas = new ArrayList<>(Arrays.asList("n", "s", "l", "o", "c", "b", "ne", "no", "se", "so", "olhar", "i", "voltar", "sim", "não", "29", "45",
                "pontos", "nadar", "", "?", "cavar", "chave", "picareta"));
        if (id.equals("colossal")) soltas.addAll(TextosColossal.pega().palavras.keySet());
        String[] lista = soltas.toArray(new String[0]);
        for (int p = 0; p < 300; p++) {
            Jogo j = Jogo.novo(id);
            j.inicia(p + 1);
            for (int k = 0; k < 400 && !j.acabou(); k++) {
                List<Acao> a = j.acoes();
                String c = !a.isEmpty() && r.nextInt(3) == 0 ? a.get(r.nextInt(a.size())).comando : lista[r.nextInt(lista.length)];
                if (r.nextInt(4) == 0) c += " " + lista[r.nextInt(lista.length)];
                try {
                    Jogo antes = copia(j);
                    Resposta x = j.comando(c), y = antes.comando(c);
                    if (!x.texto.equals(y.texto)) confere(false, id + ": \"" + c + "\" muda depois de salvar");
                    if (x.texto.isEmpty()) confere(false, id + ": \"" + c + "\" sem resposta em " + j.lugar());
                    if (j.lugar().isEmpty()) confere(false, id + ": lugar sem nome");
                    for (Acao acao : j.acoes()) {
                        String t = copia(j).comando(acao.comando).texto;
                        if (t.contains("Não conheço") || t.contains("não conheço")) confere(false, id + ": ação que o jogo não entende: " + acao.comando);
                    }
                } catch (RuntimeException e) {
                    confere(false, id + ": \"" + c + "\" quebrou em " + j.lugar() + ": " + e);
                    if (mostra) e.printStackTrace();
                    break;
                }
            }
        }
        confere(true, id);
    }
}
