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
        // 1.9.1: fundo com degradê azul-noite para roxo, em vez de uma cor lisa
        col.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, Visual.fundoJanelas(this))); // 2.2: no tom do papel de parede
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
        GradientDrawable fb = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xF01C2440, 0xF0101526});
        fb.setCornerRadii(new float[]{dp(22), dp(22), dp(22), dp(22), 0, 0, 0, 0});
        fb.setStroke(dp(1), 0x26FFFFFF);
        barra.setBackground(fb);
        col.addView(barra, new LinearLayout.LayoutParams(-1, -2));
        Deslizar raiz = new Deslizar(this);
        raiz.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
        Visual.aplicarBarras(this);
        if (Build.VERSION.SDK_INT >= 30) {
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
        v.setPadding(dp(8), dp(16), dp(8), dp(6));
        GradientDrawable traco = redondo(Visual.corFoco(this), dp(2));
        traco.setSize(dp(4), dp(18));
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(traco, null, null, null);
        v.setCompoundDrawablePadding(dp(10));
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
        st.addState(new int[]{}, Visual.vidro(Visual.corAbas(this), dp(16), dp(1))); // 2.9: cor das abas escolhível em Aparência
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
        st.addState(new int[]{}, Visual.vidro(Visual.corAbas(this), dp(20), dp(1))); // 2.9: mesma cor das abas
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

    // ---------------------------------------------------------------- 1.4: interruptores e escolhas, como nos Ajustes do Android

    interface AoTrocar { void trocou(boolean ligado); }

    /** Linha que o leitor lê como interruptor: "Ativado, Modo escuro, interruptor". Tocar troca. */
    protected Button interruptor(String texto, String explica, boolean ligado, AoTrocar ao) { return interruptor(texto, explica, ligado, ao, null); }

    /** Interruptor com ações a mais (ações do TalkBack e o menu de segurar). */
    protected Button interruptor(String texto, String explica, boolean ligado, AoTrocar ao, List<Object[]> acoes) {
        final boolean[] est = {ligado};
        final List<Object[]> as = acoes == null ? new ArrayList<>() : acoes;
        Button b = linha(texto, null, null, as);
        b.setText(texto + (explica == null ? "" : "\n" + explica));
        b.setCompoundDrawablePadding(dp(8));
        Runnable pintar = () -> {
            b.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, marca(est[0]), null);
            if (Build.VERSION.SDK_INT >= 30) b.setStateDescription(est[0] ? "ativado" : "desativado");
        };
        pintar.run();
        b.setOnClickListener(v -> { est[0] = !est[0]; pintar.run(); ao.trocou(est[0]); });
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Switch");
                info.setCheckable(true);
                info.setChecked(est[0]);
                for (int k = 0; k < as.size(); k++) info.addAction(new AccessibilityAction(BASE_ACAO + k, (String) as.get(k)[0]));
            }
            @Override public boolean performAccessibilityAction(View host, int a, Bundle args) {
                int k = a - BASE_ACAO;
                if (k >= 0 && k < as.size()) { ((Runnable) as.get(k)[1]).run(); return true; }
                return super.performAccessibilityAction(host, a, args);
            }
        });
        return b;
    }

    /** Linha que abre outra tela (como as categorias dos Ajustes): o texto e, embaixo, o resumo. */
    protected Button entrada(String texto, String resumo, Runnable ao) {
        Button b = linha(texto + (resumo == null || resumo.isEmpty() ? "" : "\n" + resumo), null, ao, null);
        b.setContentDescription(texto + (resumo == null || resumo.isEmpty() ? "" : ", " + resumo));
        return b;
    }

    /** Opção de uma escolha (como botão de rádio): o leitor diz "selecionado". */
    protected Button opcao(String texto, boolean escolhida, Runnable ao) {
        Button b = linha(texto, null, ao, null);
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, escolhida ? marca(true) : null, null);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.RadioButton");
                info.setCheckable(true);
                info.setChecked(escolhida);
            }
        });
        return b;
    }

    private android.graphics.drawable.Drawable marca(boolean lig) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setSize(dp(18), dp(18));
        if (lig) g.setColor(Visual.corFoco(this)); else { g.setColor(0x00000000); g.setStroke(dp(2), 0x99FFFFFF); }
        return g;
    }

    // ---------------------------------------------------------------- 1.4: gestos (um ou dois dedos com o TalkBack)

    /** Deslizou para um lado: dx -1 esquerda, 1 direita; dy -1 cima, 1 baixo. Devolva true se usou. */
    protected boolean deslizou(int dx, int dy) { return false; }
    /** Só as telas que usam gestos pegam o deslizar (as outras deixam o toque inteiro para a lista). */
    protected boolean querGestos() { return false; }

    /** Volta ao Lançador com a animação de lado (como quem desliza a página). */
    protected void voltarDeslizando(int lado) {
        finish();
        overridePendingTransition(lado > 0 ? android.R.anim.slide_in_left : android.R.anim.fade_in, lado > 0 ? android.R.anim.slide_out_right : android.R.anim.fade_out);
    }

    private class Deslizar extends FrameLayout {
        private float x0, y0; private long t0; private boolean decidido, meu; private int dirX, dirY;
        private final int toque = android.view.ViewConfiguration.get(TelaBase.this).getScaledTouchSlop();
        Deslizar(android.content.Context c) { super(c); }
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            if (!querGestos()) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    x0 = e.getX(); y0 = e.getY(); t0 = e.getEventTime(); decidido = false; meu = false; return false;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (decidido) return meu;
                    float dx = e.getX() - x0, dy = e.getY() - y0;
                    if (Math.abs(dx) > toque * 2 || Math.abs(dy) > toque * 2) {
                        decidido = true;
                        if (Math.abs(dx) > Math.abs(dy) * 1.6f) { dirX = dx < 0 ? -1 : 1; dirY = 0; meu = true; }
                        else if (Math.abs(dy) > Math.abs(dx) * 1.6f) {
                            dirX = 0; dirY = dy < 0 ? -1 : 1;
                            // vertical só quando a lista já está no fim nessa direção
                            meu = !rolagem.canScrollVertically(-dirY);
                        }
                    }
                    return meu;
            }
            return false;
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && meu) {
                float d = dirX != 0 ? Math.abs(e.getX() - x0) : Math.abs(e.getY() - y0);
                if (d > dp(70) && e.getEventTime() - t0 < 900) deslizou(dirX, dirY);
                meu = false;
                return true;
            }
            return meu || super.onTouchEvent(e);
        }
    }
}
