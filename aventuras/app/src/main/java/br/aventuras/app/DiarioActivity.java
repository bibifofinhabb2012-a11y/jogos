package br.aventuras.app;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.aventuras.app.motor.Partida;
import br.aventuras.app.motor.Roteiro;

/** Diário da partida: pontos, lugares visitados e mensagens. */
public class DiarioActivity extends TelaBase {
    private int quantas = 30;

    /** Mapa dos finais: os que faltam aparecem sem dizer como chegar. */
    private void finais(Roteiro r) {
        Set<String> achados = Roteiros.finaisAchados(this, r.id());
        Map<String, Boolean> f = r.finais();
        int n = 0;
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, Boolean> e : f.entrySet()) {
            boolean tem = achados.contains(e.getKey());
            if (tem) n++;
            s.append(s.length() == 0 ? "" : "\n").append(tem ? (e.getValue() ? "Vitória na parte " : "Final na parte ") + e.getKey() : "Ainda não encontrado");
        }
        secao("Finais encontrados, " + n + " de " + f.size());
        texto(s.toString());
    }

    @Override protected void desenha() {
        titulo("Diário");
        Partida p;
        try {
            p = Guarda.abreAutomatico(this, getIntent().getStringExtra("jogo"));
        } catch (IOException e) {
            texto("Não consegui abrir o diário. " + e.getMessage());
            return;
        }
        texto(p.jogo.titulo() + ". " + (p.jogo.maximo() == 0 ? "" : p.jogo.pontos() + " de " + p.jogo.maximo() + " pontos, ") + p.comandos()
                + (p.comandos() == 1 ? " comando." : " comandos."));
        List<String> l = p.lugares();
        if (p.jogo instanceof Roteiro && ((Roteiro) p.jogo).aventura()) finais((Roteiro) p.jogo);
        if (!(p.jogo instanceof Roteiro) || ((Roteiro) p.jogo).aventura()) {
            secao("Lugares visitados, " + l.size());
            if (p.jogo instanceof Roteiro) texto(String.join(", ", l));
            else for (String s : l) texto(s);
        }
        List<String> m = p.mensagens();
        secao("Mensagens, da mais nova para a mais antiga");
        for (int i = m.size() - 1; i >= Math.max(0, m.size() - quantas); i--) texto(m.get(i));
        if (m.size() > quantas) {
            botao("Mostrar mais antigas", () -> {
                int y = rolagem.getScrollY(), antes = tela.getChildCount() - 1;
                quantas += 50;
                monta();
                rolagem.post(() -> rolagem.scrollTo(0, y));
                focar(tela.getChildAt(Math.min(antes, tela.getChildCount() - 1)));
            });
        }
    }
}
