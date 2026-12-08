package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lançador Acessível: telas com apps e pastas, todas organizáveis só com o TalkBack.
 * Cada item tem ações do TalkBack (deslizar para cima ou para baixo, ou o menu de ações): mover uma casa, uma linha,
 * para o começo ou o fim, para outra tela, para uma pasta; "Mover" pega o item, e aí qualquer outro item ganha
 * "Soltar antes deste", "Soltar depois deste" e "Juntar numa pasta". Tocar duas vezes e segurar abre o mesmo menu.
 * Para quem enxerga: segurar e arrastar (soltar no meio de um item junta numa pasta; nas bordas, antes ou depois;
 * parado sobre "Tela anterior" ou "Próxima tela", troca de tela). Deslizar para os lados troca de tela.
 */
public class MainActivity extends Activity {
    // ações do TalkBack (números próprios, fora dos do Android)
    private static final int A_MOVER = 0x7e000001, A_CASA_ANTES = 0x7e000002, A_CASA_DEPOIS = 0x7e000003,
            A_LINHA_CIMA = 0x7e000004, A_LINHA_BAIXO = 0x7e000005, A_COMECO = 0x7e000006, A_FIM = 0x7e000007,
            A_OUTRA_TELA = 0x7e000008, A_POR_PASTA = 0x7e000009, A_TIRAR_PASTA = 0x7e00000a, A_ABRIR_PASTA = 0x7e00000b,
            A_RENOMEAR = 0x7e00000c, A_DESFAZER_PASTA = 0x7e00000d, A_INFO = 0x7e00000e, A_DESINSTALAR = 0x7e00000f,
            A_TIRAR_TELA = 0x7e000010, A_SOLTAR_ANTES = 0x7e000011, A_SOLTAR_DEPOIS = 0x7e000012, A_JUNTAR = 0x7e000013,
            A_CANCELAR = 0x7e000014, A_POR_NESTA_TELA = 0x7e000015, A_IR_ATE = 0x7e000016, A_ABRIR = 0x7e000017,
            A_TELA_PROXIMA = 0x7e000018, A_TELA_ANTERIOR = 0x7e000019, A_SOLTAR_FIM = 0x7e00001a;

    private Dados d;
    private Apps apps;
    private final Handler h = new Handler(Looper.getMainLooper());

    private int telaAtual = 0;
    private Dados.Item pastaAberta = null;
    private boolean gavetaAberta = false;
    private String filtro = "";

    /** Item pego para mover. Se veio de Todos os apps e ainda não está em nenhum lugar, novo = true. */
    private Dados.Item pegado = null;
    private boolean pegadoNovo = false;
    private boolean arrastando = false;

    private Raiz raiz;
    private TextView titulo, aviso;
    private LinearLayout barraMover, conteudo, barraBaixo;
    private ScrollView rolagem;
    private EditText busca;
    private final Map<Dados.Item, View> vistas = new HashMap<>();
    private Dados.Item focarDepois = null;
    private String compFocarDepois = null;

    // ---------------------------------------------------------------- Início

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = Dados.ler(this);
        apps = new Apps(this);
        apps.aoMudar(() -> { sincronizar(); desenhar(); });
        if (b != null) telaAtual = b.getInt("tela", 0);
        montar();
        sincronizar();
        desenhar();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tela", telaAtual);
    }

    @Override
    protected void onResume() {
        super.onResume();
        apps.carregar();
        if (sincronizar()) desenhar();
    }

    /** Apps novos entram na última tela; apps removidos saem. Na primeira vez, todos em ordem, 24 por tela. */
    private boolean sincronizar() {
        boolean mudou = false;
        if (d.vazio()) {
            Dados.Tela t = new Dados.Tela();
            d.telas.add(t);
            for (Apps.App a : apps.todos()) {
                if (t.itens.size() >= 24) { t = new Dados.Tela(); d.telas.add(t); }
                t.itens.add(Dados.Item.app(a.comp));
                d.conhecidos.add(a.comp);
            }
            mudou = true;
        } else {
            for (Apps.App a : apps.todos()) {
                if (d.conhecidos.contains(a.comp)) continue;
                d.conhecidos.add(a.comp);
                mudou = true;
                if (d.novosNaTela && d.achar(a.comp) == null) d.telas.get(d.telas.size() - 1).itens.add(Dados.Item.app(a.comp));
            }
            // só limpa depois de a lista de apps estar carregada (nunca apaga tudo por uma lista vazia)
            if (!apps.todos().isEmpty() && d.limpar(apps.comps())) mudou = true;
            if (!apps.todos().isEmpty() && d.conhecidos.retainAll(apps.comps())) mudou = true;
        }
        if (d.telas.isEmpty()) { d.telas.add(new Dados.Tela()); mudou = true; }
        if (telaAtual >= d.telas.size()) telaAtual = d.telas.size() - 1;
        if (pastaAberta != null && d.telaDe(pastaAberta) < 0) pastaAberta = null;
        if (pegado != null && !pegadoNovo && d.listaDe(pegado) == null) pegado = null;
        if (mudou) d.salvar();
        return mudou;
    }

    // ---------------------------------------------------------------- Montar a tela (feita em código)

    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }

    private void montar() {
        raiz = new Raiz(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.VERTICAL);
        topo.setBackgroundColor(0xB0101420);
        topo.setPadding(dp(16), dp(10), dp(16), dp(8));
        titulo = new TextView(this);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titulo.setTypeface(titulo.getTypeface(), android.graphics.Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        titulo.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                if (!gavetaAberta && pastaAberta == null) {
                    if (telaAtual < d.telas.size() - 1) info.addAction(new AccessibilityAction(A_TELA_PROXIMA, "Próxima tela"));
                    if (telaAtual > 0) info.addAction(new AccessibilityAction(A_TELA_ANTERIOR, "Tela anterior"));
                }
                if (pegado != null && !gavetaAberta) info.addAction(new AccessibilityAction(A_SOLTAR_FIM, pastaAberta != null ? "Soltar no fim desta pasta" : "Soltar no fim desta tela"));
                if (pegado != null) info.addAction(new AccessibilityAction(A_CANCELAR, "Cancelar o movimento"));
            }
            @Override public boolean performAccessibilityAction(View v, int acao, Bundle a) {
                if (acao == A_TELA_PROXIMA) { irParaTela(telaAtual + 1); return true; }
                if (acao == A_TELA_ANTERIOR) { irParaTela(telaAtual - 1); return true; }
                if (acao == A_SOLTAR_FIM) { soltarNoFim(); return true; }
                if (acao == A_CANCELAR) { cancelarMovimento(); return true; }
                return super.performAccessibilityAction(v, acao, a);
            }
        });
        topo.addView(titulo);
        aviso = new TextView(this);
        aviso.setTextColor(0xFFFFE08A);
        aviso.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aviso.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // o leitor ouve pelo anúncio
        aviso.setVisibility(View.GONE);
        topo.addView(aviso);
        col.addView(topo, new LinearLayout.LayoutParams(-1, -2));

        barraMover = new LinearLayout(this);
        barraMover.setOrientation(LinearLayout.HORIZONTAL);
        barraMover.setBackgroundColor(0xE0503000);
        barraMover.setPadding(dp(8), dp(4), dp(8), dp(4));
        col.addView(barraMover, new LinearLayout.LayoutParams(-1, -2));

        rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        conteudo.setPadding(dp(8), dp(8), dp(8), dp(16));
        rolagem.addView(conteudo, new FrameLayout.LayoutParams(-1, -2));
        col.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1f));
        // soltar arrastando na área vazia: vai para o fim
        rolagem.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP && pegado != null) { soltarNoFim(); return true; }
            return e.getAction() == DragEvent.ACTION_DRAG_STARTED || e.getAction() == DragEvent.ACTION_DROP;
        });

        barraBaixo = new LinearLayout(this);
        barraBaixo.setOrientation(LinearLayout.HORIZONTAL);
        barraBaixo.setBackgroundColor(0xB0101420);
        barraBaixo.setPadding(dp(4), dp(4), dp(4), dp(4));
        col.addView(barraBaixo, new LinearLayout.LayoutParams(-1, -2));

        setContentView(raiz);
        // Android 15 ou mais novo: o app vai até as bordas; a área livre fica entre as barras do sistema
        if (Build.VERSION.SDK_INT >= 35) {
            raiz.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
    }

    private Button botao(String texto, View.OnClickListener ao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33FFFFFF);
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        b.setMinHeight(dp(52));
        b.setPadding(dp(6), dp(4), dp(6), dp(4));
        b.setOnClickListener(ao);
        return b;
    }

    private void naBarra(LinearLayout barra, Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        barra.addView(b, lp);
    }

    // ---------------------------------------------------------------- Desenhar

    private int tamIcone() { return dp(new int[]{40, 52, 64}[d.tamanho]); }
    private float tamLetra() { return new float[]{12f, 14f, 16f}[d.tamanho]; }

    private void desenhar() {
        vistas.clear();
        conteudo.removeAllViews();
        barraBaixo.removeAllViews();
        if (telaAtual >= d.telas.size()) telaAtual = Math.max(0, d.telas.size() - 1);

        if (gavetaAberta) desenharGaveta();
        else if (pastaAberta != null) desenharPasta();
        else desenharTela();
        desenharBarraMover();
        focarPendente();
    }

    private void desenharTela() {
        Dados.Tela t = d.telas.get(telaAtual);
        titulo.setText(d.nomeDaTela(telaAtual) + " de " + d.telas.size());
        titulo.setContentDescription(d.nomeDaTela(telaAtual) + " de " + d.telas.size() + ", " + quantos(t.itens.size()));
        grade(t.itens, false);
        if (t.itens.isEmpty()) conteudo.addView(textoVazio(pegado != null ? "Tela vazia. Use Soltar aqui, na barra de cima." : "Tela vazia. Para trazer apps, abra Todos os apps, ou mova um item de outra tela."));
        Button ant = botao("◀ Tela anterior", v -> irParaTela(telaAtual - 1));
        ant.setEnabled(telaAtual > 0); ant.setAlpha(telaAtual > 0 ? 1f : 0.4f);
        Button prox = botao("Próxima tela ▶", v -> irParaTela(telaAtual + 1));
        prox.setEnabled(telaAtual < d.telas.size() - 1); prox.setAlpha(telaAtual < d.telas.size() - 1 ? 1f : 0.4f);
        trocaAoArrastar(ant, -1);
        trocaAoArrastar(prox, +1);
        naBarra(barraBaixo, ant);
        naBarra(barraBaixo, botao("Todos os apps", v -> abrirGaveta()));
        naBarra(barraBaixo, botao("Opções", v -> opcoesTela()));
        naBarra(barraBaixo, prox);
    }

    private void desenharPasta() {
        Dados.Item p = pastaAberta;
        int tl = d.telaDe(p);
        titulo.setText("Pasta " + p.nome);
        titulo.setContentDescription("Pasta " + p.nome + ", " + quantos(p.apps.size()) + ", na " + d.nomeDaTela(tl).toLowerCase(Locale.ROOT));
        grade(p.apps, true);
        if (p.apps.isEmpty()) conteudo.addView(textoVazio("Pasta vazia."));
        Button fechar = botao("Fechar a pasta", v -> fecharPasta());
        // arrastando para fora da pasta: parar sobre Fechar leva o item para a tela
        fechar.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DRAG_ENTERED) { h.postDelayed(fecharArrastando, 600); v.setAlpha(0.6f); }
            else if (e.getAction() == DragEvent.ACTION_DRAG_EXITED || e.getAction() == DragEvent.ACTION_DRAG_ENDED) { h.removeCallbacks(fecharArrastando); v.setAlpha(1f); }
            return true;
        });
        naBarra(barraBaixo, fechar);
        naBarra(barraBaixo, botao("Opções da pasta", v -> opcoesPasta()));
    }
    private final Runnable fecharArrastando = () -> { if (arrastando) fecharPasta(); };

    private void desenharGaveta() {
        titulo.setText("Todos os apps");
        List<Apps.App> lista = new ArrayList<>();
        String f = semAcento(filtro);
        for (Apps.App a : apps.todos()) if (f.isEmpty() || semAcento(a.nome).contains(f)) lista.add(a);
        titulo.setContentDescription("Todos os apps, " + lista.size() + (f.isEmpty() ? "" : " com " + filtro));
        if (busca == null) {
            busca = new EditText(this);
            busca.setHint("Procurar app");
            busca.setSingleLine(true);
            busca.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            busca.setTextColor(Color.WHITE);
            busca.setHintTextColor(0xFFC8CCD8);
            busca.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(Editable s) {
                    filtro = s.toString().trim();
                    h.removeCallbacks(refiltrar);
                    h.postDelayed(refiltrar, 250);
                }
            });
        }
        if (busca.getParent() != null) ((ViewGroup) busca.getParent()).removeView(busca);
        conteudo.addView(busca, new LinearLayout.LayoutParams(-1, dp(56)));
        for (Apps.App a : lista) conteudo.addView(linhaDaGaveta(a));
        if (lista.isEmpty()) conteudo.addView(textoVazio("Nenhum app com esse nome."));
        naBarra(barraBaixo, botao("Voltar às telas", v -> fecharGaveta()));
    }
    private final Runnable refiltrar = () -> {
        if (!gavetaAberta) return;
        // tira só as linhas (a busca fica com o foco e o teclado)
        while (conteudo.getChildCount() > 1) conteudo.removeViewAt(1);
        List<Apps.App> lista = new ArrayList<>();
        String f = semAcento(filtro);
        for (Apps.App a : apps.todos()) if (f.isEmpty() || semAcento(a.nome).contains(f)) lista.add(a);
        for (Apps.App a : lista) conteudo.addView(linhaDaGaveta(a));
        if (lista.isEmpty()) conteudo.addView(textoVazio("Nenhum app com esse nome."));
        titulo.setContentDescription("Todos os apps, " + lista.size());
        if (!filtro.isEmpty()) falar(lista.size() == 1 ? "Um app: " + lista.get(0).nome : lista.size() + " apps");
    };

    private static String semAcento(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private String quantos(int n) { return n == 0 ? "vazia" : n == 1 ? "1 item" : n + " itens"; }

    private TextView textoVazio(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(4, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        v.setPadding(dp(12), dp(24), dp(12), dp(24));
        return v;
    }

    private void desenharBarraMover() {
        barraMover.removeAllViews();
        if (pegado == null) { barraMover.setVisibility(View.GONE); return; }
        barraMover.setVisibility(View.VISIBLE);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("Movendo " + nomeDe(pegado) + ". Escolha onde soltar.");
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setPadding(dp(6), dp(4), dp(6), dp(4));
        col.addView(t);
        LinearLayout bs = new LinearLayout(this);
        if (!gavetaAberta) naBarra(bs, botao(pastaAberta != null ? "Soltar aqui, no fim da pasta" : "Soltar aqui, no fim desta tela", v -> soltarNoFim()));
        naBarra(bs, botao("Cancelar", v -> cancelarMovimento()));
        col.addView(bs);
        barraMover.addView(col, new LinearLayout.LayoutParams(-1, -2));
    }

    // ---------------------------------------------------------------- Grade de itens

    private void grade(List<Dados.Item> lista, boolean naPasta) {
        int cols = d.colunas;
        LinearLayout linha = null;
        for (int k = 0; k < lista.size(); k++) {
            if (k % cols == 0) {
                linha = new LinearLayout(this);
                linha.setOrientation(LinearLayout.HORIZONTAL);
                conteudo.addView(linha, new LinearLayout.LayoutParams(-1, -2));
            }
            View v = vistaDoItem(lista.get(k), lista, k, naPasta);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(2), dp(4), dp(2), dp(4));
            linha.addView(v, lp);
        }
        // completa a última linha com espaços, para os itens não esticarem
        if (linha != null) for (int k = lista.size() % cols; k != 0 && k < cols; k++) linha.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private String nomeDe(Dados.Item i) { return i.ePasta() ? "pasta " + i.nome : apps.nome(i.comp); }

    private String descricao(Dados.Item it, List<Dados.Item> lista, int pos) {
        StringBuilder s = new StringBuilder();
        if (it == pegado) s.append("Movendo: ");
        if (it.ePasta()) {
            s.append("Pasta ").append(it.nome).append(", ").append(it.apps.size() == 1 ? "1 app" : it.apps.size() + " apps");
            int n = Math.min(3, it.apps.size());
            if (n > 0) {
                s.append(": ");
                for (int k = 0; k < n; k++) s.append(k > 0 ? ", " : "").append(apps.nome(it.apps.get(k).comp));
                if (it.apps.size() > n) s.append(" e mais");
            }
        } else s.append(apps.nome(it.comp));
        s.append(". ").append(pos + 1).append(" de ").append(lista.size());
        return s.toString();
    }

    private View vistaDoItem(Dados.Item it, List<Dados.Item> lista, int pos, boolean naPasta) {
        TextView v = new TextView(this);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(5, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, tamLetra());
        v.setMaxLines(2);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setPadding(dp(2), dp(8), dp(2), dp(8));
        v.setMinHeight(dp(48));
        if (d.mostrarNomes) v.setText(it.ePasta() ? it.nome : apps.nome(it.comp));
        Drawable ic = it.ePasta() ? iconeDaPasta(it) : apps.app(it.comp) != null ? apps.app(it.comp).icone() : null;
        if (ic != null) {
            ic = ic.mutate();
            ic.setBounds(0, 0, tamIcone(), tamIcone());
            v.setCompoundDrawables(null, ic, null, null);
            v.setCompoundDrawablePadding(dp(4));
        }
        v.setFocusable(true);
        v.setClickable(true);
        v.setContentDescription(descricao(it, lista, pos));
        GradientDrawable fundo = new GradientDrawable();
        fundo.setCornerRadius(dp(14));
        fundo.setColor(it == pegado ? 0x66FFC43D : Color.TRANSPARENT);
        if (it == pegado) fundo.setStroke(dp(2), 0xFFFFC43D);
        v.setBackground(fundo);
        v.setOnClickListener(x -> tocou(it, lista, naPasta, x));
        v.setOnLongClickListener(x -> {
            if (leitorLigado()) { menuDoItem(it, lista, naPasta); return true; }
            comecarArraste(it, x);
            return true;
        });
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,
                        pegado != null && pegado != it ? "escolher onde soltar" : it == pegado ? "cancelar o movimento" : it.ePasta() ? "abrir a pasta" : "abrir"));
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                for (Object[] a : acoes(it, lista, naPasta)) info.addAction(new AccessibilityAction((Integer) a[0], (String) a[1]));
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                if (fazer(acao, it, lista, naPasta)) return true;
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        // arrastar (quem enxerga): soltar no meio junta, nas bordas fica antes ou depois
        v.setOnDragListener((x, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED: return true;
                case DragEvent.ACTION_DRAG_ENTERED: if (it != pegado) { fundo.setColor(0x55FFFFFF); x.invalidate(); } return true;
                case DragEvent.ACTION_DRAG_EXITED: case DragEvent.ACTION_DRAG_ENDED: fundo.setColor(it == pegado ? 0x66FFC43D : Color.TRANSPARENT); x.invalidate(); return true;
                case DragEvent.ACTION_DROP:
                    if (pegado == null || it == pegado) { cancelarMovimento(); return true; }
                    float f = e.getX() / Math.max(1, x.getWidth());
                    if (f < 0.3f) soltar(lista, lista.indexOf(it));
                    else if (f > 0.7f) soltar(lista, lista.indexOf(it) + 1);
                    else juntar(it, lista); // dentro de uma pasta, juntar vira soltar depois
                    return true;
            }
            return true;
        });
        vistas.put(it, v);
        return v;
    }

    /** Ações do item, na ordem em que aparecem para o TalkBack e no menu. Cada uma: {id, texto}. */
    private List<Object[]> acoes(Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        List<Object[]> r = new ArrayList<>();
        int pos = lista.indexOf(it), n = lista.size(), cols = d.colunas;
        if (pegado != null && pegado != it) {
            r.add(new Object[]{A_SOLTAR_ANTES, "Soltar antes deste"});
            r.add(new Object[]{A_SOLTAR_DEPOIS, "Soltar depois deste"});
            if (it.ePasta()) r.add(new Object[]{A_JUNTAR, "Pôr dentro desta pasta"});
            else if (!naPasta) r.add(new Object[]{A_JUNTAR, pegado.ePasta() ? "Pôr este app dentro da pasta movida" : "Juntar com este numa pasta nova"});
            if (it.ePasta()) r.add(new Object[]{A_ABRIR_PASTA, "Abrir a pasta para escolher o lugar"});
            r.add(new Object[]{A_CANCELAR, "Cancelar o movimento"});
            return r;
        }
        if (it == pegado) { r.add(new Object[]{A_CANCELAR, "Cancelar o movimento"}); return r; }
        r.add(new Object[]{A_MOVER, "Mover: pegar e escolher onde soltar"});
        if (pos > 0) r.add(new Object[]{A_CASA_ANTES, "Mover uma casa para trás"});
        if (pos < n - 1) r.add(new Object[]{A_CASA_DEPOIS, "Mover uma casa para a frente"});
        if (pos - cols >= 0) r.add(new Object[]{A_LINHA_CIMA, "Mover uma linha para cima"});
        if (pos + cols < n) r.add(new Object[]{A_LINHA_BAIXO, "Mover uma linha para baixo"});
        if (pos > 0) r.add(new Object[]{A_COMECO, naPasta ? "Mover para o começo da pasta" : "Mover para o começo da tela"});
        if (pos < n - 1) r.add(new Object[]{A_FIM, naPasta ? "Mover para o fim da pasta" : "Mover para o fim da tela"});
        if (!naPasta) r.add(new Object[]{A_OUTRA_TELA, "Mover para outra tela"});
        if (it.ePasta()) {
            r.add(new Object[]{A_RENOMEAR, "Renomear a pasta"});
            r.add(new Object[]{A_DESFAZER_PASTA, "Desfazer a pasta"});
        } else {
            if (naPasta) r.add(new Object[]{A_TIRAR_PASTA, "Tirar da pasta"});
            r.add(new Object[]{A_POR_PASTA, naPasta ? "Mover para outra pasta" : "Pôr numa pasta"});
            r.add(new Object[]{A_TIRAR_TELA, "Tirar da tela (continua em Todos os apps)"});
            r.add(new Object[]{A_INFO, "Informações do app"});
            r.add(new Object[]{A_DESINSTALAR, "Desinstalar"});
        }
        return r;
    }

    /** Toque (duplo toque no TalkBack): abre; segurando um item, pergunta onde soltar. */
    private void tocou(Dados.Item it, List<Dados.Item> lista, boolean naPasta, View v) {
        if (pegado != null) {
            if (it == pegado) { cancelarMovimento(); return; }
            menuDoItem(it, lista, naPasta);
            return;
        }
        if (it.ePasta()) { abrirPasta(it); return; }
        Rect r = new Rect();
        v.getGlobalVisibleRect(r);
        if (!apps.abrir(it.comp, r)) falar("Não consegui abrir " + apps.nome(it.comp) + ".");
    }

    private void menuDoItem(Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        List<Object[]> as = new ArrayList<>();
        if (pegado == null) as.add(new Object[]{A_ABRIR, it.ePasta() ? "Abrir a pasta" : "Abrir"});
        as.addAll(acoes(it, lista, naPasta));
        String[] nomes = new String[as.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) as.get(k)[1];
        new AlertDialog.Builder(this)
                .setTitle(pegado != null && pegado != it ? "Soltar " + nomeDe(pegado) + " perto de " + nomeDe(it) : nomeDe(it))
                .setItems(nomes, (dlg, k) -> {
                    int id = (Integer) as.get(k)[0];
                    if (id == A_ABRIR) tocou(it, lista, naPasta, vistas.containsKey(it) ? vistas.get(it) : raiz);
                    else fazer(id, it, lista, naPasta);
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private boolean fazer(int acao, Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        int pos = lista.indexOf(it);
        switch (acao) {
            case A_MOVER: pegar(it, false); return true;
            case A_CANCELAR: cancelarMovimento(); return true;
            case A_CASA_ANTES: mexer(it, lista, pos - 1); return true;
            case A_CASA_DEPOIS: mexer(it, lista, pos + 1); return true;
            case A_LINHA_CIMA: mexer(it, lista, pos - d.colunas); return true;
            case A_LINHA_BAIXO: mexer(it, lista, pos + d.colunas); return true;
            case A_COMECO: mexer(it, lista, 0); return true;
            case A_FIM: mexer(it, lista, lista.size() - 1); return true;
            case A_OUTRA_TELA: escolherTela(it); return true;
            case A_POR_PASTA: escolherPasta(it); return true;
            case A_TIRAR_PASTA: tirarDaPasta(it); return true;
            case A_ABRIR_PASTA: abrirPasta(it); return true;
            case A_RENOMEAR: renomearPasta(it); return true;
            case A_DESFAZER_PASTA: desfazerPasta(it); return true;
            case A_INFO: apps.informacoes(it.comp); return true;
            case A_DESINSTALAR: apps.desinstalar(it.comp); return true;
            case A_TIRAR_TELA: tirarDaTela(it, lista); return true;
            case A_SOLTAR_ANTES: soltar(lista, lista.indexOf(it)); return true;
            case A_SOLTAR_DEPOIS: soltar(lista, lista.indexOf(it) + 1); return true;
            case A_JUNTAR: juntar(it, lista); return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- Mudanças

    /** Muda de lugar dentro da mesma lista. */
    private void mexer(Dados.Item it, List<Dados.Item> lista, int novo) {
        int pos = lista.indexOf(it);
        novo = Math.max(0, Math.min(lista.size() - 1, novo));
        if (pos < 0 || novo == pos) return;
        d.lembrar();
        lista.remove(pos);
        lista.add(novo, it);
        d.salvar();
        vibrar();
        focarDepois = it;
        desenhar();
    }

    private void pegar(Dados.Item it, boolean novo) {
        pegado = it;
        pegadoNovo = novo;
        vibrar();
        falar("Pegou " + nomeDe(it) + ". Vá até um item e escolha Soltar antes ou depois, ou Juntar numa pasta. Pode trocar de tela e abrir pastas. Para soltar no fim, use a barra de cima.");
        focarDepois = gavetaAberta ? null : it;
        if (gavetaAberta) { gavetaAberta = false; esconderTeclado(); }
        desenhar();
    }

    private void cancelarMovimento() {
        if (pegado == null) return;
        Dados.Item era = pegado;
        pegado = null;
        falar("Movimento cancelado.");
        focarDepois = pegadoNovo ? null : era;
        pegadoNovo = false;
        desenhar();
    }

    /** Põe o item pego na lista, na posição (antes de tirar do lugar antigo). */
    private void soltar(List<Dados.Item> destino, int pos) {
        if (pegado == null) return;
        Dados.Item it = pegado;
        if (it.ePasta() && pastaDaLista(destino) != null) { falar("Uma pasta não pode ficar dentro de outra. Para juntar, solte a pasta em cima de um app."); return; }
        d.lembrar();
        List<Dados.Item> origem = pegadoNovo ? null : d.listaDe(it);
        if (origem != null) {
            int antes = origem.indexOf(it);
            origem.remove(it);
            if (origem == destino && antes < pos) pos--;
            apagarPastaSeVazia(origem);
        }
        pos = Math.max(0, Math.min(destino.size(), pos));
        destino.add(pos, it);
        pegado = null;
        pegadoNovo = false;
        d.salvar();
        vibrar();
        Dados.Item pasta = pastaDaLista(destino);
        falar("Soltou " + nomeDe(it) + (pasta != null ? " na pasta " + pasta.nome : " na " + d.nomeDaTela(d.telaDe(it)).toLowerCase(Locale.ROOT)) + ", " + (pos + 1) + " de " + destino.size() + ".");
        focarDepois = it;
        desenhar();
    }

    private void soltarNoFim() {
        if (pegado == null) return;
        if (pastaAberta != null) soltar(pastaAberta.apps, pastaAberta.apps.size());
        else soltar(d.telas.get(telaAtual).itens, d.telas.get(telaAtual).itens.size());
    }

    private Dados.Item pastaDaLista(List<Dados.Item> l) {
        for (Dados.Item p : d.pastas()) if (p.apps == l) return p;
        return null;
    }

    /** Uma pasta que ficou sem apps some. */
    private void apagarPastaSeVazia(List<Dados.Item> lista) {
        Dados.Item p = pastaDaLista(lista);
        if (p == null || !p.apps.isEmpty()) return;
        List<Dados.Item> onde = d.listaDe(p);
        if (onde != null) onde.remove(p);
        if (pastaAberta == p) pastaAberta = null;
    }

    /** Solta o item pego em cima de outro: dentro da pasta, ou os dois numa pasta nova. */
    private void juntar(Dados.Item alvo, List<Dados.Item> lista) {
        if (pegado == null || alvo == pegado) return;
        Dados.Item it = pegado;
        if (alvo.ePasta()) {
            if (it.ePasta()) {
                // pasta em cima de pasta: os apps da pasta movida passam para a outra
                d.lembrar();
                List<Dados.Item> origem = d.listaDe(it);
                if (origem != null) origem.remove(it);
                alvo.apps.addAll(it.apps);
                pegado = null; pegadoNovo = false;
                d.salvar(); vibrar();
                falar("Os apps da pasta " + it.nome + " foram para a pasta " + alvo.nome + ".");
                focarDepois = alvo; desenhar();
                return;
            }
            soltar(alvo.apps, alvo.apps.size());
            return;
        }
        if (pastaDaLista(lista) != null) { soltar(lista, lista.indexOf(alvo) + 1); return; }
        d.lembrar();
        List<Dados.Item> origem = pegadoNovo ? null : d.listaDe(it);
        if (it.ePasta()) {
            // pasta movida em cima de um app: o app entra na pasta, e a pasta fica no lugar do app
            if (origem != null) origem.remove(it);
            int pos = lista.indexOf(alvo);
            lista.set(pos, it);
            it.apps.add(alvo);
            pegado = null; pegadoNovo = false;
            d.salvar(); vibrar();
            falar(apps.nome(alvo.comp) + " entrou na pasta " + it.nome + ".");
            focarDepois = it; desenhar();
            return;
        }
        if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
        Dados.Item p = Dados.Item.pasta(nomeNovoDePasta());
        int pos = lista.indexOf(alvo);
        lista.set(pos, p);
        p.apps.add(alvo);
        p.apps.add(it);
        pegado = null; pegadoNovo = false;
        d.salvar(); vibrar();
        falar("Pasta nova com " + apps.nome(alvo.comp) + " e " + apps.nome(it.comp) + ". Para dar um nome, use a ação Renomear a pasta.");
        focarDepois = p;
        desenhar();
    }

    private String nomeNovoDePasta() {
        int n = 1;
        while (true) {
            String nome = "Pasta " + n;
            boolean existe = false;
            for (Dados.Item p : d.pastas()) if (nome.equals(p.nome)) existe = true;
            if (!existe) return nome;
            n++;
        }
    }

    private void escolherTela(Dados.Item it) {
        List<String> nomes = new ArrayList<>();
        for (int k = 0; k < d.telas.size(); k++) nomes.add(d.nomeDaTela(k) + (k == d.telaDe(it) ? " (está nela)" : ""));
        nomes.add("Uma tela nova, no fim");
        new AlertDialog.Builder(this).setTitle("Mover " + nomeDe(it) + " para")
                .setItems(nomes.toArray(new String[0]), (dlg, k) -> {
                    d.lembrar();
                    if (k == d.telas.size()) d.telas.add(new Dados.Tela());
                    List<Dados.Item> origem = d.listaDe(it);
                    if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                    d.telas.get(k).itens.add(it);
                    d.salvar(); vibrar();
                    falar(nomeDe(it) + " foi para o fim da " + d.nomeDaTela(k).toLowerCase(Locale.ROOT) + ".");
                    desenhar();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void escolherPasta(Dados.Item it) {
        List<Dados.Item> ps = new ArrayList<>();
        Dados.Item atual = d.pastaDe(it);
        for (Dados.Item p : d.pastas()) if (p != atual) ps.add(p);
        List<String> nomes = new ArrayList<>();
        for (Dados.Item p : ps) nomes.add(p.nome + ", na " + d.nomeDaTela(d.telaDe(p)).toLowerCase(Locale.ROOT));
        nomes.add("Uma pasta nova, nesta tela");
        new AlertDialog.Builder(this).setTitle("Pôr " + nomeDe(it) + " na pasta")
                .setItems(nomes.toArray(new String[0]), (dlg, k) -> {
                    if (k < ps.size()) {
                        d.lembrar();
                        List<Dados.Item> origem = gavetaAberta && d.listaDe(it) == null ? null : d.listaDe(it);
                        if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                        ps.get(k).apps.add(it);
                        d.salvar(); vibrar();
                        falar(nomeDe(it) + " foi para a pasta " + ps.get(k).nome + ".");
                        desenhar();
                    } else {
                        pedirTexto("Nome da pasta nova", nomeNovoDePasta(), nome -> {
                            d.lembrar();
                            List<Dados.Item> origem = d.listaDe(it);
                            int pos = origem == null ? -1 : origem.indexOf(it);
                            Dados.Item p = Dados.Item.pasta(nome);
                            List<Dados.Item> tela = d.telas.get(telaAtual).itens;
                            if (origem == tela && pos >= 0) tela.set(pos, p);
                            else {
                                if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                                tela.add(p);
                            }
                            p.apps.add(it);
                            d.salvar(); vibrar();
                            falar("Pasta " + nome + " criada com " + nomeDe(it) + ".");
                            focarDepois = p;
                            desenhar();
                        });
                    }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void tirarDaPasta(Dados.Item it) {
        Dados.Item p = d.pastaDe(it);
        if (p == null) return;
        int tl = d.telaDe(p);
        d.lembrar();
        p.apps.remove(it);
        List<Dados.Item> tela = d.telas.get(tl).itens;
        tela.add(tela.indexOf(p) + 1, it);
        if (p.apps.isEmpty()) { tela.remove(p); if (pastaAberta == p) pastaAberta = null; }
        d.salvar(); vibrar();
        falar(apps.nome(it.comp) + " saiu da pasta e ficou logo depois dela, na " + d.nomeDaTela(tl).toLowerCase(Locale.ROOT) + ".");
        desenhar();
    }

    private void renomearPasta(Dados.Item p) {
        pedirTexto("Nome da pasta", p.nome, nome -> {
            d.lembrar();
            p.nome = nome;
            d.salvar();
            falar("A pasta agora se chama " + nome + ".");
            focarDepois = p;
            desenhar();
        });
    }

    private void desfazerPasta(Dados.Item p) {
        new AlertDialog.Builder(this).setTitle("Desfazer a pasta " + p.nome + "?")
                .setMessage("Os " + p.apps.size() + " apps dela ficam soltos na tela, no lugar da pasta.")
                .setPositiveButton("Desfazer a pasta", (dlg, k) -> {
                    d.lembrar();
                    List<Dados.Item> tela = d.listaDe(p);
                    if (tela == null) return;
                    int pos = tela.indexOf(p);
                    tela.remove(pos);
                    tela.addAll(pos, p.apps);
                    if (pastaAberta == p) pastaAberta = null;
                    d.salvar(); vibrar();
                    falar("Pasta desfeita. Os apps ficaram no lugar dela.");
                    desenhar();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void tirarDaTela(Dados.Item it, List<Dados.Item> lista) {
        d.lembrar();
        lista.remove(it);
        apagarPastaSeVazia(lista);
        d.salvar(); vibrar();
        falar(apps.nome(it.comp) + " saiu da tela. Continua em Todos os apps.");
        desenhar();
    }

    // ---------------------------------------------------------------- Telas, pastas e gaveta

    private void irParaTela(int k) {
        if (k < 0 || k >= d.telas.size()) { falar(k < 0 ? "Esta é a primeira tela." : "Esta é a última tela."); return; }
        telaAtual = k;
        pastaAberta = null;
        desenhar();
        rolagem.scrollTo(0, 0);
        Dados.Tela t = d.telas.get(k);
        falar(d.nomeDaTela(k) + " de " + d.telas.size() + ", " + quantos(t.itens.size()) + (pegado != null ? ". Ainda movendo " + nomeDe(pegado) + "." : ""));
    }

    private void abrirPasta(Dados.Item p) {
        pastaAberta = p;
        int tl = d.telaDe(p);
        if (tl >= 0) telaAtual = tl;
        desenhar();
        rolagem.scrollTo(0, 0);
        focarTitulo();
    }

    private void fecharPasta() {
        Dados.Item era = pastaAberta;
        pastaAberta = null;
        focarDepois = era;
        desenhar();
    }

    private void abrirGaveta() {
        gavetaAberta = true;
        filtro = "";
        if (busca != null) busca.setText("");
        desenhar();
        rolagem.scrollTo(0, 0);
        focarTitulo();
    }

    private void fecharGaveta() {
        gavetaAberta = false;
        esconderTeclado();
        desenhar();
        focarTitulo();
    }

    private View linhaDaGaveta(Apps.App a) {
        TextView v = new TextView(this);
        v.setText(a.nome);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(4, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinHeight(dp(56));
        v.setPadding(dp(8), dp(6), dp(8), dp(6));
        Drawable ic = a.icone();
        if (ic != null) { ic = ic.mutate(); ic.setBounds(0, 0, dp(40), dp(40)); v.setCompoundDrawables(ic, null, null, null); v.setCompoundDrawablePadding(dp(14)); }
        Dados.Item onde = d.achar(a.comp);
        String lugar;
        if (onde == null) lugar = "não está em nenhuma tela";
        else {
            Dados.Item p = d.pastaDe(onde);
            lugar = (p != null ? "na pasta " + p.nome + ", " : "") + "na " + d.nomeDaTela(d.telaDe(onde)).toLowerCase(Locale.ROOT);
        }
        v.setContentDescription(a.nome + ", " + lugar);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> {
            Rect r = new Rect(); x.getGlobalVisibleRect(r);
            if (!apps.abrir(a.comp, r)) falar("Não consegui abrir " + a.nome + ".");
        });
        List<Object[]> as = new ArrayList<>();
        as.add(new Object[]{A_POR_NESTA_TELA, onde == null ? "Pôr no fim da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) : "Mover para o fim da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT)});
        as.add(new Object[]{A_MOVER, "Pegar e escolher o lugar nas telas"});
        as.add(new Object[]{A_OUTRA_TELA, "Pôr em outra tela"});
        as.add(new Object[]{A_POR_PASTA, "Pôr numa pasta"});
        if (onde != null) as.add(new Object[]{A_IR_ATE, "Ir até ele nas telas"});
        as.add(new Object[]{A_INFO, "Informações do app"});
        as.add(new Object[]{A_DESINSTALAR, "Desinstalar"});
        java.util.function.IntConsumer fazerGaveta = id -> {
            Dados.Item item = onde != null ? onde : Dados.Item.app(a.comp);
            switch (id) {
                case A_POR_NESTA_TELA: {
                    d.lembrar();
                    List<Dados.Item> origem = d.listaDe(item);
                    if (origem != null) { origem.remove(item); apagarPastaSeVazia(origem); }
                    d.telas.get(telaAtual).itens.add(item);
                    d.salvar(); vibrar();
                    falar(a.nome + " foi para o fim da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + ".");
                    compFocarDepois = a.comp; desenharGavetaDeNovo();
                    break;
                }
                case A_MOVER: pegar(item, onde == null); break;
                case A_OUTRA_TELA: escolherTela(item); break;
                case A_POR_PASTA: escolherPasta(item); break;
                case A_IR_ATE: {
                    gavetaAberta = false; esconderTeclado();
                    Dados.Item p = d.pastaDe(item);
                    telaAtual = Math.max(0, d.telaDe(item));
                    pastaAberta = p;
                    focarDepois = item;
                    desenhar();
                    break;
                }
                case A_INFO: apps.informacoes(a.comp); break;
                case A_DESINSTALAR: apps.desinstalar(a.comp); break;
            }
        };
        v.setOnLongClickListener(x -> {
            String[] nomes = new String[as.size()];
            for (int k = 0; k < nomes.length; k++) nomes[k] = (String) as.get(k)[1];
            new AlertDialog.Builder(this).setTitle(a.nome).setItems(nomes, (dlg, k) -> fazerGaveta.accept((Integer) as.get(k)[0]))
                    .setNegativeButton("Fechar", null).show();
            return true;
        });
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, "abrir"));
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                for (Object[] x : as) info.addAction(new AccessibilityAction((Integer) x[0], (String) x[1]));
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                for (Object[] x : as) if ((Integer) x[0] == acao) { fazerGaveta.accept(acao); return true; }
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        v.setTag(a.comp);
        return v;
    }

    private void desenharGavetaDeNovo() {
        if (!gavetaAberta) { desenhar(); return; }
        refiltrar.run();
        focarPendente();
    }

    // ---------------------------------------------------------------- Opções

    private void opcoesTela() {
        List<Object[]> op = new ArrayList<>();
        op.add(new Object[]{"Nova tela depois desta", (Runnable) () -> {
            d.lembrar(); d.telas.add(telaAtual + 1, new Dados.Tela()); d.salvar(); irParaTela(telaAtual + 1); }});
        op.add(new Object[]{"Dar nome a esta tela", (Runnable) () -> pedirTexto("Nome da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + " (pode ficar vazio)", d.telas.get(telaAtual).nome, nome -> {
            d.lembrar(); d.telas.get(telaAtual).nome = nome; d.salvar(); desenhar(); falar("Agora é " + d.nomeDaTela(telaAtual) + "."); }, true)});
        op.add(new Object[]{"Ir para outra tela", (Runnable) this::escolherIrParaTela});
        if (telaAtual > 0) op.add(new Object[]{"Mudar esta tela de lugar: uma para a esquerda", (Runnable) () -> trocarTela(-1)});
        if (telaAtual < d.telas.size() - 1) op.add(new Object[]{"Mudar esta tela de lugar: uma para a direita", (Runnable) () -> trocarTela(1)});
        if (d.telas.size() > 1) op.add(new Object[]{"Apagar esta tela (os itens vão para outra tela)", (Runnable) this::apagarTela});
        op.add(new Object[]{"Ordenar esta tela pelo nome", (Runnable) () -> ordenar(d.telas.get(telaAtual).itens)});
        op.add(new Object[]{"Ouvir tudo o que tem nesta tela", (Runnable) this::lerTela});
        if (d.podeDesfazer()) op.add(new Object[]{"Desfazer a última mudança", (Runnable) () -> {
            if (d.desfazer()) { sincronizar(); falar("Desfeito."); desenhar(); } }});
        op.add(new Object[]{"Colunas: " + d.colunas, (Runnable) () -> escolherNumero()});
        op.add(new Object[]{"Tamanho dos ícones: " + new String[]{"pequeno", "normal", "grande"}[d.tamanho], (Runnable) () ->
                new AlertDialog.Builder(this).setTitle("Tamanho dos ícones").setItems(new String[]{"Pequeno", "Normal", "Grande"}, (x, k) -> { d.tamanho = k; d.salvar(); desenhar(); }).show()});
        op.add(new Object[]{d.mostrarNomes ? "Esconder os nomes embaixo dos ícones" : "Mostrar os nomes embaixo dos ícones", (Runnable) () -> {
            d.mostrarNomes = !d.mostrarNomes; d.salvar(); desenhar(); falar(d.mostrarNomes ? "Nomes aparecendo." : "Só os ícones. O leitor de tela continua falando os nomes."); }});
        op.add(new Object[]{d.novosNaTela ? "Apps instalados: hoje vão para a última tela. Trocar para não pôr" : "Apps instalados: hoje ficam só em Todos os apps. Trocar para pôr na última tela", (Runnable) () -> {
            d.novosNaTela = !d.novosNaTela; d.salvar(); falar(d.novosNaTela ? "Apps novos vão para a última tela." : "Apps novos ficam só em Todos os apps."); }});
        op.add(new Object[]{"Trocar o papel de parede", (Runnable) () -> {
            try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Papel de parede")); } catch (Exception e) { falar("Não achei onde trocar o papel de parede."); } }});
        op.add(new Object[]{"Tornar este o lançador do celular", (Runnable) this::virarPadrao});
        op.add(new Object[]{"Como usar", (Runnable) this::ajuda});
        String[] nomes = new String[op.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) op.get(k)[0];
        new AlertDialog.Builder(this).setTitle("Opções da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT))
                .setItems(nomes, (x, k) -> ((Runnable) op.get(k)[1]).run())
                .setNegativeButton("Fechar", null).show();
    }

    private void opcoesPasta() {
        Dados.Item p = pastaAberta;
        if (p == null) return;
        String[] nomes = {"Renomear a pasta", "Ordenar a pasta pelo nome", "Ouvir tudo o que tem na pasta", "Desfazer a pasta", "Fechar a pasta"};
        new AlertDialog.Builder(this).setTitle("Pasta " + p.nome).setItems(nomes, (x, k) -> {
            if (k == 0) renomearPasta(p);
            else if (k == 1) ordenar(p.apps);
            else if (k == 2) lerTela();
            else if (k == 3) desfazerPasta(p);
            else fecharPasta();
        }).setNegativeButton("Fechar", null).show();
    }

    private void escolherNumero() {
        String[] ns = {"3", "4", "5", "6"};
        new AlertDialog.Builder(this).setTitle("Colunas").setItems(ns, (x, k) -> {
            d.colunas = k + 3; d.salvar(); desenhar(); falar(d.colunas + " colunas."); }).show();
    }

    private void escolherIrParaTela() {
        String[] nomes = new String[d.telas.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = d.nomeDaTela(k) + ", " + quantos(d.telas.get(k).itens.size());
        new AlertDialog.Builder(this).setTitle("Ir para").setItems(nomes, (x, k) -> irParaTela(k)).setNegativeButton("Cancelar", null).show();
    }

    private void trocarTela(int lado) {
        int k = telaAtual + lado;
        if (k < 0 || k >= d.telas.size()) return;
        d.lembrar();
        Dados.Tela t = d.telas.remove(telaAtual);
        d.telas.add(k, t);
        telaAtual = k;
        d.salvar();
        desenhar();
        falar("Agora esta é a " + d.nomeDaTela(k).toLowerCase(Locale.ROOT) + ".");
    }

    private void apagarTela() {
        Dados.Tela t = d.telas.get(telaAtual);
        int destino = telaAtual > 0 ? telaAtual - 1 : 1;
        String msg = t.itens.isEmpty() ? "A tela está vazia." : "Os " + quantos(t.itens.size()) + " vão para o fim da " + d.nomeDaTela(destino).toLowerCase(Locale.ROOT) + ".";
        new AlertDialog.Builder(this).setTitle("Apagar a " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + "?").setMessage(msg)
                .setPositiveButton("Apagar a tela", (x, k) -> {
                    d.lembrar();
                    d.telas.get(destino).itens.addAll(t.itens);
                    d.telas.remove(t);
                    telaAtual = Math.max(0, Math.min(destino, d.telas.size() - 1));
                    d.salvar();
                    desenhar();
                    falar("Tela apagada. Agora na " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + ".");
                }).setNegativeButton("Cancelar", null).show();
    }

    private void ordenar(List<Dados.Item> lista) {
        d.lembrar();
        Collator c = Collator.getInstance(new Locale("pt", "BR"));
        c.setStrength(Collator.PRIMARY);
        lista.sort((a, b) -> c.compare(a.ePasta() ? a.nome : apps.nome(a.comp), b.ePasta() ? b.nome : apps.nome(b.comp)));
        d.salvar();
        desenhar();
        falar("Em ordem pelo nome.");
    }

    private void lerTela() {
        List<Dados.Item> l = pastaAberta != null ? pastaAberta.apps : d.telas.get(telaAtual).itens;
        if (l.isEmpty()) { falar("Vazia."); return; }
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < l.size(); k++) s.append(k > 0 ? "; " : "").append(nomeDe(l.get(k)));
        new AlertDialog.Builder(this).setTitle(pastaAberta != null ? "Pasta " + pastaAberta.nome : d.nomeDaTela(telaAtual)).setMessage(s.toString() + ".")
                .setPositiveButton("Fechar", null).show();
    }

    private void virarPadrao() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); } catch (Exception x) { falar("Abra os Ajustes do Android, Apps, Apps padrão, Tela inicial."); return; }
        }
        falar("Escolha Lançador Acessível como tela inicial.");
    }

    private void ajuda() {
        String t = "Cada tela tem apps e pastas. Toque duas vezes para abrir.\n\n"
                + "Para organizar com o TalkBack, use as ações do item (deslize para cima ou para baixo, ou abra o menu de ações; tocar duas vezes e segurar também mostra todas):\n"
                + "• Mover uma casa para trás ou para a frente, uma linha para cima ou para baixo, para o começo ou o fim.\n"
                + "• Mover para outra tela, ou Pôr numa pasta.\n"
                + "• Mover: pega o item. Depois, em qualquer outro item: Soltar antes deste, Soltar depois deste, ou Juntar numa pasta. Dá para trocar de tela e abrir pastas segurando o item. Soltar no fim fica na barra de cima, e no título da tela.\n\n"
                + "Trocar de tela: botões Tela anterior e Próxima tela, as ações do título da tela, ou deslizar com dois dedos para os lados.\n\n"
                + "Pastas: juntar dois apps cria uma pasta. Dentro da pasta, os mesmos movimentos, e Tirar da pasta.\n\n"
                + "Todos os apps: lista em ordem, com busca. Cada app diz onde está e tem ações para pôr na tela, numa pasta, ou ir até ele.\n\n"
                + "Opções: nova tela, nome da tela, mudar a tela de lugar, apagar, ordenar, colunas, tamanho, desfazer a última mudança.\n\n"
                + "Quem enxerga: segure um ícone e arraste. Soltar no meio de outro junta numa pasta; nas bordas, fica antes ou depois. Parar sobre Tela anterior ou Próxima tela troca de tela. Deslizar para os lados troca de tela.";
        new AlertDialog.Builder(this).setTitle("Como usar").setMessage(t).setPositiveButton("Fechar", null).show();
    }

    // ---------------------------------------------------------------- Arrastar (quem enxerga)

    private void comecarArraste(Dados.Item it, View v) {
        pegado = it;
        pegadoNovo = false;
        arrastando = true;
        vibrar();
        v.startDragAndDrop(ClipData.newPlainText("item", nomeDe(it)), new View.DragShadowBuilder(v), it, View.DRAG_FLAG_OPAQUE);
        desenharBarraMover();
        raiz.setOnDragListener((x, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP) return false; // solto fora de um item: nada muda
            if (e.getAction() == DragEvent.ACTION_DRAG_ENDED) {
                arrastando = false;
                h.removeCallbacks(fecharArrastando);
                // quem soltou num lugar válido já limpou o pegado; senão, cancela
                h.post(() -> { if (pegado != null) { pegado = null; pegadoNovo = false; desenhar(); } });
            }
            return true;
        });
    }

    /** Parar arrastando sobre Tela anterior / Próxima tela troca de tela. */
    private void trocaAoArrastar(View b, int lado) {
        Runnable troca = () -> { if (arrastando) irParaTela(telaAtual + lado); };
        b.setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED: return true;
                case DragEvent.ACTION_DRAG_ENTERED: h.postDelayed(troca, 650); v.setAlpha(0.6f); return true;
                case DragEvent.ACTION_DRAG_EXITED: case DragEvent.ACTION_DRAG_ENDED: case DragEvent.ACTION_DROP:
                    h.removeCallbacks(troca); v.setAlpha(1f); return true;
            }
            return true;
        });
    }

    // ---------------------------------------------------------------- Ajudantes

    private Drawable iconeDaPasta(Dados.Item p) {
        int t = tamIcone();
        Bitmap b = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
        fundo.setColor(0xCC2A3350);
        c.drawRoundRect(new RectF(0, 0, t, t), t * 0.24f, t * 0.24f, fundo);
        int m = Math.round(t * 0.1f), q = (t - 3 * m) / 2;
        for (int k = 0; k < Math.min(4, p.apps.size()); k++) {
            Apps.App a = apps.app(p.apps.get(k).comp);
            Drawable ic = a == null ? null : a.icone();
            if (ic == null) continue;
            Drawable dd = ic.getConstantState() != null ? ic.getConstantState().newDrawable().mutate() : ic;
            int x = m + (k % 2) * (q + m), y = m + (k / 2) * (q + m);
            dd.setBounds(x, y, x + q, y + q);
            dd.draw(c);
        }
        return new BitmapDrawable(getResources(), b);
    }

    private boolean leitorLigado() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
    }

    private void falar(String t) {
        raiz.announceForAccessibility(t);
        aviso.setText(t);
        aviso.setVisibility(View.VISIBLE);
        h.removeCallbacks(esconderAviso);
        h.postDelayed(esconderAviso, Math.min(9000, 3000 + t.length() * 45));
    }
    private final Runnable esconderAviso = () -> aviso.setVisibility(View.GONE);

    private void vibrar() { raiz.performHapticFeedback(HapticFeedbackConstants.CONFIRM); }

    private void focarPendente() {
        final Dados.Item alvo = focarDepois;
        final String comp = compFocarDepois;
        focarDepois = null;
        compFocarDepois = null;
        if (alvo == null && comp == null) return;
        h.postDelayed(() -> {
            View v = null;
            if (alvo != null) v = vistas.get(alvo);
            if (v == null && comp != null) for (int k = 0; k < conteudo.getChildCount(); k++) if (comp.equals(conteudo.getChildAt(k).getTag())) v = conteudo.getChildAt(k);
            if (v == null) return;
            final View alvoV = v;
            alvoV.requestRectangleOnScreen(new Rect(0, 0, alvoV.getWidth(), alvoV.getHeight()), false);
            alvoV.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }, 120);
    }

    private void focarTitulo() {
        h.postDelayed(() -> titulo.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null), 150);
    }

    private void esconderTeclado() {
        if (busca == null) return;
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(busca.getWindowToken(), 0);
    }

    interface AoTexto { void ok(String t); }
    private void pedirTexto(String rotulo, String valor, AoTexto ao) { pedirTexto(rotulo, valor, ao, false); }
    private void pedirTexto(String rotulo, String valor, AoTexto ao, boolean podeVazio) {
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
                    if (t.isEmpty() && !podeVazio) { falar("O nome não pode ficar vazio."); return; }
                    ao.ok(t);
                })
                .setNegativeButton("Cancelar", null).create();
        dlg.setOnShowListener(x -> { e.requestFocus(); });
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
    }

    // ---------------------------------------------------------------- Teclas e voltar

    @Override
    public void onBackPressed() {
        if (pegado != null) { cancelarMovimento(); return; }
        if (gavetaAberta) { fecharGaveta(); return; }
        if (pastaAberta != null) { fecharPasta(); return; }
        // na tela inicial, voltar não faz nada (é o lançador)
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { onBackPressed(); return true; }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return true;
        return super.dispatchKeyEvent(e);
    }

    /** Botão de início apertado com o lançador já aberto: fecha o que estiver aberto e volta à primeira tela. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (!Intent.ACTION_MAIN.equals(i.getAction())) return;
        boolean jaNaFrente = hasWindowFocus();
        if (pegado != null) { pegado = null; pegadoNovo = false; }
        if (gavetaAberta) { gavetaAberta = false; esconderTeclado(); }
        pastaAberta = null;
        if (jaNaFrente) telaAtual = 0;
        desenhar();
        if (jaNaFrente) falar(d.nomeDaTela(0) + ".");
    }

    // ---------------------------------------------------------------- Deslizar para os lados troca de tela

    /** Raiz que percebe o deslizar para os lados (um ou dois dedos) sem atrapalhar o toque nos itens. */
    private class Raiz extends FrameLayout {
        private float x0, y0;
        private long t0;
        private boolean decidido, lateral;
        private final int toque = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();

        Raiz(Context c) { super(c); }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (gavetaAberta || pastaAberta != null || arrastando) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getX(); y0 = e.getY(); t0 = e.getEventTime(); decidido = false; lateral = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (decidido) return lateral;
                    float dx = e.getX() - x0, dy = e.getY() - y0;
                    if (Math.abs(dx) > toque * 2 || Math.abs(dy) > toque * 2) {
                        decidido = true;
                        lateral = Math.abs(dx) > Math.abs(dy) * 1.6f;
                    }
                    return lateral;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && lateral) {
                float dx = e.getX() - x0;
                if (Math.abs(dx) > dp(60) && e.getEventTime() - t0 < 900) irParaTela(telaAtual + (dx < 0 ? 1 : -1));
                lateral = false;
                return true;
            }
            return lateral || super.onTouchEvent(e);
        }
    }
}
