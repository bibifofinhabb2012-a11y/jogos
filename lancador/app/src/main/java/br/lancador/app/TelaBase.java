package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Base das telas novas da 1.3 (Arquivos, Central de controle, O que chegou, Procurar): título no alto (cabeçalho para o
 * leitor de tela), uma lista que rola e uma barra de botões embaixo. Cada linha é um botão com ações do TalkBack
 * (deslizar para cima ou para baixo, ou o menu de ações); tocar duas vezes e segurar abre as mesmas ações num menu.
 */
abstract class TelaBase extends Activity {
    /** Uma ação de uma linha: texto e o que faz. */
    static Object[] acao(String texto, Runnable r) { return new Object[]{texto, r}; }

    protected final Handler h = new Handler(Looper.getMainLooper());
    protected TextView titulo, aviso;
    protected LinearLayout lista, barra;
    protected ScrollView rolagem;
    private static final int BASE_ACAO = 0x7e100000;

    protected int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFF0B0F1C);
        titulo = new TextView(this);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22 * Visual.escalaLetra(this));
        titulo.setTypeface(titulo.getTypeface(), android.graphics.Typeface.BOLD);
        titulo.setPadding(dp(20), dp(16), dp(20), dp(8));
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        col.addView(titulo);
        aviso = new TextView(this);
        aviso.setTextColor(Color.WHITE);
        aviso.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aviso.setPadding(dp(12), dp(8), dp(12), dp(8));
        aviso.setBackground(redondo(0xE01C2440, dp(14)));
        aviso.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        aviso.setVisibility(View.GONE);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(-1, -2);
        la.setMargins(dp(12), 0, dp(12), dp(4));
        col.addView(aviso, la);
        rolagem = new ScrollView(this);
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(10), dp(4), dp(10), dp(10));
        rolagem.addView(lista, new FrameLayout.LayoutParams(-1, -2));
        col.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1f));
        barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setPadding(dp(6), dp(6), dp(6), dp(8));
        barra.setBackgroundColor(0xFF141A2C);
        col.addView(barra, new LinearLayout.LayoutParams(-1, -2));
        setContentView(col);
        if (Build.VERSION.SDK_INT >= 35) {
            col.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
    }

    protected GradientDrawable redondo(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raio);
        return g;
    }

    protected void limpar() { lista.removeAllViews(); }

    protected void fixarTitulo(String t) { titulo.setText(t); setTitle(t); }

    /** Cabeçalho de grupo dentro da lista. */
    protected TextView cabecalho(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Visual.corFoco(this));
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * Visual.escalaLetra(this));
        v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        v.setPadding(dp(8), dp(14), dp(8), dp(4));
        if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
        lista.addView(v);
        return v;
    }

    /** Texto simples na lista (o leitor lê ao passar). */
    protected TextView texto(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(0xFFE6E9F2);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * Visual.escalaLetra(this));
        v.setPadding(dp(8), dp(10), dp(8), dp(10));
        v.setFocusable(true);
        lista.addView(v);
        return v;
    }

    /**
     * Linha da lista: o texto aparece e é lido; tocar faz "ao"; as ações viram ações do TalkBack e o menu de segurar.
     * Devolve a vista (para focar depois).
     */
    protected Button linha(String texto, String falado, Runnable ao, List<Object[]> acoes) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * Visual.escalaLetra(this));
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{android.R.attr.state_pressed}, redondo(0x55FFFFFF, dp(16)));
        GradientDrawable foco = redondo(0x33FFFFFF, dp(16));
        foco.setStroke(dp(2), Visual.corFoco(this));
        st.addState(new int[]{android.R.attr.state_focused}, foco);
        st.addState(new int[]{}, redondo(0x1FFFFFFF, dp(16)));
        b.setBackground(st);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(56));
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        if (falado != null) b.setContentDescription(falado);
        final List<Object[]> as = acoes == null ? new ArrayList<>() : acoes;
        b.setOnClickListener(v -> { if (ao != null) ao.run(); else if (!as.isEmpty()) menu(texto, as); });
        b.setOnLongClickListener(v -> { if (!as.isEmpty()) menu(falado != null ? falado : texto, as); return true; });
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (!as.isEmpty()) info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                for (int k = 0; k < as.size(); k++) info.addAction(new AccessibilityAction(BASE_ACAO + k, (String) as.get(k)[0]));
            }
            @Override public boolean performAccessibilityAction(View host, int a, Bundle args) {
                int k = a - BASE_ACAO;
                if (k >= 0 && k < as.size()) { ((Runnable) as.get(k)[1]).run(); return true; }
                return super.performAccessibilityAction(host, a, args);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(3), 0, dp(3));
        lista.addView(b, lp);
        return b;
    }

    protected Button botaoBarra(String texto, Runnable ao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 * Visual.escalaLetra(this));
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{android.R.attr.state_pressed}, redondo(0x66FFFFFF, dp(20)));
        GradientDrawable foco = redondo(0x33FFFFFF, dp(20));
        foco.setStroke(dp(2), Visual.corFoco(this));
        st.addState(new int[]{android.R.attr.state_focused}, foco);
        st.addState(new int[]{}, redondo(0x26FFFFFF, dp(20)));
        b.setBackground(st);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(52));
        b.setOnClickListener(v -> ao.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        barra.addView(b, lp);
        return b;
    }

    protected void menu(String t, List<Object[]> op) {
        String[] nomes = new String[op.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) op.get(k)[0];
        new AlertDialog.Builder(this).setTitle(t).setItems(nomes, (x, k) -> ((Runnable) op.get(k)[1]).run())
                .setNegativeButton("Fechar", null).show();
    }

    protected void confirmar(String t, String msg, String sim, Runnable r) {
        new AlertDialog.Builder(this).setTitle(t).setMessage(msg).setPositiveButton(sim, (x, k) -> r.run())
                .setNegativeButton("Cancelar", null).show();
    }

    interface AoTexto { void ok(String t); }
    protected void pedirTexto(String rotulo, String valor, AoTexto ao) {
        EditText e = new EditText(this);
        e.setText(valor == null ? "" : valor);
        e.setSelectAllOnFocus(true);
        e.setSingleLine(true);
        e.setContentDescription(rotulo);
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle(rotulo).setView(f)
                .setPositiveButton("Confirmar", (x, k) -> {
                    String t = e.getText().toString().trim();
                    if (!t.isEmpty()) ao.ok(t);
                })
                .setNegativeButton("Cancelar", null).create();
        dlg.setOnShowListener(x -> e.requestFocus());
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
    }

    protected void falar(String t) {
        if (titulo == null) return;
        titulo.announceForAccessibility(t);
        aviso.setText(t);
        aviso.setVisibility(View.VISIBLE);
        h.removeCallbacks(esconder);
        h.postDelayed(esconder, Math.min(9000, 3000 + t.length() * 45));
    }
    private final Runnable esconder = () -> aviso.setVisibility(View.GONE);

    protected void focar(View v) {
        if (v == null) return;
        h.postDelayed(() -> {
            v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), false);
            v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }, 150);
    }

    protected void focarTitulo() { focar(titulo); }

    protected void rodarFora(Runnable r) { new Thread(r).start(); }
}
