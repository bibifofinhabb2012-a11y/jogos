package br.aventuras.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/** O que todas as telas têm: fundo, barras do sistema, títulos, botões e fala do leitor. */
abstract class TelaBase extends Activity {
    protected Tema tema;
    protected LinearLayout tela;
    protected ScrollView rolagem;
    protected TextView titulo;
    protected final Handler h = new Handler(Looper.getMainLooper());
    private String marcaDosAjustes;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        monta();
    }

    /** Refaz a tela se as cores, a letra ou as barras mudaram nos ajustes. */
    @Override protected void onResume() {
        super.onResume();
        if (!marca().equals(marcaDosAjustes)) monta();
    }

    private String marca() {
        return Ajustes.numero(this, "tema") + " " + Ajustes.numero(this, "letra") + " " + Ajustes.numero(this, "barras");
    }

    protected final void monta() {
        marcaDosAjustes = marca();
        tema = new Tema(this);
        tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        int m = dp(18);
        tela.setPadding(m, dp(10), m, dp(28));
        rolagem = new ScrollView(this);
        rolagem.setClipToPadding(false);
        rolagem.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{tema.cima, tema.baixo}));
        rolagem.addView(tela);
        setContentView(rolagem);
        barras();
        desenha();
    }

    protected abstract void desenha();

    private void barras() {
        int modo = Ajustes.numero(this, "barras");
        Window w = getWindow();
        int cor = modo == 1 ? (tema.claro ? 0x33000000 : 0x66000000) : Color.TRANSPARENT;
        w.setStatusBarColor(cor);
        w.setNavigationBarColor(cor);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int claros = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(tema.claro ? claros : 0, claros);
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (modo == 2) c.hide(WindowInsets.Type.systemBars());
                else c.show(WindowInsets.Type.systemBars());
            }
            rolagem.setOnApplyWindowInsetsListener((v, i) -> {
                Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(x.left, x.top, x.right, x.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (tema.claro) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (modo == 2) f |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            w.getDecorView().setSystemUiVisibility(f);
            rolagem.setFitsSystemWindows(true);
        }
        rolagem.requestApplyInsets();
    }

    // ---------------------------------------------------------------- peças

    protected final int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    protected final <T extends View> T poe(T v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(8);
        tela.addView(v, p);
        return v;
    }

    protected final TextView titulo(String s) {
        titulo = cabecalho(s, 28);
        return titulo;
    }

    protected final TextView secao(String s) {
        TextView t = cabecalho(s, 21);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = dp(22);
        return t;
    }

    private TextView cabecalho(String s, float tamanho) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tamanho);
        t.setTextColor(tema.destaque);
        t.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return poe(t);
    }

    protected final TextView texto(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tema.letra);
        t.setTextColor(tema.texto);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(0, dp(4), 0, dp(4));
        t.setFocusable(true);
        return poe(t);
    }

    protected final Button botao(String s, Runnable r) {
        return poe(botaoSolto(s, r));
    }

    protected final Button botaoSolto(String s, Runnable r) {
        Button b = new Button(this);
        enfeita(b, s);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    protected final void enfeita(Button b, String s) {
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(Math.max(17, tema.letra - 2));
        b.setTextColor(tema.textoBotao);
        b.setMinHeight(dp(56));
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        b.setBackground(fundoBotao());
    }

    private RippleDrawable fundoBotao() {
        StateListDrawable e = new StateListDrawable();
        e.addState(new int[]{android.R.attr.state_focused}, caixa(tema.botao, tema.destaque, 4));
        e.addState(new int[]{android.R.attr.state_selected}, caixa(tema.botao, tema.destaque, 5));
        e.addState(new int[]{}, caixa(tema.botao, tema.borda, 1.5f));
        return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF & tema.destaque | 0x55000000), e, null);
    }

    protected final GradientDrawable caixa(int cor, int borda, float largura) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(14));
        g.setStroke(dp(largura), borda);
        return g;
    }

    /** Dois ou mais botões lado a lado. */
    protected final LinearLayout linha(View... vs) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setBaselineAligned(false);
        for (int i = 0; i < vs.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i > 0) p.setMarginStart(dp(8));
            l.addView(vs[i], p);
        }
        return poe(l);
    }

    interface Escolheu {
        void item(int i);
    }

    protected final void opcoes(String nome, String[] itens, int atual, Escolheu e) {
        secao(nome);
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < itens.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(itens[i]);
            b.setTextSize(tema.letra);
            b.setTextColor(tema.texto);
            b.setButtonTintList(ColorStateList.valueOf(tema.destaque));
            b.setMinHeight(dp(52));
            g.addView(b, new RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i == atual) g.check(b.getId());
            int n = i;
            b.setOnClickListener(v -> e.item(n));
        }
        poe(g);
    }

    protected final AlertDialog.Builder dialogo() {
        return new AlertDialog.Builder(this, tema.claro ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    // ---------------------------------------------------------------- leitor de tela

    protected final void falar(String s) {
        if (titulo != null) titulo.announceForAccessibility(s);
    }

    protected final void focar(View v) {
        if (v == null) return;
        h.postDelayed(() -> v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null), 200);
    }

    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
