package br.recadofalado.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Monta a tela das duas atividades: um texto grande e botões. */
final class Tela {
    private final Activity a;
    private final LinearLayout coluna;
    final TextView texto;

    Tela(Activity a, String inicial) {
        this.a = a;
        coluna = new LinearLayout(a);
        coluna.setOrientation(LinearLayout.VERTICAL);
        coluna.setGravity(Gravity.CENTER);
        int m = dp(24);
        coluna.setPadding(m, m, m, m);
        texto = new TextView(a);
        texto.setText(inicial);
        texto.setTextSize(28);
        texto.setTextColor(Color.WHITE);
        texto.setGravity(Gravity.CENTER);
        texto.setPadding(0, 0, 0, m);
        texto.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        coluna.addView(texto);
        ScrollView rolagem = new ScrollView(a);
        rolagem.setFillViewport(true);
        rolagem.setFitsSystemWindows(true);
        rolagem.setBackgroundColor(Color.rgb(20, 23, 31));
        rolagem.addView(coluna);
        a.setContentView(rolagem);
    }

    void botao(String rotulo, Runnable acao) {
        Button b = new Button(a);
        b.setText(rotulo);
        b.setAllCaps(false);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        GradientDrawable fundo = new GradientDrawable();
        fundo.setColor(Color.rgb(43, 92, 230));
        fundo.setCornerRadius(dp(16));
        b.setBackground(fundo);
        b.setOnClickListener(v -> acao.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(64));
        p.topMargin = dp(12);
        coluna.addView(b, p);
    }

    private int dp(int v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }
}
