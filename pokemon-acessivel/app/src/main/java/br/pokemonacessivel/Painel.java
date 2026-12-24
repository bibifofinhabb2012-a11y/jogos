package br.pokemonacessivel;

import android.app.AlertDialog;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static br.pokemonacessivel.JogoActivity.*;

/** A tela por momentos: muda conforme o jogo está no mapa, numa conversa, num menu ou numa batalha. */
final class Painel {
    private static final class Destino {
        String tipo, chave, nome, direcao;

        String rotulo() {
            return direcao.isEmpty() ? nome : nome + ", " + direcao;
        }
    }

    private final JogoActivity j;
    private final LinearLayout corpo;
    final ScrollView vista;
    private final TextView titulo;
    private final List<Destino> destinos = new ArrayList<>();
    private final List<Button> botoesDestino = new ArrayList<>();
    private final List<Destino> naTela = new ArrayList<>();
    private String modo = "", candidato = "", mapa = "", nomeMapa = "", assinatura = "";
    private boolean menuAberto; // o menu do Advance não é detectado sozinho

    Painel(JogoActivity j) {
        this.j = j;
        LinearLayout tudo = new LinearLayout(j);
        tudo.setOrientation(LinearLayout.VERTICAL);
        titulo = cabecalho("Carregando.");
        tudo.addView(titulo);
        corpo = new LinearLayout(j);
        corpo.setOrientation(LinearLayout.VERTICAL);
        tudo.addView(corpo);
        vista = new ScrollView(j);
        vista.addView(tudo);
    }

    /** Botões que nunca mudam de lugar, para o foco do TalkBack não se perder. */
    LinearLayout barra() {
        LinearLayout barra = new LinearLayout(j);
        barra.setOrientation(LinearLayout.VERTICAL);
        j.linha(barra, j.tecla("A, confirmar", A), j.tecla("B, voltar", B));
        Button repetir = botao("Repetir", Visual.VERDE, j::repetir);
        j.acoesDoRepetir(repetir);
        j.linha(barra, botao("Resumo", Visual.VERDE, this::resumo), repetir, botao("Mais opções", Visual.VERDE, j::menu));
        return barra;
    }

    /** Resposta do núcleo: ¤T momento, mapa, nome, posição e destinos. */
    void receber(String linha) {
        String[] c = linha.split("\t", -1);
        if (c[0].equals("¤M")) {
            outrosMapas(c);
            return;
        }
        if (c.length < 2) return;
        String novo = c[1];
        // um momento só vale quando aparece duas vezes: telas de troca piscam
        if (!novo.equals(modo) && !novo.equals(candidato) && !modo.isEmpty()) {
            candidato = novo;
            return;
        }
        candidato = "";
        if (novo.equals("batalha")) menuAberto = false;
        modo = novo;
        mapa = c.length > 2 ? c[2] : "";
        nomeMapa = c.length > 3 ? c[3] : "";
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
        atualizar();
    }

    private String visivel() {
        return menuAberto && !modo.equals("batalha") ? "menu" : modo;
    }

    private void atualizar() {
        String v = visivel();
        StringBuilder s = new StringBuilder(v).append(mapa).append(favoritos().hashCode());
        if (v.equals("mapa")) for (Destino d : destinos) s.append(d.chave).append(d.nome);
        if (s.toString().equals(assinatura)) {
            // só a distância mudou: troca o texto sem refazer a lista
            for (int i = 0; i < botoesDestino.size(); i++) {
                for (Destino d : destinos) {
                    if (d.chave.equals(naTela.get(i).chave) && !botoesDestino.get(i).getText().toString().equals(d.rotulo())) {
                        botoesDestino.get(i).setText(d.rotulo());
                    }
                }
            }
            return;
        }
        assinatura = s.toString();
        corpo.removeAllViews();
        botoesDestino.clear();
        naTela.clear();
        switch (v) {
            case "mapa": noMapa(); break;
            case "conversa": naConversa(); break;
            case "batalha": naBatalha(); break;
            case "menu": noMenu(); break;
            default: livre();
        }
    }

    private void noMapa() {
        titulo.setText("Mapa: " + nomeMapa);
        j.linha(corpo, botao("Parar", Visual.VERMELHO, () -> j.comando("parar")),
                botao("Abrir menu", Visual.AZUL, () -> {
                    j.apertar(START);
                    menuAberto = true;
                    atualizar();
                }),
                botao("Outro mapa", Visual.AZUL, () -> j.comando("mapas")));
        setas();
        Set<String> fav = favoritos();
        List<Destino> favoritos = new ArrayList<>();
        for (Destino d : destinos) if (fav.contains(mapa + "|" + d.chave)) favoritos.add(d);
        grupo("Favoritos", favoritos);
        grupo("Saídas", doTipo("warp", "connection"));
        grupo("Pessoas e objetos", doTipo("object"));
        grupo("Placas", doTipo("signpost"));
        if (destinos.isEmpty()) corpo.addView(cabecalho("Nenhum destino à vista."));
    }

    private List<Destino> doTipo(String... tipos) {
        List<Destino> l = new ArrayList<>();
        for (Destino d : destinos) for (String t : tipos) if (d.tipo.equals(t)) l.add(d);
        return l;
    }

    private void grupo(String nome, List<Destino> lista) {
        if (lista.isEmpty()) return;
        corpo.addView(cabecalho(nome));
        for (Destino d : lista) {
            Button b = botao(d.rotulo(), nome.equals("Favoritos") ? Visual.VERMELHO : Visual.AZUL, () -> {
                j.comando("parar");
                j.comando("destino " + d.chave);
                j.comando("ir");
            });
            boolean tem = favoritos().contains(mapa + "|" + d.chave);
            acoes(b, new String[]{"Só ouvir o caminho", tem ? "Tirar dos favoritos" : "Favoritar", "Renomear"},
                    new Runnable[]{() -> {
                        j.comando("destino " + d.chave);
                        j.comando("P");
                    }, () -> favoritar(d), () -> {
                        j.comando("destino " + d.chave);
                        j.renomear("K shift");
                    }});
            b.setOnLongClickListener(x -> { // para quem não usa o leitor de tela
                new AlertDialog.Builder(j).setTitle(d.nome)
                        .setItems(new String[]{"Só ouvir o caminho", tem ? "Tirar dos favoritos" : "Favoritar", "Renomear"},
                                (dl, i) -> {
                                    if (i == 1) favoritar(d);
                                    else {
                                        j.comando("destino " + d.chave);
                                        if (i == 0) j.comando("P");
                                        else j.renomear("K shift");
                                    }
                                }).show();
                return true;
            });
            botoesDestino.add(b);
            naTela.add(d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            int m = Visual.dp(j, 3);
            p.setMargins(m, m, m, m);
            b.setMinHeight(Visual.dp(j, j.grandes() ? 64 : 52));
            corpo.addView(b, p);
        }
    }

    private void naConversa() {
        titulo.setText("Conversa");
        j.linha(corpo, botao("Ler de novo", Visual.VERDE, () -> j.comando("T")));
        j.linha(corpo, j.tecla("Cima", CIMA), j.tecla("Baixo", BAIXO));
    }

    private void noMenu() {
        titulo.setText("Menu");
        j.linha(corpo, j.tecla("Cima", CIMA), j.tecla("Baixo", BAIXO));
        j.linha(corpo, j.tecla("Esquerda", ESQUERDA), j.tecla("Direita", DIREITA));
        j.linha(corpo, j.tecla("Start", START), botao("Ler texto", Visual.VERDE, () -> j.comando("T")));
        j.linha(corpo, botao("Fechar o menu", Visual.VERMELHO, () -> {
            for (int i = 0; i < 3; i++) j.apertar(B);
            menuAberto = false;
            atualizar();
        }));
    }

    /** O menu de batalha e os golpes do Advance são uma grade de 2 por 2: volta ao canto e anda até a opção. */
    private void grade(int posicao) {
        j.apertar(CIMA);
        j.apertar(ESQUERDA);
        if ((posicao & 1) != 0) j.apertar(DIREITA);
        if ((posicao & 2) != 0) j.apertar(BAIXO);
        j.apertar(A);
    }

    private void naBatalha() {
        titulo.setText("Batalha");
        boolean gba = j.gba();
        j.linha(corpo, botao("Lutar", Visual.VERMELHO, () -> grade(0)),
                botao("Mochila", Visual.AZUL, () -> grade(gba ? 1 : 2)));
        j.linha(corpo, botao("Pokémon", Visual.AZUL, () -> grade(gba ? 2 : 1)),
                botao("Fugir", Visual.AZUL, () -> grade(3)));
        if (gba) {
            corpo.addView(cabecalho("Golpes, depois de Lutar"));
            j.linha(corpo, botao("Golpe 1", Visual.VERMELHO, () -> grade(0)),
                    botao("Golpe 2", Visual.VERMELHO, () -> grade(1)));
            j.linha(corpo, botao("Golpe 3", Visual.VERMELHO, () -> grade(2)),
                    botao("Golpe 4", Visual.VERMELHO, () -> grade(3)));
        }
        j.linha(corpo, j.tecla("Cima", CIMA), j.tecla("Baixo", BAIXO));
        j.linha(corpo, j.tecla("Esquerda", ESQUERDA), j.tecla("Direita", DIREITA));
        j.linha(corpo, botao("Vida do inimigo", Visual.VERDE, () -> j.comando("H")),
                botao("Minha vida", Visual.VERDE, () -> j.comando("H shift")));
    }

    /** Jogo sem leitor, ou tela que não se reconhece: o controle inteiro. */
    private void livre() {
        titulo.setText("Controle. Este jogo não tem narração.");
        setas();
        j.linha(corpo, j.tecla("Start", START), j.tecla("Select", SELECT));
        j.linha(corpo, j.tecla("L", L), j.tecla("R", R));
    }

    private void setas() {
        j.linha(corpo, j.tecla("Cima", CIMA), j.tecla("Baixo", BAIXO), j.tecla("Esquerda", ESQUERDA),
                j.tecla("Direita", DIREITA));
    }

    private void resumo() {
        if (visivel().equals("batalha")) {
            j.aviso("Em batalha.");
            j.comando("H");
            j.comando("H shift");
        } else if (visivel().equals("mapa")) {
            j.aviso(nomeMapa + ". Saídas: " + doTipo("warp", "connection").size() + ". Pessoas e objetos: "
                    + doTipo("object").size() + ". Placas: " + doTipo("signpost").size() + ".");
        } else {
            j.aviso(titulo.getText() + (nomeMapa.isEmpty() ? "." : ", em " + nomeMapa + "."));
            j.comando("T");
        }
    }

    private void outrosMapas(String[] c) {
        List<String> nomes = new ArrayList<>();
        List<Runnable> fazer = new ArrayList<>();
        for (int i = 1; i < c.length; i++) {
            String[] m = c[i].split("\u001f", -1);
            if (m.length < 2) continue;
            nomes.add(m[1]);
            fazer.add(() -> j.comando("irmapa " + m[0]));
        }
        if (nomes.isEmpty()) j.aviso("Ainda não conheço outros mapas. Entre e saia de lugares para eu aprender.");
        else j.lista("Ir para qual mapa?", nomes, fazer);
    }

    private Set<String> favoritos() {
        return j.ajustes().p.getStringSet("fav_" + j.jogo(), new HashSet<>());
    }

    private void favoritar(Destino d) {
        Set<String> f = new HashSet<>(favoritos());
        String k = mapa + "|" + d.chave;
        boolean tirou = f.remove(k);
        if (!tirou) f.add(k);
        j.ajustes().p.edit().putStringSet("fav_" + j.jogo(), f).apply();
        j.aviso(tirou ? "Tirado dos favoritos." : "Favoritado.");
        atualizar();
    }

    private Button botao(String texto, int cor, Runnable r) {
        Button b = Visual.botao(j, texto, cor);
        if (j.grandes()) b.setTextSize(19);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private TextView cabecalho(String s) {
        TextView t = new TextView(j);
        t.setText(s);
        t.setTextColor(Visual.AMARELO);
        t.setTextSize(j.grandes() ? 21 : 17);
        t.setPadding(16, 16, 16, 4);
        t.setAccessibilityHeading(true);
        return t;
    }
}
