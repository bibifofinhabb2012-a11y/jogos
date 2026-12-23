package br.cenafalada.app;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.core.view.ViewCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Botão "Ações" (roda de ações, a mesma ideia do Ânima). É um botão do Android de verdade, para ter ações
 * personalizadas no menu de ações do TalkBack, coisa que a página dentro da WebView não consegue criar.
 * A página (web/js/roda.js) manda a lista do momento (Ponte.rodaAtualizar); cada ação chama window.Roda.fazer(id).
 * Tocar no botão abre a roda desenhada na página (window.Roda.abrir).
 */
class RodaAcoes {
    private final MainActivity tela;
    private final ImageView botao;
    private final List<Integer> acoes = new ArrayList<>();
    private String ultimo = "";

    RodaAcoes(MainActivity tela, FrameLayout raiz) {
        this.tela = tela;
        botao = new ImageView(tela);
        botao.setImageResource(R.drawable.ic_roda);
        botao.setScaleType(ImageView.ScaleType.CENTER);
        botao.setContentDescription("Ações");
        botao.setFocusable(true);
        botao.setClickable(true);
        botao.setVisibility(View.GONE);
        botao.setElevation(dp(6));
        botao.setOnClickListener(v -> tela.js("window.Roda && window.Roda.abrir()"));
        raiz.addView(botao, parametros(false, 132));
    }

    private int dp(int v) { return Math.round(v * tela.getResources().getDisplayMetrics().density); }

    private FrameLayout.LayoutParams parametros(boolean esquerda, int baixo) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(58), dp(58),
                Gravity.BOTTOM | (esquerda ? Gravity.START : Gravity.END));
        lp.setMargins(dp(13), 0, dp(13), dp(baixo));
        return lp;
    }

    private static int cor(String s, int padrao) {
        try { return Color.parseColor(s.trim()); } catch (Exception e) { return padrao; }
    }

    /** Chamado na tela principal (thread de interface) com {ligada, esq, cor, borda, acoes:[{id, nome}]}. */
    void atualizar(String json) {
        if (json == null || json.equals(ultimo)) return;
        ultimo = json;
        try {
            JSONObject o = new JSONObject(json);
            boolean ligada = o.optBoolean("ligada");
            botao.setVisibility(ligada ? View.VISIBLE : View.GONE);
            botao.setLayoutParams(parametros(o.optBoolean("esq"), o.optInt("baixo", 132)));
            GradientDrawable fundo = new GradientDrawable();
            fundo.setShape(GradientDrawable.OVAL);
            fundo.setColor(cor(o.optString("cor"), 0xFF24304D));
            fundo.setStroke(dp(2), cor(o.optString("borda"), 0xFFFFC43D));
            botao.setBackground(fundo);
            for (int id : acoes) ViewCompat.removeAccessibilityAction(botao, id);
            acoes.clear();
            JSONArray lista = o.optJSONArray("acoes");
            if (!ligada || lista == null) return;
            for (int i = 0; i < lista.length() && i < 32; i++) {
                JSONObject a = lista.getJSONObject(i);
                final String id = a.optString("id").replaceAll("[^A-Za-z0-9_-]", "");
                String nome = a.optString("nome");
                if (id.isEmpty() || nome.isEmpty()) continue;
                int rid = ViewCompat.addAccessibilityAction(botao, nome, (v, args) -> {
                    tela.js("window.Roda && window.Roda.fazer('" + id + "')");
                    return true;
                });
                acoes.add(rid);
            }
        } catch (Exception e) {
            // lista estragada: o botão fica como estava, sem ações novas
        }
    }
}
