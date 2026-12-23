package br.aventuras.app;

import android.content.Intent;
import android.text.format.DateFormat;
import android.widget.Button;

import java.io.IOException;
import java.util.Date;
import java.util.List;

import br.aventuras.app.motor.Jogo;

/** Lista de pontos salvos: abrir ou apagar. */
public class SalvosActivity extends TelaBase {
    @Override protected void desenha() {
        String jogo = getIntent().getStringExtra("jogo");
        titulo("Pontos salvos");
        try {
            texto(Jogo.novo(jogo).titulo());
        } catch (RuntimeException e) {
            texto("Não consegui abrir: " + e.getMessage() + ".");
            return;
        }
        List<Guarda.Salvo> l = Guarda.salvos(this, jogo);
        if (l.isEmpty()) texto("Nenhum ponto salvo. Durante o jogo, use o botão Salvar.");
        for (Guarda.Salvo s : l) {
            Date d = new Date(s.quando);
            String quando = DateFormat.getDateFormat(this).format(d) + " " + DateFormat.getTimeFormat(this).format(d);
            Button b = botao(s.nome + "\n" + s.resumo + "\n" + quando, () -> opcoes(jogo, s));
            b.setContentDescription(s.nome + ". " + s.resumo + ". " + quando);
        }
    }

    private void opcoes(String jogo, Guarda.Salvo s) {
        dialogo().setTitle(s.nome).setItems(new String[]{"Abrir", "Apagar"}, (d, i) -> {
            if (i == 0) abre(jogo, s);
            else confirma(s);
        }).setNegativeButton("Cancelar", null).show();
    }

    private void abre(String jogo, Guarda.Salvo s) {
        try {
            Guarda.automatico(this, Guarda.abre(s.arquivo));
        } catch (IOException e) {
            dialogo().setTitle("Não consegui abrir").setMessage(e.getMessage()).setPositiveButton("Fechar", null).show();
            return;
        }
        startActivity(new Intent(this, JogoActivity.class).putExtra("jogo", jogo).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    private void confirma(Guarda.Salvo s) {
        dialogo().setTitle("Apagar " + s.nome + "?").setMessage("Não dá para desfazer.").setPositiveButton("Apagar", (d, w) -> {
            boolean ok = s.arquivo.delete();
            monta();
            focar(titulo);
            falar(ok ? "Apagado." : "Não consegui apagar.");
        }).setNegativeButton("Cancelar", null).show();
    }
}
