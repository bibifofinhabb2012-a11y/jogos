package br.pocodebolso.app;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Cores, barras do sistema e peças das telas. */
final class Visual {
    final Activity a;
    final boolean escuro;
    final int fundo, cartao, letra, suave, destaque;

    Visual(Activity a) {
        this.a = a;
        int tema = Dados.prefs(a).getInt("tema", 0);
        int noite = a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        escuro = tema == 2 || (tema == 0 && noite == Configuration.UI_MODE_NIGHT_YES);
        fundo = Color.parseColor(escuro ? "#120E24" : "#F5F2FC");
        cartao = Color.parseColor(escuro ? "#221B40" : "#FFFFFF");
        letra = Color.parseColor(escuro ? "#F4F0FF" : "#1C1536");
        suave = Color.parseColor(escuro ? "#BDB3DC" : "#574C7A");
        destaque = Color.parseColor("#5B3FC4");
    }

    int dp(float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    /** Barras transparentes, com o fundo atrás e o conteúdo recuado (CONVENCOES.md, seção 2). */
    void mostrar(View raiz) {
        Window w = a.getWindow();
        raiz.setBackgroundColor(fundo);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) { w.setStatusBarContrastEnforced(false); w.setNavigationBarContrastEnforced(false); }
        a.setContentView(raiz);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            int claras = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController c = w.getInsetsController();
            if (c != null) c.setSystemBarsAppearance(escuro ? 0 : claras, claras);
            raiz.setOnApplyWindowInsetsListener((v, i) -> {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(s.left, s.top, s.right, s.bottom);
                return i;
            });
        } else {
            raiz.setFitsSystemWindows(true);
            if (!escuro) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    LinearLayout coluna() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(16), dp(20), dp(24));
        return c;
    }

    TextView texto(String t, float tamanho, int cor) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(tamanho);
        v.setTextColor(cor);
        v.setLineSpacing(0, 1.15f);
        v.setPadding(0, dp(4), 0, dp(8));
        return v;
    }

    TextView titulo(String t, float tamanho) {
        TextView v = texto(t, tamanho, letra);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setPadding(0, dp(tamanho > 24 ? 4 : 20), 0, dp(6));
        if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
        return v;
    }

    GradientDrawable caixa(int cor, int borda) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(16));
        if (borda != 0) g.setStroke(dp(1.5f), borda);
        return g;
    }

    private Drawable toque(int cor, int borda, int cheio) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable foco = caixa(cor, 0);
        foco.setStroke(dp(3), letra);
        s.addState(new int[]{android.R.attr.state_focused}, foco);
        s.addState(new int[0], caixa(cor, borda));
        return new RippleDrawable(ColorStateList.valueOf(cheio), s, null);
    }

    Button botao(String t, boolean principal, Runnable acao) {
        Button b = new Button(a);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(18);
        b.setTextColor(principal ? Color.WHITE : letra);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(60));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        b.setStateListAnimator(null);
        b.setBackground(toque(principal ? destaque : cartao, principal ? 0 : suave, principal ? 0x55FFFFFF : 0x335B3FC4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        b.setLayoutParams(p);
        b.setOnClickListener(v -> acao.run());
        return b;
    }

    EditText campo(String dica) {
        EditText e = new EditText(a);
        e.setHint(dica);
        e.setTextSize(18);
        e.setTextColor(letra);
        e.setHintTextColor(suave);
        e.setMinHeight(dp(60));
        e.setPadding(dp(16), dp(10), dp(16), dp(10));
        e.setBackground(toque(cartao, suave, 0x335B3FC4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        p.bottomMargin = dp(8);
        e.setLayoutParams(p);
        return e;
    }
}
