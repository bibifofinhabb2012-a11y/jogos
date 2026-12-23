package br.aventuras.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import br.aventuras.app.motor.Partida;
import br.aventuras.app.motor.Roteiro;

/** Tela inicial: escolher o jogo. */
public class MainActivity extends TelaBase {
    @Override protected void onResume() {
        super.onResume();
        monta(); // o "Continuar" muda conforme se joga
    }

    @Override protected void desenha() {
        titulo("Aventuras");
        texto("Jogos do DOSVOX para explorar, com sons, voz e bússola.");
        jogo("pirata", "Ilha do Pirata", "mar", "Ache a ilha, encontre a moeda de ouro e volte ao navio. 200 pontos.");
        jogo("colossal", "Caverna Colossal", "caverna", "Entre na caverna, junte os tesouros e saia com vida. 350 pontos.");
        jogo("sanquentin", "Fuga de San Quentin", "casa", "Serre a cela, engane os guardas e chegue vivo ao portão do presídio.");
        roteiros();
        secao("Tabuleiros");
        linha(botaoSolto("Resta 1", () -> tabuleiro("resta1")), botaoSolto("Soma 15", () -> tabuleiro("soma15")));
        secao("Mais");
        botao("Ajustes", () -> startActivity(new Intent(this, AjustesActivity.class)));
        botao("Ajuda e créditos", () -> startActivity(new Intent(this, AjudaActivity.class)));
    }

    private void tabuleiro(String id) {
        startActivity(new Intent(this, TabuleiroActivity.class).putExtra("jogo", id));
    }

    // ---------------------------------------------------------------- roteiros ScriptVox

    private static final int ARQUIVO = 1, PASTA = 2;

    private void roteiros() {
        secao("Roteiros do ScriptVox");
        List<Roteiros.Item> l = Roteiros.lista(this);
        if (l.isEmpty()) texto("Abra um roteiro .pro do ScriptVox para jogar aqui.");
        for (Roteiros.Item i : l) {
            boolean tem = Guarda.temAutomatico(this, i.id);
            botao(i.titulo, () -> menuDoRoteiro(i)).setContentDescription(i.titulo + (tem ? ", partida em andamento" : ""));
        }
        botao("Abrir outro roteiro", () -> dialogo().setTitle("Abrir roteiro")
                .setItems(new String[]{"Arquivo .pro ou .zip", "Pasta com o roteiro e os arquivos dele"}, (d, i) -> escolhe(i == 0)).setNegativeButton("Cancelar", null).show());
    }

    private void menuDoRoteiro(Roteiros.Item i) {
        List<String> nomes = new ArrayList<>();
        List<Runnable> fazer = new ArrayList<>();
        boolean tem = Guarda.temAutomatico(this, i.id);
        if (tem) {
            nomes.add("Continuar, " + Guarda.resumoAutomatico(this, i.id));
            fazer.add(() -> abre(i.id));
        }
        nomes.add("Nova partida");
        fazer.add(() -> comeca(i.id, i.titulo, tem));
        if (!Guarda.salvos(this, i.id).isEmpty()) {
            nomes.add("Pontos salvos");
            fazer.add(() -> startActivity(new Intent(this, SalvosActivity.class).putExtra("jogo", i.id)));
        }
        if (i.daPessoa) {
            nomes.add("Remover do aplicativo");
            fazer.add(() -> dialogo().setTitle("Remover " + i.titulo + "?")
                    .setMessage("Saem também os outros roteiros abertos junto com ele e os pontos salvos deles. Os arquivos originais ficam onde estão.")
                    .setPositiveButton("Remover", (d, w) -> {
                        Roteiros.apaga(this, i);
                        monta();
                        focar(titulo);
                    }).setNegativeButton("Cancelar", null).show());
        }
        dialogo().setTitle(i.titulo).setItems(nomes.toArray(new String[0]), (d, k) -> fazer.get(k).run()).setNegativeButton("Fechar", null).show();
    }

    private void escolhe(boolean arquivo) {
        Intent i = arquivo ? new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*") : new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        try {
            startActivityForResult(i, arquivo ? ARQUIVO : PASTA);
        } catch (android.content.ActivityNotFoundException e) {
            erro("Este celular não tem o seletor de arquivos. ", e);
        }
    }

    @Override protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (resultado != Activity.RESULT_OK || dados == null || dados.getData() == null) return;
        Uri u = dados.getData();
        h.postDelayed(() -> falar("Abrindo."), 600);
        new Thread(() -> {
            String r;
            boolean bom = false;
            try {
                int antes = Roteiros.lista(this).size();
                int n = pedido == PASTA ? Roteiros.importaPasta(this, u) : Roteiros.importaArquivo(this, u);
                List<Roteiros.Item> l = Roteiros.lista(this);
                StringBuilder s = new StringBuilder(n == 1 ? "Roteiro aberto: " + l.get(l.size() - 1).titulo + "." : n + " roteiros abertos.");
                for (int k = antes; k < l.size(); k++) {
                    List<String> p = ((Roteiro) br.aventuras.app.motor.Jogo.novo(l.get(k).id)).desviosPerdidos();
                    if (!p.isEmpty()) s.append(" Em ").append(l.get(k).titulo).append(" há desvio para rótulo que não existe: ").append(String.join("; ", p)).append('.');
                }
                r = s.toString();
                bom = true;
            } catch (IOException | RuntimeException e) {
                r = "Não consegui abrir: " + e.getMessage() + ".";
            }
            String fala = r;
            boolean ok = bom;
            h.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (ok) monta();
                dialogo().setTitle(ok ? "Pronto" : "Não deu certo").setMessage(fala).setPositiveButton("Fechar", null).show();
            });
        }).start();
    }

    private void comeca(String id, String nome, boolean tem) {
        if (!tem) {
            nova(id);
            return;
        }
        dialogo().setTitle("Começar de novo?")
                .setMessage("A partida em andamento de " + nome + " será trocada. Os pontos salvos continuam guardados.")
                .setPositiveButton("Começar", (d, w) -> nova(id)).setNegativeButton("Cancelar", null).show();
    }

    private void jogo(String id, String nome, String desenho, String sobre) {
        secao(nome);
        if (Ajustes.liga(this, Ajustes.DESENHO)) {
            Cena c = new Cena(this);
            c.mostra(desenho.equals("mar") ? "navio" : desenho);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110));
            p.topMargin = dp(8);
            tela.addView(c, p);
        }
        texto(sobre);
        boolean tem = Guarda.temAutomatico(this, id);
        if (tem) {
            botao("Continuar", () -> abre(id)).setContentDescription("Continuar " + nome + ". " + Guarda.resumoAutomatico(this, id));
        }
        botao("Nova partida", () -> comeca(id, nome, tem)).setContentDescription("Nova partida de " + nome);
        if (!Guarda.salvos(this, id).isEmpty()) {
            botao("Pontos salvos", () -> startActivity(new Intent(this, SalvosActivity.class).putExtra("jogo", id)))
                    .setContentDescription("Pontos salvos de " + nome);
        }
    }

    private void nova(String id) {
        try {
            Guarda.automatico(this, Partida.nova(id, System.nanoTime()));
            startActivity(new Intent(this, JogoActivity.class).putExtra("jogo", id).putExtra("nova", true));
        } catch (IOException | RuntimeException e) {
            erro("Não consegui começar. ", e);
        }
    }

    private void abre(String id) {
        startActivity(new Intent(this, JogoActivity.class).putExtra("jogo", id));
    }

    private void erro(String s, Exception e) {
        dialogo().setTitle("Não deu certo").setMessage(s + e.getMessage()).setPositiveButton("Fechar", null).show();
    }
}
