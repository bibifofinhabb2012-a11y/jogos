package br.brinca.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Brinca: buscar, navegar pelos resultados e ouvir (ou ver) o vídeo. Telas nativas, pensadas para o TalkBack;
 * o site só aparece em páginas escondidas que este app lê e controla.
 */
public class MainActivity extends Activity implements SensorEventListener {
    static volatile MainActivity ref;
    private static final int PEDIDO_VOZ = 11, PEDIDO_NOTIF = 12;
    private static final int T_IDADE = 0, T_BUSCA = 1, T_RESULT = 2, T_PLAYER = 3, T_FAV = 4, T_AJUSTES = 5;

    // cores
    private static final int FUNDO = Color.parseColor("#120E1A"), CARTAO = Color.parseColor("#201A2E"), CARTAO2 = Color.parseColor("#2B2340");
    private static final int TEXTO = Color.parseColor("#F4EFFA"), SUAVE = Color.parseColor("#B9AECB"), DESTAQUE = Color.parseColor("#F06292");

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout raiz, escondida;
    private LinearLayout corpo;
    private TextView faixa;
    private float escala = 1f;
    private int tela = -1;
    private Site site;
    private Atualizar atualizador;

    // busca e lista
    private String termo = "";
    private int pagina = 1;
    private boolean temProxima;
    private List<Item> itens = new ArrayList<>();
    private boolean buscando;

    // player
    private List<Item> fila = new ArrayList<>();
    private int indice;
    private WebView playerWeb;
    private TextView estadoPlayer;
    private Button botaoTocar;
    private boolean tocando, semVideo = true;
    private double tPos, tDur;
    private String tituloPlayer = "";
    private float taxa = 1f;
    private boolean soAudio;
    private long fimSono;
    private long ultimoPublicado;
    private boolean ultimoTocando;
    private boolean silenciado;
    private int semSinal;
    private String ultimoTexto = "";

    // ---------------------------------------------------------------- ciclo de vida
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ref = this;
        escala = Dados.ESCALAS[Dados.letra(this)];
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(FUNDO);
        escondida = new FrameLayout(this);
        raiz.addView(escondida, new FrameLayout.LayoutParams(2, 2));
        escondida.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setContentView(raiz);
        bordas();
        site = new Site(this);
        site.iniciar(escondida);
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAtualizacao;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // só depois da confirmação de idade (para a pergunta não aparecer antes)
        }
        Reg.a("app aberto, versão " + versao());
        if (!Dados.idadeOk(this)) mostrarIdade(); else mostrarBusca();
        try {
            String r = atualizador.acabouDeAtualizar();
            if (r != null && !r.isEmpty()) {
                JSONObject j = new JSONObject(r);
                falarDepois("Atualizado para a versão " + j.optString("versao") + ". " + j.optString("novidades"), 1500);
            }
        } catch (Exception e) { /* nada */ }
    }

    @Override protected void onResume() {
        super.onResume();
        ref = this; Atualizar.telaAberta = this; Atualizar.ouvinte = ouvinteAtualizacao;
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor ac = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (ac != null && Dados.chacoalhar(this)) sm.registerListener(this, ac, SensorManager.SENSOR_DELAY_UI);
    }

    @Override protected void onPause() {
        super.onPause();
        ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(this);
    }

    @Override protected void onDestroy() {
        if (ref == this) ref = null;
        fecharPlayer();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        switch (tela) {
            case T_PLAYER: fecharPlayer(); if (itens.isEmpty()) mostrarBusca(); else desenharResultados(true); break;
            case T_RESULT: site.cancelar(); mostrarBusca(); break;
            case T_FAV: case T_AJUSTES: mostrarBusca(); break;
            default: super.onBackPressed();
        }
    }

    private String versao() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    // ---------------------------------------------------------------- visual
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private float sp(float v) { return v * escala; }

    @SuppressWarnings("deprecation")
    private void bordas() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        else raiz.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) { w.setStatusBarContrastEnforced(false); w.setNavigationBarContrastEnforced(false); }
        if (Build.VERSION.SDK_INT >= 30) w.getInsetsController().setSystemBarsAppearance(0, android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        raiz.setOnApplyWindowInsetsListener((v, ins) -> {
            raiz.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(), ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            return ins;
        });
    }

    private GradientDrawable forma(int cor, int borda, int larguraBorda) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor); g.setCornerRadius(dp(16));
        if (larguraBorda > 0) g.setStroke(larguraBorda, borda);
        return g;
    }

    private Button botao(String texto, Runnable ao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(TEXTO);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(17));
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setMinHeight(dp(56));
        b.setMinimumHeight(dp(56));
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, forma(CARTAO2, DESTAQUE, dp(3)));
        st.addState(new int[]{android.R.attr.state_pressed}, forma(DESTAQUE, DESTAQUE, 0));
        st.addState(new int[]{}, forma(CARTAO, CARTAO2, dp(1)));
        b.setBackground(st);
        b.setStateListAnimator(null);
        b.setOnClickListener(v -> ao.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private TextView texto(String t, boolean suave) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(suave ? SUAVE : TEXTO);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(16));
        v.setPadding(dp(4), dp(6), dp(4), dp(6));
        return v;
    }

    private TextView cabecalho(String t) {
        TextView v = texto(t, false);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(26));
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(dp(4), dp(14), dp(4), dp(10));
        if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
        return v;
    }

    private TextView subtitulo(String t) {
        TextView v = texto(t, true);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(14));
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(dp(4), dp(18), dp(4), dp(4));
        if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
        return v;
    }

    /** Monta uma tela nova: faixa de aviso no alto (só visual), corpo que rola. */
    private LinearLayout nova(int qual) {
        tela = qual;
        raiz.removeAllViews();
        raiz.addView(escondida);
        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        corpo = new LinearLayout(this);
        corpo.setOrientation(LinearLayout.VERTICAL);
        corpo.setPadding(dp(16), dp(8), dp(16), dp(24));
        rolagem.addView(corpo, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        raiz.addView(rolagem, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        faixa = new TextView(this);
        faixa.setTextColor(Color.WHITE);
        faixa.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(15));
        faixa.setBackground(forma(DESTAQUE, 0, 0));
        faixa.setPadding(dp(16), dp(10), dp(16), dp(10));
        faixa.setVisibility(View.GONE);
        faixa.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        fl.topMargin = dp(8);
        raiz.addView(faixa, fl);
        return corpo;
    }

    private final Runnable esconderFaixa = () -> { if (faixa != null) faixa.setVisibility(View.GONE); };

    /** Fala (TalkBack) e mostra uma faixa curta que some. A faixa não é lida duas vezes. */
    private void falar(String t) {
        if (faixa == null || t == null || t.isEmpty()) return;
        faixa.announceForAccessibility(t);
        faixa.setText(t);
        faixa.setVisibility(View.VISIBLE);
        h.removeCallbacks(esconderFaixa);
        h.postDelayed(esconderFaixa, Math.min(8000, 2500 + t.length() * 45));
    }
    private void falarDepois(String t, long ms) { h.postDelayed(() -> falar(t), ms); }

    private void focar(View v) {
        if (v == null) return;
        h.postDelayed(() -> {
            v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), false);
            v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }, 200);
    }

    private void copiar(String rotulo, String t) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(rotulo, t));
    }

    private interface Acao { void faz(); }

    /** Botão com ações extras no menu de ações do TalkBack. */
    private Button botaoComAcoes(String texto, String falado, Runnable ao, String[] nomes, Runnable[] acoes) {
        Button b = botao(texto, ao);
        b.setContentDescription(falado);
        final int BASE = 0x7f0a0000;
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                for (int k = 0; k < nomes.length; k++) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(BASE + k, nomes[k]));
            }
            @Override public boolean performAccessibilityAction(View host, int a, Bundle args) {
                int k = a - BASE;
                if (k >= 0 && k < acoes.length) { acoes[k].run(); return true; }
                return super.performAccessibilityAction(host, a, args);
            }
        });
        return b;
    }

    // ---------------------------------------------------------------- tela: idade
    private void mostrarIdade() {
        LinearLayout c = nova(T_IDADE);
        TextView t = cabecalho("Brinca");
        c.addView(t);
        c.addView(texto("Este app dá acesso a conteúdo adulto. Para continuar, confirme que você tem 18 anos ou mais.", false));
        c.addView(texto("Tudo fica só no seu aparelho: o app não tem conta e não envia o que você busca.", true));
        c.addView(botao("Tenho 18 anos ou mais", () -> {
            Dados.p(this).edit().putBoolean("idade", true).apply();
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIDO_NOTIF);
            mostrarBusca();
        }));
        c.addView(botao("Sair", this::finish));
        focar(t);
    }

    // ---------------------------------------------------------------- tela: busca
    private EditText campo;

    private void mostrarBusca() {
        LinearLayout c = nova(T_BUSCA);
        c.addView(cabecalho("Brinca"));
        campo = new EditText(this);
        campo.setHint("Buscar");
        campo.setContentDescription("Buscar. Campo de texto");
        campo.setTextColor(TEXTO);
        campo.setHintTextColor(SUAVE);
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(18));
        campo.setSingleLine(true);
        campo.setInputType(InputType.TYPE_CLASS_TEXT);
        campo.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        campo.setPadding(dp(18), dp(12), dp(18), dp(12));
        campo.setMinHeight(dp(56));
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, forma(CARTAO2, DESTAQUE, dp(3)));
        st.addState(new int[]{}, forma(CARTAO, CARTAO2, dp(1)));
        campo.setBackground(st);
        campo.setOnEditorActionListener((v, a, e) -> { buscar(campo.getText().toString()); return true; });
        c.addView(campo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(botao("Buscar", () -> buscar(campo.getText().toString())));
        c.addView(botao("Falar a busca", this::ouvirBusca));
        List<String> hist = Dados.historico(this);
        if (!hist.isEmpty()) {
            c.addView(subtitulo("Buscas recentes"));
            for (String s : hist) c.addView(botao(s, () -> buscar(s)));
        }
        c.addView(subtitulo("Mais"));
        c.addView(botao("Favoritos", this::mostrarFavoritos));
        c.addView(botao("Ajustes", this::mostrarAjustes));
        focar(campo);
    }

    private void ouvirBusca() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga o que buscar");
            startActivityForResult(i, PEDIDO_VOZ);
        } catch (Exception e) {
            Reg.a("voz indisponível: " + e);
            falar("Não achei o reconhecimento de voz neste aparelho. Digite a busca.");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req == PEDIDO_VOZ && res == RESULT_OK && d != null) {
            ArrayList<String> r = d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty() && campo != null && tela == T_BUSCA) { campo.setText(r.get(0)); buscar(r.get(0)); }
        }
    }

    private void buscar(String t) {
        t = t == null ? "" : t.trim();
        if (t.isEmpty()) { falar("Digite ou fale o que buscar."); focar(campo); return; }
        termo = t; pagina = 1;
        Dados.lembrarBusca(this, t);
        buscarPagina();
    }

    private void buscarPagina() {
        buscando = true;
        LinearLayout c = nova(T_RESULT);
        TextView t = cabecalho("Buscando " + termo);
        c.addView(t);
        c.addView(botao("Cancelar", () -> { site.cancelar(); mostrarBusca(); }));
        falar("Buscando " + termo + ", página " + pagina);
        site.buscar(termo, pagina, new Site.Resposta() {
            @Override public void ok(List<Item> lista, boolean proxima) {
                if (tela != T_RESULT) return;
                buscando = false; itens = lista; temProxima = proxima;
                desenharResultados(false);
            }
            @Override public void erro(String motivo) {
                if (tela != T_RESULT) return;
                buscando = false;
                mostrarErro("Não consegui buscar", motivo);
            }
        });
        focar(t);
    }

    private void mostrarErro(String titulo, String motivo) {
        LinearLayout c = nova(T_RESULT);
        TextView t = cabecalho(titulo);
        c.addView(t);
        c.addView(texto(motivo, false));
        c.addView(botao("Tentar de novo", this::buscarPagina));
        c.addView(botao("Copiar relatório", () -> { copiar("relatório", Reg.relatorio(versao())); falar("Relatório copiado. Cole na conversa."); }));
        c.addView(botao("Voltar", this::mostrarBusca));
        falar(titulo + ". " + motivo);
        focar(t);
    }

    private void desenharResultados(boolean voltando) {
        LinearLayout c = nova(T_RESULT);
        TextView t = cabecalho(termo + ", página " + pagina);
        c.addView(t);
        if (itens.isEmpty()) c.addView(texto("Nenhum resultado.", false));
        for (int i = 0; i < itens.size(); i++) {
            final int k = i; final Item it = itens.get(i);
            String visivel = (i + 1) + ". " + it.t + (it.d.isEmpty() ? "" : "  ·  " + it.d);
            String falado = (i + 1) + ". " + it.falado() + (Dados.ehFavorito(this, it) ? ", favorito" : "");
            c.addView(botaoComAcoes(visivel, falado, () -> abrirPlayer(itens, k, Dados.soAudio(this)),
                    new String[]{"Só áudio", "Com vídeo", Dados.ehFavorito(this, it) ? "Tirar dos favoritos" : "Favoritar"},
                    new Runnable[]{() -> abrirPlayer(itens, k, true), () -> abrirPlayer(itens, k, false), () -> {
                        boolean f = Dados.alternarFavorito(this, it);
                        falar(f ? "Favoritado" : "Tirado dos favoritos");
                    }}));
        }
        Button prox = null;
        if (temProxima) { prox = botao("Próxima página", () -> { pagina++; buscarPagina(); }); c.addView(prox); }
        if (pagina > 1) c.addView(botao("Página anterior", () -> { pagina--; buscarPagina(); }));
        c.addView(botao("Nova busca", this::mostrarBusca));
        if (!voltando) falar(itens.size() + " resultados");
        focar(t);
    }

    // ---------------------------------------------------------------- tela: favoritos
    private void mostrarFavoritos() {
        LinearLayout c = nova(T_FAV);
        TextView t = cabecalho("Favoritos");
        c.addView(t);
        final List<Item> lista = Dados.favoritos(this);
        if (lista.isEmpty()) c.addView(texto("Nada aqui ainda. Em um resultado, abra o menu de ações do TalkBack e escolha Favoritar, ou use o botão Favoritar no player.", false));
        for (int i = 0; i < lista.size(); i++) {
            final int k = i; final Item it = lista.get(i);
            c.addView(botaoComAcoes((i + 1) + ". " + it.t, (i + 1) + ". " + it.falado(), () -> abrirPlayer(lista, k, Dados.soAudio(this)),
                    new String[]{"Tirar dos favoritos"}, new Runnable[]{() -> { Dados.alternarFavorito(this, it); falar("Tirado dos favoritos"); mostrarFavoritos(); }}));
        }
        c.addView(botao("Voltar", this::mostrarBusca));
        focar(t);
    }

    // ---------------------------------------------------------------- tela: ajustes
    private void mostrarAjustes() {
        LinearLayout c = nova(T_AJUSTES);
        TextView t = cabecalho("Ajustes");
        c.addView(t);
        interruptor(c, "Começar só com áudio", "soAudio", true);
        interruptor(c, "Tocar o próximo ao terminar", "proximoAuto", true);
        interruptor(c, "Chacoalhar para silenciar", "chacoalhar", true);
        interruptor(c, "Notificação discreta", "notifNeutra", true);
        interruptor(c, "Lembrar buscas recentes", "guardarBuscas", true);
        c.addView(subtitulo("Tamanho da letra"));
        for (int i = 0; i < Dados.NOMES_LETRA.length; i++) {
            final int k = i;
            Button b = botao(Dados.NOMES_LETRA[i] + (Dados.letra(this) == i ? ", marcada" : ""), () -> {
                Dados.p(this).edit().putInt("letra", k).apply();
                escala = Dados.ESCALAS[k];
                mostrarAjustes();
                falar("Letra " + Dados.NOMES_LETRA[k].toLowerCase(Locale.ROOT));
            });
            c.addView(b);
        }
        c.addView(subtitulo("Manutenção"));
        c.addView(botao("Apagar buscas recentes", () -> { Dados.limparBuscas(this); falar("Buscas apagadas"); }));
        c.addView(botao("Copiar relatório de erros", () -> { copiar("relatório", Reg.relatorio(versao())); falar("Relatório copiado. Cole na conversa."); }));
        c.addView(botao("Verificar atualização", () -> { falar("Verificando"); atualizador.verificar(); }));
        c.addView(texto("Versão " + versao(), true));
        c.addView(botao("Voltar", this::mostrarBusca));
        focar(t);
    }

    private void interruptor(LinearLayout c, String nome, String chave, boolean padrao) {
        boolean ligado = Dados.p(this).getBoolean(chave, padrao);
        Button b = botao(nome + ", " + (ligado ? "ligado" : "desligado"), () -> {
            boolean novo = !Dados.p(this).getBoolean(chave, padrao);
            Dados.p(this).edit().putBoolean(chave, novo).apply();
            mostrarAjustes();
            falar(nome + ", " + (novo ? "ligado" : "desligado"));
        });
        c.addView(b);
    }

    // atualização automática: verificar, baixar e instalar em sequência
    private final Atualizar.Ouvinte ouvinteAtualizacao = new Atualizar.Ouvinte() {
        @Override public void verificada(JSONObject j, String erro) {
            if (j == null) { falar("Não consegui verificar a atualização. " + erro); Reg.a("atualização: " + erro); return; }
            if (j.optInt("versionCode") <= j.optInt("instalada")) { falar("Você já tem a versão mais nova."); return; }
            falar("Versão " + j.optString("versionName") + " disponível. Baixando.");
            if (j.optBoolean("baixada")) atualizador.instalar(); else atualizador.baixar();
        }
        @Override public void progresso(int pct) { }
        @Override public void baixada(boolean ok, String erro) {
            if (ok) { falar("Baixada. Instalando."); atualizador.instalar(); }
            else { falar("Não consegui baixar. " + erro); Reg.a("download: " + erro); }
        }
        @Override public void resultado(String tipo, String erro) {
            if ("permissao".equals(tipo)) falar("Permita instalar apps deste app e toque em verificar de novo.");
            else if ("perguntar".equals(tipo)) falar("Confirme a instalação na tela do sistema.");
            else if ("cancelada".equals(tipo)) falar("Instalação cancelada.");
            else if ("erro".equals(tipo)) { falar("A instalação falhou. " + erro); Reg.a("instalação: " + erro); }
        }
    };

    // ---------------------------------------------------------------- player
    private class Ponte {
        @JavascriptInterface public void estado(String j) { h.post(() -> chegouEstado(j)); }
        @JavascriptInterface public void acabou() { h.post(MainActivity.this::acabouVideo); }
        @JavascriptInterface public void log(String t) { Reg.a("página: " + t); }
    }

    private void abrirPlayer(List<Item> lista, int k, boolean audio) {
        fila = new ArrayList<>(lista); indice = k; soAudio = audio;
        desenharPlayer();
        tocarIndice(k);
    }

    private void desenharPlayer() {
        LinearLayout c = nova(T_PLAYER);
        c.addView(cabecalho("Player"));
        estadoPlayer = texto("Carregando", false);
        estadoPlayer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // muda a cada segundo: quem quer ouvir usa "Dizer posição"
        c.addView(estadoPlayer);
        botaoTocar = botao("Pausar", this::alternar);
        c.addView(botaoTocar);
        LinearLayout par = new LinearLayout(this);
        par.setOrientation(LinearLayout.HORIZONTAL);
        par.addView(meia("Voltar 10 segundos", () -> pular(-10)), meiaLp());
        par.addView(meia("Avançar 10 segundos", () -> pular(10)), meiaLp());
        c.addView(par);
        c.addView(botao("Dizer posição", this::dizerPosicao));
        LinearLayout par2 = new LinearLayout(this);
        par2.setOrientation(LinearLayout.HORIZONTAL);
        par2.addView(meia("Anterior", () -> trocar(-1)), meiaLp());
        par2.addView(meia("Próximo", () -> trocar(1)), meiaLp());
        c.addView(par2);
        c.addView(botao("Velocidade " + formatarTaxa(taxa), () -> {
            float[] v = {0.75f, 1f, 1.25f, 1.5f, 2f};
            int p = 0; for (int i = 0; i < v.length; i++) if (Math.abs(v[i] - taxa) < 0.01f) p = i;
            taxa = v[(p + 1) % v.length];
            js("window.__b&&__b.cmd('rate'," + taxa + ")");
            desenharPlayerControlesMantendo("Velocidade " + formatarTaxa(taxa));
        }));
        c.addView(botao(soAudio ? "Modo: só áudio. Mudar para vídeo" : "Modo: com vídeo. Mudar para só áudio", () -> { soAudio = !soAudio; ajustarJanelaVideo(); desenharPlayerControlesMantendo(soAudio ? "Só áudio" : "Com vídeo"); }));
        c.addView(botao(fimSono > System.currentTimeMillis() ? "Timer de sono: " + (int) Math.ceil((fimSono - System.currentTimeMillis()) / 60000.0) + " minutos. Mudar" : "Timer de sono: desligado. Mudar", () -> {
            int[] op = {0, 15, 30, 60};
            long resta = fimSono - System.currentTimeMillis();
            int atual = resta <= 0 ? 0 : resta <= 15 * 60000L ? 15 : resta <= 30 * 60000L ? 30 : 60;
            int prox = 0; for (int i = 0; i < op.length; i++) if (op[i] == atual) prox = (i + 1) % op.length;
            fimSono = op[prox] == 0 ? 0 : System.currentTimeMillis() + op[prox] * 60000L;
            desenharPlayerControlesMantendo(op[prox] == 0 ? "Timer desligado" : "Vai pausar em " + op[prox] + " minutos");
        }));
        final Item atual = fila.get(indice);
        c.addView(botao(Dados.ehFavorito(this, atual) ? "Tirar dos favoritos" : "Favoritar", () -> {
            boolean f = Dados.alternarFavorito(this, atual);
            desenharPlayerControlesMantendo(f ? "Favoritado" : "Tirado dos favoritos");
        }));
        c.addView(botao("Silenciar já", this::silenciarJa));
        c.addView(botao("Voltar à lista", () -> onBackPressed()));
        // a janela do vídeo vem por último; no modo só áudio fica minúscula e invisível
        if (playerWeb == null) {
            Nav.carregarConfig(this);
            playerWeb = Nav.criar(this, new Ponte(), (w, url) -> h.post(() -> w.evaluateJavascript(Nav.lerAsset(this, "controle.js"), null)));
        }
        if (playerWeb.getParent() != null) ((ViewGroup) playerWeb.getParent()).removeView(playerWeb);
        c.addView(playerWeb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        ajustarJanelaVideo();
        atualizarTextoPlayer();
    }

    private void desenharPlayerControlesMantendo(String aviso) {
        // refaz a tela sem recarregar o vídeo e devolve o foco ao botão certo
        desenharPlayer();
        falar(aviso);
    }

    private Button meia(String t, Runnable r) {
        Button b = botao(t.replace(" segundos", " s"), r);
        b.setContentDescription(t);
        b.setLayoutParams(meiaLp());
        return b;
    }
    private LinearLayout.LayoutParams meiaLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), dp(6), dp(3), dp(6));
        return lp;
    }

    private void ajustarJanelaVideo() {
        if (playerWeb == null) return;
        ViewGroup.LayoutParams lp = playerWeb.getLayoutParams();
        if (lp == null) return;
        lp.height = soAudio ? dp(2) : dp(230);
        playerWeb.setLayoutParams(lp);
        playerWeb.setAlpha(soAudio ? 0f : 1f);
    }

    private String formatarTaxa(float t) { return (t == (int) t ? String.valueOf((int) t) : String.valueOf(t)).replace('.', ',') + "x"; }

    private void tocarIndice(int k) {
        if (k < 0 || k >= fila.size()) return;
        indice = k; semVideo = true; tocando = false; tPos = 0; tDur = 0; semSinal = 0;
        Item it = fila.get(k);
        tituloPlayer = it.t;
        Nav.marcarMaioridade();
        String url = Nav.base + String.format(Nav.video, it.k);
        Reg.a("abrindo vídeo " + it.k + " (" + (soAudio ? "só áudio" : "com vídeo") + ")");
        playerWeb.loadUrl(url);
        Reproducao.iniciar(this);
        falar("Abrindo " + it.t);
        h.removeCallbacks(vigia);
        h.postDelayed(vigia, 1000);
        // tenta tocar quando a página disser que o vídeo existe (chegouEstado)
        desenharPlayer();
        focar(botaoTocar);
    }

    private void js(String codigo) { if (playerWeb != null) playerWeb.evaluateJavascript(codigo, null); }

    private void chegouEstado(String j) {
        if (tela != T_PLAYER && playerWeb == null) return;
        try {
            JSONObject o = new JSONObject(j);
            semSinal = 0;
            if (o.optBoolean("sem", true)) { semVideo = true; ultimoTexto = o.optString("trecho"); return; }
            boolean primeira = semVideo;
            semVideo = false;
            boolean antes = tocando;
            tocando = o.optBoolean("tocando"); tPos = o.optDouble("t"); tDur = o.optDouble("d");
            String tit = o.optString("titulo");
            if (!tit.isEmpty() && fila.size() > indice && fila.get(indice).t.isEmpty()) tituloPlayer = tit;
            if (primeira) {
                Reg.a("vídeo pronto, duração " + (int) tDur + " s");
                js("window.__b&&(__b.cmd('rate'," + taxa + "),__b.cmd('play'))");
                falar("Tocando. " + (tDur > 0 ? Item.tempo((int) tDur) : ""));
            }
            if (antes != tocando && botaoTocar != null) botaoTocar.setText(tocando ? "Pausar" : "Tocar");
            atualizarTextoPlayer();
            long agora = System.currentTimeMillis();
            if (antes != tocando || agora - ultimoPublicado > 5000) { ultimoPublicado = agora; Reproducao.atualizar(tocando, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000)); }
            if (fimSono > 0 && agora >= fimSono) {
                fimSono = 0; js("window.__b&&__b.cmd('pause')"); falar("Timer de sono: pausado.");
            }
        } catch (Exception e) { Reg.a("estado ilegível: " + e); }
    }

    /** Se a página não mostra vídeo depois de um tempo, o relatório diz o que havia. */
    private final Runnable vigia = new Runnable() {
        int n;
        @Override public void run() {
            if (tela != T_PLAYER) { n = 0; return; }
            if (semVideo) {
                n++;
                if (n == 20) { // 20 segundos
                    Reg.a("sem vídeo na página após 20 s. Começo do texto: " + ultimoTexto);
                    falar("O vídeo não apareceu na página. Pode ser aviso do site ou mudança no layout. Use Copiar relatório nos ajustes.");
                    n = 0; return;
                }
                h.postDelayed(this, 1000);
            } else n = 0;
        }
    };

    private void atualizarTextoPlayer() {
        if (estadoPlayer == null) return;
        String s;
        if (semVideo) s = "Carregando: " + tituloPlayer;
        else s = (tocando ? "Tocando" : "Em pausa") + "  " + relogio(tPos) + (tDur > 0 ? " de " + relogio(tDur) : "") + "\n" + tituloPlayer;
        estadoPlayer.setText(s);
    }

    private String relogio(double seg) {
        int s = (int) seg, hh = s / 3600, m = s % 3600 / 60, ss = s % 60;
        return hh > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", hh, m, ss) : String.format(Locale.ROOT, "%d:%02d", m, ss);
    }

    private void dizerPosicao() {
        if (semVideo) { falar("Ainda carregando."); return; }
        falar((tocando ? "Tocando. " : "Em pausa. ") + Item.tempo((int) tPos) + (tDur > 0 ? " de " + Item.tempo((int) tDur) : "") + ". " + tituloPlayer);
    }

    private void alternar() {
        if (semVideo) { falar("Ainda carregando."); return; }
        js("window.__b&&__b.cmd('" + (tocando ? "pause" : "play") + "')");
        tocando = !tocando;
        if (botaoTocar != null) botaoTocar.setText(tocando ? "Pausar" : "Tocar");
        falar(tocando ? "Tocando" : "Pausado");
        Reproducao.atualizar(tocando, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000));
    }

    private void pular(int s) {
        if (semVideo) { falar("Ainda carregando."); return; }
        js("window.__b&&__b.cmd('seek'," + s + ")");
        tPos = Math.max(0, tPos + s);
        falar(s > 0 ? "Avançou 10 segundos" : "Voltou 10 segundos");
    }

    private void trocar(int d) {
        int k = indice + d;
        if (k < 0) { falar("É o primeiro da lista."); return; }
        if (k >= fila.size()) {
            if (fila == itens && temProxima) { falar("Fim da página. Use Voltar à lista e Próxima página."); }
            else falar("É o último da lista.");
            return;
        }
        tocarIndice(k);
    }

    private void acabouVideo() {
        if (Dados.proximoAuto(this) && indice + 1 < fila.size()) { falar("Próximo."); tocarIndice(indice + 1); }
        else falar("Terminou.");
    }

    private void silenciarJa() {
        js("window.__b&&(__b.cmd('pause'),__b.cmd('mute',true))");
        tocando = false; silenciado = true;
        Reproducao.atualizar(false, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000));
        if (botaoTocar != null) botaoTocar.setText("Tocar");
        falar("Silenciado");
        moveTaskToBack(true);
    }

    private void fecharPlayer() {
        h.removeCallbacks(vigia);
        if (playerWeb != null) {
            if (playerWeb.getParent() != null) ((ViewGroup) playerWeb.getParent()).removeView(playerWeb);
            playerWeb.loadUrl("about:blank");
        }
        Reproducao.parar(this);
        tocando = false; semVideo = true; fimSono = 0;
    }

    /** Chamado pelo serviço (botões da notificação e da tela de bloqueio). */
    static void comando(String c) {
        MainActivity m = ref;
        if (m == null) return;
        m.h.post(() -> {
            switch (c) {
                case "tocar": if (!m.tocando) { m.js("window.__b&&(__b.cmd('mute',false),__b.cmd('play'))"); m.tocando = true; m.silenciado = false; } break;
                case "pausar": if (m.tocando) { m.js("window.__b&&__b.cmd('pause')"); m.tocando = false; } break;
                case "avancar": m.js("window.__b&&__b.cmd('seek',10)"); break;
                case "voltar": m.js("window.__b&&__b.cmd('seek',-10)"); break;
                case "proximo": m.trocar(1); break;
                case "anterior": m.trocar(-1); break;
                default: break;
            }
            if (m.botaoTocar != null) m.botaoTocar.setText(m.tocando ? "Pausar" : "Tocar");
        });
    }
    static void comandoPos(double seg) {
        MainActivity m = ref;
        if (m != null) m.h.post(() -> m.js("window.__b&&__b.cmd('to'," + seg + ")"));
    }

    // chacoalhar para silenciar
    private long ultimoChoque;
    @Override public void onSensorChanged(SensorEvent e) {
        if (tela != T_PLAYER || !tocando) return;
        double g = Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH;
        if (g > 2.7) {
            long agora = System.currentTimeMillis();
            if (agora - ultimoChoque < 1200) { ultimoChoque = 0; silenciarJa(); } else ultimoChoque = agora;
        }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { super.onRequestPermissionsResult(r, p, g); }
}
