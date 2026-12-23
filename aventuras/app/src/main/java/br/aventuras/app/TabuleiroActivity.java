package br.aventuras.app;

import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.Collections;

import br.aventuras.app.motor.Tabuleiro;

/** Resta 1 e Soma 15 em grade de botões. */
public class TabuleiroActivity extends TelaBase {
    private Tabuleiro jogo;
    private String id;
    private Button[] casas;
    private TextView situacao;
    private Sons sons;

    @Override protected void desenha() {
        if (jogo == null) {
            id = getIntent().getStringExtra("jogo");
            jogo = Tabuleiro.novo(id);
            String salvo = Guarda.leTabuleiro(this, id);
            try {
                if (!salvo.isEmpty()) jogo.abre(salvo);
            } catch (RuntimeException e) {
                jogo = Tabuleiro.novo(id); // arquivo estragado: começa um tabuleiro novo
            }
            setTitle(jogo.titulo());
        }
        titulo(jogo.titulo());
        situacao = texto(jogo.situacao());
        int n = jogo.colunas();
        casas = new Button[jogo.linhas() * n];
        for (int l = 0; l < jogo.linhas(); l++) {
            LinearLayout f = new LinearLayout(this);
            f.setBaselineAligned(false);
            for (int c = 0; c < n; c++) {
                int i = l * n + c;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(n > 3 ? 50 : 92), 1);
                p.setMargins(dp(1), dp(1), dp(1), dp(1));
                if (!jogo.existe(i)) {
                    android.view.View vazio = new android.view.View(this);
                    vazio.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    f.addView(vazio, p);
                    continue;
                }
                casas[i] = botaoSolto("", () -> toca(i));
                casas[i].setMinWidth(0);
                casas[i].setMinimumWidth(0);
                casas[i].setMinHeight(0);
                casas[i].setPadding(0, 0, 0, 0);
                casas[i].setTextSize(n > 3 ? 26 : 40);
                f.addView(casas[i], p);
            }
            tela.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        pinta();
        linha(botaoSolto("Desfazer", () -> {
            String s = jogo.desfaz();
            depois(s, "largar");
        }), botaoSolto("Situação", () -> falar(jogo.situacao())));
        botao("Começar de novo", () -> dialogo().setTitle("Começar de novo?").setPositiveButton("Começar", (d, w) -> {
            jogo = Tabuleiro.novo(id);
            h.postDelayed(() -> depois("Tabuleiro novo. " + jogo.situacao(), "pegar"), 400);
        }).setNegativeButton("Cancelar", null).show());
        secao("Regras");
        texto(jogo.regras());
    }

    private void toca(int i) {
        boolean antes = jogo.venceu();
        int escolhida = jogo.escolhida();
        String s = jogo.toca(i);
        depois(s, jogo.venceu() && !antes ? "vitoria" : s.startsWith("Não vale") ? "batida_seca" : escolhida < 0 ? "pegar" : "largar");
    }

    private void depois(String fala, String som) {
        pinta();
        situacao.setText(jogo.situacao());
        if (sons != null) sons.efeitos(Collections.singletonList(som), 0, 0);
        try {
            Guarda.gravaTabuleiro(this, id, jogo.salva());
        } catch (IOException e) {
            fala += " Atenção: não consegui guardar. " + e.getMessage();
        }
        falar(fala);
    }

    private void pinta() {
        for (int i = 0; i < casas.length; i++) {
            if (casas[i] == null) continue;
            casas[i].setText(jogo.desenho(i));
            casas[i].setContentDescription(jogo.rotulo(i));
            boolean e = i == jogo.escolhida();
            casas[i].setTextColor(e ? tema.destaque : tema.textoBotao);
            casas[i].setSelected(e);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (sons == null) sons = new Sons(this);
    }

    @Override protected void onPause() {
        if (sons != null) sons.fecha();
        sons = null;
        super.onPause();
    }
}
