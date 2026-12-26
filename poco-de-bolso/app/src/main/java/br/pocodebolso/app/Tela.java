package br.pocodebolso.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Motor das telas: uma pilha de páginas numa Activity só. Cada página é uma função que põe títulos, textos e botões.
 * Ao abrir, o foco vai para o título; ao voltar, para o botão de onde a pessoa saiu (_padroes/acessibilidade.md).
 */
abstract class Tela extends Activity {
    interface Aceita<T> { void aceitar(T t); }
    static final class Pagina { String titulo, foco; Runnable montar; int rolagem; }

    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService fila = Executors.newSingleThreadExecutor();
    final ArrayDeque<Pagina> pilha = new ArrayDeque<>();
    Visual v;
    LinearLayout corpo;
    private ScrollView rolo;
    private TextView titulo, aviso;
    private Button voltar;
    private int geracao, trabalhos;
    private boolean viva = true;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); moldura(); }
    @Override protected void onDestroy() { viva = false; fila.shutdown(); super.onDestroy(); }

    void moldura() {
        v = new Visual(this);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        rolo = new ScrollView(this);
        rolo.setFillViewport(true);
        corpo = v.coluna();
        rolo.addView(corpo);
        raiz.addView(rolo, new LinearLayout.LayoutParams(-1, 0, 1));
        aviso = v.texto("", 16, Color.WHITE);
        aviso.setBackgroundColor(Color.parseColor("#2A1E5C"));
        aviso.setPadding(v.dp(20), v.dp(12), v.dp(20), v.dp(12));
        aviso.setVisibility(View.GONE);
        aviso.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        raiz.addView(aviso);
        voltar = v.botao("Voltar", false, this::voltarPagina);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) voltar.getLayoutParams();
        p.setMargins(v.dp(20), v.dp(6), v.dp(20), v.dp(10));
        raiz.addView(voltar);
        v.mostrar(raiz);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::voltarPagina);
    }
    @Override public void onBackPressed() { voltarPagina(); }

    // ---------------------------------------------------------------- páginas

    void abrir(String nome, Runnable montar) {
        Pagina atual = pilha.peek();
        if (atual != null) atual.rolagem = rolo.getScrollY();
        Pagina p = new Pagina();
        p.titulo = nome; p.montar = montar;
        pilha.push(p);
        desenhar(true);
    }
    void voltarPagina() {
        if (pilha.size() <= 1) { finish(); return; }
        pilha.pop();
        desenhar(false);
    }
    void inicio() { while (pilha.size() > 1) pilha.pop(); desenhar(false); }
    /** Refaz a página atual e devolve o foco ao botão que foi tocado. */
    void redesenhar() { Pagina p = pilha.peek(); if (p != null) { p.rolagem = rolo.getScrollY(); desenhar(false); } }

    private void desenhar(boolean nova) {
        Pagina p = pilha.peek();
        if (p == null) return;
        geracao++;
        corpo.removeAllViews();
        titulo = v.titulo(p.titulo, 28);
        titulo.setFocusableInTouchMode(false);
        corpo.addView(titulo);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityPaneTitle(null);
        setTitle(p.titulo);
        voltar.setVisibility(pilha.size() > 1 ? View.VISIBLE : View.GONE);
        p.montar.run();
        View alvo = nova || p.foco == null ? titulo : achar(p.foco);
        final int y = nova ? 0 : p.rolagem;
        rolo.post(() -> rolo.scrollTo(0, y));
        focar(alvo == null ? titulo : alvo);
    }
    private View achar(String tag) {
        for (int i = 0; i < corpo.getChildCount(); i++) if (tag.equals(corpo.getChildAt(i).getTag())) return corpo.getChildAt(i);
        return null;
    }
    void focar(View x) {
        if (x == null) return;
        final int g = geracao;
        h.postDelayed(() -> {
            if (g != geracao || !viva) return;
            x.requestRectangleOnScreen(new Rect(0, 0, x.getWidth(), x.getHeight()), false);
            x.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }, 180);
    }
    void focarTitulo() { focar(titulo); }

    // ---------------------------------------------------------------- peças

    void secao(String t) { corpo.addView(v.titulo(t, 21)); }
    TextView texto(String t) { TextView x = v.texto(t, 17, v.suave); corpo.addView(x); return x; }

    /** Texto longo em parágrafos: o leitor passa um por vez, em vez de despejar tudo. */
    void textoLongo(String t, int max) {
        String[] l = t.split("\n");
        StringBuilder b = new StringBuilder();
        int n = 0, q = 0;
        for (String s : l) {
            if (n >= max) break;
            if (s.trim().isEmpty() || q >= 6) { if (b.length() > 0) { paragrafo(b.toString()); b.setLength(0); q = 0; } if (s.trim().isEmpty()) continue; }
            if (b.length() > 0) b.append('\n');
            b.append(s.length() > 1000 ? s.substring(0, 1000) + "..." : s);
            q++; n++;
        }
        if (b.length() > 0) paragrafo(b.toString());
        if (l.length > n) texto("Mostrei as primeiras " + n + " linhas de " + l.length + ". Copiar ou mandar leva tudo.");
    }
    private void paragrafo(String t) { corpo.addView(v.texto(t, 16, v.letra)); }

    Button botao(String t, Runnable r) { return botao(t, false, r); }
    Button botao(String t, boolean principal, Runnable r) { return por(t, t, principal, r); }
    /** Nome curto e o estado logo depois: "Shizuku, ligado". */
    Button entrada(String nome, String estado, Runnable r) { return por(nome, estado == null || estado.isEmpty() ? nome : nome + ", " + estado, false, r); }
    private Button por(String marca, String t, boolean principal, Runnable r) {
        Button b = v.botao(t, principal, () -> { Pagina p = pilha.peek(); if (p != null) p.foco = marca; r.run(); });
        b.setTag(marca);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        corpo.addView(b);
        return b;
    }
    CheckBox marca(String t, boolean ligada, Aceita<Boolean> ao) {
        CheckBox c = new CheckBox(this);
        c.setText(t); c.setTextSize(18); c.setTextColor(v.letra); c.setMinHeight(v.dp(56));
        c.setButtonTintList(android.content.res.ColorStateList.valueOf(v.escuro ? Color.parseColor("#F2B84B") : v.destaque));
        c.setChecked(ligada); c.setTag(t);
        c.setOnCheckedChangeListener((x, l) -> { Pagina p = pilha.peek(); if (p != null) p.foco = t; if (ao != null) ao.aceitar(l); });
        corpo.addView(c, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }
    void opcoes(String[] nomes, int atual, Aceita<Integer> ao) {
        for (int i = 0; i < nomes.length; i++) {
            final int k = i;
            RadioButton r = new RadioButton(this);
            r.setText(nomes[i]); r.setTextSize(18); r.setTextColor(v.letra); r.setMinHeight(v.dp(56));
            r.setButtonTintList(android.content.res.ColorStateList.valueOf(v.escuro ? Color.parseColor("#F2B84B") : v.destaque));
            r.setChecked(i == atual); r.setTag(nomes[i]);
            r.setOnClickListener(x -> { Pagina p = pilha.peek(); if (p != null) p.foco = nomes[k]; ao.aceitar(k); });
            corpo.addView(r, new LinearLayout.LayoutParams(-1, -2));
        }
    }
    EditText campo(String rotulo, String valor, boolean variasLinhas) {
        TextView l = v.texto(rotulo, 17, v.letra);
        EditText e = v.campo("");
        e.setText(valor);
        e.setId(View.generateViewId());
        l.setLabelFor(e.getId());
        if (variasLinhas) { e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); e.setMinLines(2); e.setGravity(Gravity.TOP); }
        else e.setSingleLine(true);
        corpo.addView(l); corpo.addView(e);
        return e;
    }

    // ---------------------------------------------------------------- falar, perguntar, trabalhar

    private final Runnable esconder = () -> aviso.setVisibility(View.GONE);
    void falar(String t) {
        if (!viva || titulo == null) return;
        titulo.announceForAccessibility(t);
        aviso.setText(t);
        aviso.setVisibility(View.VISIBLE);
        h.removeCallbacks(esconder);
        h.postDelayed(esconder, Math.min(9000, 3000 + t.length() * 45));
    }
    /** De qualquer linha de execução. */
    void andamento(String t) { h.post(() -> falar(t)); }

    void confirmar(String pergunta, String sim, Runnable r) {
        new AlertDialog.Builder(this).setMessage(pergunta).setPositiveButton(sim, (d, w) -> r.run()).setNegativeButton("Cancelar", null).show();
    }
    void escolher(String nome, String[] itens, Aceita<Integer> ao) {
        new AlertDialog.Builder(this).setTitle(nome).setItems(itens, (d, w) -> ao.aceitar(w)).setNegativeButton("Cancelar", null).show();
    }
    void perguntar(String rotulo, String valor, boolean numero, Aceita<String> ao) {
        EditText e = new EditText(this);
        e.setText(valor); e.setContentDescription(rotulo); e.setSelectAllOnFocus(true);
        if (numero) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(rotulo).setView(e)
                .setPositiveButton("OK", (x, w) -> { String t = e.getText().toString().trim(); if (!t.isEmpty()) ao.aceitar(t); }).setNegativeButton("Cancelar", null).create();
        d.setOnShowListener(x -> e.requestFocus());
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    /** Trabalho fora da linha principal, um por vez. O resultado só chega se a pessoa ainda está na mesma página. */
    <T> void fazer(String fala, Callable<T> trabalho, Aceita<T> ao) {
        if (trabalhos > 0) { falar("Ainda estou fazendo a tarefa anterior. Espere um pouco."); return; }
        if (fala != null) falar(fala);
        trabalhos++;
        final Pagina onde = pilha.peek();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        fila.execute(() -> {
            T r = null; Throwable erro = null;
            try { r = trabalho.call(); } catch (Throwable e) { erro = e; }
            final T rr = r; final Throwable ee = erro;
            h.post(() -> {
                trabalhos--;
                if (!viva) return;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (ee != null) { falar("Não deu: " + Dados.motivo(ee) + "."); return; }
                if (onde == pilha.peek()) ao.aceitar(rr); else falar("A tarefa anterior terminou.");
            });
        });
    }

    /** Roda um comando e fala "certo" ou o motivo da falha. */
    void comando(String fala, String cmd, String certo, Runnable depois) {
        fazer(fala, () -> Shell.rodar(cmd), s -> {
            String e = s.erro();
            if (e.isEmpty() && s.texto.matches("(?s).*(?:Exception|Failure|Error:).*")) e = s.texto;
            falar(e.isEmpty() ? certo : "Não deu: " + curto(e));
            if (e.isEmpty() && depois != null) depois.run();
        });
    }
    static String curto(String t) { return t.length() > 300 ? t.substring(0, 300) + "..." : t; }

    /** Página só para quem precisa do Shizuku: sem ele, explica e leva até lá. */
    boolean precisaShizuku() {
        if (Shell.pronto()) return false;
        texto("Esta parte precisa do Shizuku, que agora está assim: " + Shell.estado(this) + ".");
        botao("Abrir Shizuku e permissões", true, () -> ((MainActivity) this).paginaShizuku());
        return true;
    }

    void copiar(String t) {
        ClipboardManager c = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        try { c.setPrimaryClip(ClipData.newPlainText("Poco de Bolso", t.length() > 400_000 ? t.substring(0, 400_000) : t)); falar(t.length() > 400_000 ? "Copiei só o começo, o texto é grande demais. Mande como arquivo." : "Copiado."); }
        catch (Exception e) { falar("Não consegui copiar: " + Dados.motivo(e)); }
    }
    void compartilhar(String t) {
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t.length() > 300_000 ? t.substring(0, 300_000) : t), "Mandar")); }
        catch (Exception e) { falar("Não consegui abrir: " + Dados.motivo(e)); }
    }

    /** Mostra um resultado com copiar, guardar e mandar pro Claude. */
    void resultado(String nome, String t) {
        abrir(nome, () -> {
            botao("Copiar", true, () -> copiar(t));
            botao("Mandar pro Claude", () -> ((MainActivity) this).claude.previa(Dados.gravar(this, nome, t)));
            botao("Guardar nos relatórios", () -> { Dados.gravar(this, nome, t); falar("Guardado."); });
            botao("Compartilhar", () -> compartilhar(t));
            secao("Resposta");
            textoLongo(t.isEmpty() ? "O comando não respondeu nada. Isso costuma querer dizer que deu certo." : t, 300);
        });
    }

    /** Lista de marcar com aplicar. */
    void marcarVarios(String nome, String explica, List<String> rotulos, boolean[] ligadas, String acao, Aceita<boolean[]> ao) {
        final boolean[] m = ligadas.clone();
        abrir(nome, () -> {
            if (explica != null) texto(explica);
            botao(acao, true, () -> ao.aceitar(m));
            for (int i = 0; i < rotulos.size(); i++) { final int k = i; marca(rotulos.get(i), m[i], l -> m[k] = l); }
            if (rotulos.size() > 12) botao(acao + " ", true, () -> ao.aceitar(m));
        });
    }
    static List<String> nomes(List<Apps.App> l) { List<String> r = new ArrayList<>(); for (Apps.App a : l) r.add(a.nome); return r; }
}
