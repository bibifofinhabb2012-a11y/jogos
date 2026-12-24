package br.pokemonacessivel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static br.pokemonacessivel.JogoActivity.*;

/** O que cada gesto faz em cada momento do jogo, na tela com voz própria. */
final class ModoVoz implements TelaSonora.Jogo {
    private static final class Destino {
        String tipo, chave, nome, direcao;

        String rotulo() {
            return direcao.isEmpty() ? nome : nome + ", " + direcao;
        }
    }

    private static final int[] BITS = {CIMA, BAIXO, ESQUERDA, DIREITA};
    private static final String[] CAMERA = {"R", "V", "D", "G"}; // cursor do leitor, na mesma ordem

    private final JogoActivity j;
    private final TelaSonora tela;
    private final List<Destino> destinos = new ArrayList<>();
    private String modo = "", candidato = "", mapa = "", nomeMapa = "";
    private String batalha = ""; // "" quatro cantos, "golpes", "lutar" (Game Boy) ou "direto"
    private boolean explorando, menuAberto;
    private int andando; // bit de direção apertado agora

    ModoVoz(JogoActivity j, TelaSonora tela) {
        this.j = j;
        this.tela = tela;
    }

    /** ¤T momento, ¤M outros mapas, ¤I itens do menu do jogo. */
    void receber(String linha) {
        String[] c = linha.split("\t", -1);
        if (c[0].equals("¤M")) {
            outrosMapas(c);
            return;
        }
        if (c[0].equals("¤I")) {
            itensDoJogo(c);
            return;
        }
        if (c.length < 2) return;
        String novo = c[1];
        if (!novo.equals(modo) && !novo.equals(candidato) && !modo.isEmpty()) {
            candidato = novo; // só vale na segunda vez: telas de troca piscam
            return;
        }
        candidato = "";
        boolean mudou = !novo.equals(modo);
        String antes = mapa;
        modo = novo;
        if (novo.equals("mapa") || novo.equals("conversa") || novo.equals("menu")) {
            mapa = c.length > 2 ? c[2] : mapa;
            nomeMapa = c.length > 3 ? c[3] : nomeMapa;
        }
        if (novo.equals("mapa")) {
            destinos.clear();
            for (int i = 5; i < c.length; i++) {
                String[] d = c[i].split("\u001f", -1);
                if (d.length < 5) continue;
                Destino x = new Destino();
                x.tipo = d[0];
                x.chave = d[1];
                x.nome = d[2];
                x.direcao = d[4];
                destinos.add(x);
            }
        }
        if (mudou) {
            parar();
            batalha = "";
            if (!novo.equals("mapa")) explorando = false;
            if (novo.equals("batalha")) menuAberto = false;
            atualizar();
        } else if (!mapa.equals(antes)) {
            atualizar(); // só o nome do mapa no alto da tela
        }
    }

    private String visivel() {
        return menuAberto && modo.equals("mapa") ? "menu" : modo;
    }

    private void atualizar() {
        String v = visivel();
        if (v.equals("batalha") && batalha.equals("")) {
            tela.base("Batalha", quatro("Batalha", new String[]{"Lutar", "Mochila", "Pokémon", "Fugir"}));
        } else if (v.equals("batalha") && batalha.equals("golpes")) {
            TelaSonora.Lista l = quatro("Golpes", new String[]{"Golpe 1", "Golpe 2", "Golpe 3", "Golpe 4"});
            l.aoFocar = i -> moverNaGrade(i); // o leitor diz o nome do golpe sob o cursor
            tela.base("Golpes", l);
        } else if (explorando) {
            tela.base("Explorando", null);
        } else {
            tela.base(v.equals("mapa") ? "Mapa: " + nomeMapa : v.equals("conversa") ? "Conversa"
                    : v.equals("batalha") ? "Batalha" : v.equals("menu") ? "Menu" : "Jogo", null);
        }
    }

    private TelaSonora.Lista quatro(String titulo, String[] nomes) {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        boolean golpes = titulo.equals("Golpes");
        for (int i = 0; i < 4; i++) {
            int posicao = i;
            n.add(nomes[i]);
            f.add(() -> {
                if (golpes) {
                    moverNaGrade(posicao);
                    j.apertar(A);
                    batalha = "";
                } else {
                    // no Game Boy a mochila e a equipe trocam de lugar em relação ao Advance
                    moverNaGrade(!j.gba() && posicao == 1 ? 2 : !j.gba() && posicao == 2 ? 1 : posicao);
                    j.apertar(A);
                    batalha = posicao == 0 ? (j.gba() ? "golpes" : "lutar") : posicao == 3 ? "" : "direto";
                }
                atualizar();
            });
        }
        return new TelaSonora.Lista(titulo, n, f, 2);
    }

    /** O menu de batalha é uma grade de 2 por 2: vai ao canto e anda até a opção. */
    private void moverNaGrade(int posicao) {
        j.toque(CIMA);
        j.toque(ESQUERDA);
        if ((posicao & 1) != 0) j.toque(DIREITA);
        if ((posicao & 2) != 0) j.toque(BAIXO);
    }

    // ---- andar

    private void andar(int direcao) {
        int bit = BITS[direcao];
        if (bit == andando) return;
        parar();
        j.comando("parar");
        andando = bit;
        j.segurar(bit, true);
    }

    private void parar() {
        if (andando != 0) j.segurar(andando, false);
        andando = 0;
    }

    @Override
    public void joystick(int direcao) {
        if (direcao < 0) parar();
        else andar(direcao);
    }

    @Override
    public void arrastando(int direcao) {
        if (visivel().equals("mapa") && !explorando) andar(direcao);
        else if (modo.equals("livre")) andar(direcao);
    }

    @Override
    public void soltou() {
        parar();
    }

    // ---- gestos

    @Override
    public void deslizou(int dedos, int direcao) {
        if (dedos == 1) {
            if (explorando) j.comando(CAMERA[direcao]);
            else j.toque(BITS[direcao]);
            return;
        }
        if (dedos != 2) return;
        if (direcao == Gestos.CIMA) {
            j.toque(START);
            j.aviso("Start.");
            if (modo.equals("mapa")) {
                menuAberto = true;
                atualizar();
            }
        } else if (direcao == Gestos.BAIXO) {
            if (visivel().equals("mapa")) listaDeDestinos();
            else j.comando("itens");
        } else if (modo.equals("batalha")) {
            j.comando(direcao == Gestos.ESQUERDA ? "H" : "H shift");
        } else {
            j.comando(direcao == Gestos.ESQUERDA ? "J" : "L");
        }
    }

    @Override
    public void toque(int dedos) {
        if (dedos == 2) {
            voltarNoJogo();
        } else if (visivel().equals("mapa")) {
            j.comando("M");
        } else if (!modo.equals("batalha")) {
            j.comando("T");
        }
    }

    void voltarNoJogo() {
        if (explorando) {
            explorando = false;
            j.comando("F");
            j.aviso("Voltei ao personagem.");
            atualizar();
            return;
        }
        j.toque(B);
        if (modo.equals("mapa")) menuAberto = false;
        batalha = "";
        atualizar();
    }

    @Override
    public void duplo(int dedos) {
        if (dedos == 2) {
            j.comando("ir");
        } else if (explorando) {
            j.comando("F shift");
        } else {
            j.toque(A);
            if (batalha.equals("lutar")) { // golpe escolhido: voltam os quatro cantos
                batalha = "";
                atualizar();
            }
        }
    }

    @Override
    public void segurou(int dedos) {
        if (dedos != 1 || !visivel().equals("mapa") || explorando) return;
        explorando = true;
        j.comando("parar");
        j.comando("F"); // o cursor começa no personagem
        j.aviso("Explorando. Deslize para mover o cursor; toque com dois dedos para voltar.");
        atualizar();
    }

    // ---- listas

    private Set<String> favoritos() {
        return j.ajustes().p.getStringSet("fav_" + j.jogo(), new HashSet<>());
    }

    private void listaDeDestinos() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        List<Destino> naLista = new ArrayList<>();
        Set<String> fav = favoritos();
        for (Destino d : destinos) {
            if (!fav.contains(mapa + "|" + d.chave)) continue;
            n.add("Favorito: " + d.rotulo());
            naLista.add(d);
        }
        for (String[] grupo : new String[][]{{"warp", "connection"}, {"object"}, {"signpost"}}) {
            for (Destino d : destinos) {
                for (String t : grupo) {
                    if (!d.tipo.equals(t) || fav.contains(mapa + "|" + d.chave)) continue;
                    n.add(d.rotulo());
                    naLista.add(d);
                }
            }
        }
        for (Destino d : naLista) {
            f.add(() -> {
                j.comando("parar");
                j.comando("destino " + d.chave);
                j.comando("ir");
            });
        }
        n.add("Outro mapa");
        f.add(() -> j.comando("mapas"));
        n.add("Parar de andar");
        f.add(() -> j.comando("parar"));
        n.add("Mais opções");
        f.add(j::menu);
        TelaSonora.Lista l = new TelaSonora.Lista("Destinos em " + nomeMapa, n, f, 1);
        l.aoSegurar = i -> {
            if (i < naLista.size()) acoes(naLista.get(i));
        };
        tela.abrir(l);
    }

    private void acoes(Destino d) {
        boolean tem = favoritos().contains(mapa + "|" + d.chave);
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        n.add("Só ouvir o caminho");
        f.add(() -> {
            j.comando("destino " + d.chave);
            j.comando("P");
        });
        n.add(tem ? "Tirar dos favoritos" : "Favoritar");
        f.add(() -> {
            Set<String> s = new HashSet<>(favoritos());
            String k = mapa + "|" + d.chave;
            if (!s.remove(k)) s.add(k);
            j.ajustes().p.edit().putStringSet("fav_" + j.jogo(), s).apply();
            j.aviso(tem ? "Tirado dos favoritos." : "Favoritado.");
        });
        tela.abrir(new TelaSonora.Lista(d.nome, n, f, 1));
    }

    /** ¤I, linha do cursor e o texto de cada linha do menu que está na tela do jogo. */
    private void itensDoJogo(String[] c) {
        if (c.length < 3) {
            j.aviso("Não achei uma lista nesta tela. Deslize para mover o cursor.");
            return;
        }
        int cursor = Integer.parseInt(c[1]);
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        for (int i = 2; i < c.length; i++) {
            int passos = i - 2 - cursor;
            n.add(c[i]);
            f.add(() -> {
                for (int k = 0; k < Math.abs(passos); k++) j.toque(passos > 0 ? BAIXO : CIMA);
                j.toque(A);
            });
        }
        TelaSonora.Lista l = new TelaSonora.Lista("Itens da tela", n, f, 1);
        l.foco = cursor;
        l.pagina = cursor / 7;
        tela.abrir(l);
    }

    private void outrosMapas(String[] c) {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        for (int i = 1; i < c.length; i++) {
            String[] m = c[i].split("\u001f", -1);
            if (m.length < 2) continue;
            n.add(m[1]);
            f.add(() -> j.comando("irmapa " + m[0]));
        }
        if (n.isEmpty()) j.aviso("Ainda não conheço outros mapas. Entre e saia de lugares para eu aprender.");
        else tela.abrir(new TelaSonora.Lista("Ir para qual mapa?", n, f, 1));
    }
}
