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
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SurfaceView;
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
    private static final int T_IDADE = 0, T_BUSCA = 1, T_RESULT = 2, T_PLAYER = 3, T_FAV = 4, T_AJUSTES = 5, T_BAIXADOS = 6, T_SITE_NOVO = 7;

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
    private Tocador tocador;
    private SurfaceView tela_;
    private int geracaoPlayer;
    private TextView estadoPlayer;
    private Button botaoTocar, botaoVel, botaoModo, botaoSono, botaoFav;
    private boolean local;
    private List<Audio.Baixado> baixados = new ArrayList<>();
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
        Nav.carregarConfig(this);
        site = new Site(this);
        site.iniciar(escondida);
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAtualizacao;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // só depois da confirmação de idade (para a pergunta não aparecer antes)
        }
        Reg.a("app aberto, versão " + versao());
        if (!Dados.idadeOk(this)) mostrarIdade(); else mostrarBusca();
        h.postDelayed(() -> procurarAtualizacao(false), 2500);
        Reg.a("seletores em uso: versão " + Remoto.versaoEmUso(this));
        h.postDelayed(() -> Remoto.atualizar(this, (t, mudou) -> { if (mudou) h.post(() -> Nav.recarregar(this)); }), 4000);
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
        if (silenciado && tela == T_PLAYER) falarDepois("Silenciado. Toque em Tocar para continuar.", 800);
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
            case T_PLAYER: { boolean eraLocal = local; fecharPlayer(); if (eraLocal) mostrarBaixados(); else if (itens.isEmpty()) mostrarBusca(); else desenharResultados(true); break; }
            case T_RESULT: site.cancelar(); mostrarBusca(); break;
            case T_FAV: case T_AJUSTES: case T_BAIXADOS: mostrarBusca(); break;
            case T_SITE_NOVO: mostrarAjustes(); break;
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
        cartaoAtualizacao(c);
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
        final Button bSite = botao("", null);
        Runnable textoSite = () -> bSite.setText("Site: " + Nav.atual.nome + ". Mudar");
        textoSite.run();
        bSite.setOnClickListener(v -> {
            Nav.usar(Nav.proximo(Nav.atual).id);
            Dados.usarSite(this, Nav.atual.id);
            textoSite.run();
            falar("Site: " + Nav.atual.nome);
        });
        c.addView(botao("Buscar", () -> buscar(campo.getText().toString())));
        c.addView(botao("Falar a busca", this::ouvirBusca));
        c.addView(bSite);
        c.addView(botao("Tocar link copiado", this::tocarLinkCopiado));
        List<String> hist = Dados.historico(this);
        if (!hist.isEmpty()) {
            c.addView(subtitulo("Buscas recentes"));
            for (String s : hist) c.addView(botao(s, () -> buscar(s)));
        }
        c.addView(subtitulo("Mais"));
        c.addView(botao("Baixados", this::mostrarBaixados));
        c.addView(botao("Favoritos", this::mostrarFavoritos));
        c.addView(botao("Ajustes", this::mostrarAjustes));
        c.addView(botao("Fechar o app e apagar a busca", this::fecharApp));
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

    // ---------------------------------------------------------------- link colado
    /** Lê o link da área de transferência e tenta tocar direto, sem passar pela busca. */
    private void tocarLinkCopiado() {
        String t = null;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null) t = cs.toString().trim();
            }
        } catch (Exception e) { Reg.a("área de transferência: " + e); }
        if (t == null || t.isEmpty()) { falar("Nada copiado. Copie o link do vídeo e tente de novo."); return; }
        tocarLink(t);
    }

    /** Toca um link direto de vídeo: acha o site cadastrado pelo host, ou tenta mesmo assim se não achar. */
    private void tocarLink(String url) {
        Uri u;
        try { u = Uri.parse(url); } catch (Exception e) { u = null; }
        String host = u == null ? null : u.getHost();
        if (host == null || !"https".equalsIgnoreCase(u.getScheme())) {
            falar("Isso não parece um link de vídeo (precisa começar com https://)."); return;
        }
        Nav.Cfg cfg = Nav.porHost(host);
        boolean conhecido = cfg != null;
        if (cfg == null) {
            cfg = new Nav.Cfg();
            cfg.id = "tmp_" + host.replaceAll("[^a-zA-Z0-9]", "_");
            cfg.nome = host; cfg.base = "https://" + host; cfg.hosts.add(host);
            Nav.registrarTemporario(cfg);
        }
        Item it = new Item();
        it.k = url; it.u = url; it.t = cfg.nome; it.s = cfg.id;
        falar(conhecido ? "Abrindo link do " + cfg.nome : "Esse site não está cadastrado. Vou tentar tocar mesmo assim, pode não funcionar.");
        abrirPlayer(new ArrayList<>(java.util.Collections.singletonList(it)), 0, Dados.soAudio(this));
    }

    private void buscarPagina() {
        buscando = true;
        LinearLayout c = nova(T_RESULT);
        TextView t = cabecalho("Buscando " + termo + " no " + Nav.atual.nome);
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
        TextView t = cabecalho(termo + " no " + Nav.atual.nome + ", página " + pagina);
        c.addView(t);
        if (itens.isEmpty()) c.addView(texto("Nenhum resultado.", false));
        for (int i = 0; i < itens.size(); i++) {
            final int k = i; final Item it = itens.get(i);
            String visivel = (i + 1) + ". " + it.t + (it.d.isEmpty() ? "" : "  ·  " + it.d);
            String falado = (i + 1) + ". " + it.falado() + (Dados.ehFavorito(this, it) ? ", favorito" : "");
            c.addView(botaoComAcoes(visivel, falado, () -> abrirPlayer(itens, k, Dados.soAudio(this)),
                    new String[]{"Só áudio", "Com vídeo", "Baixar áudio", Dados.ehFavorito(this, it) ? "Tirar dos favoritos" : "Favoritar"},
                    new Runnable[]{() -> abrirPlayer(itens, k, true), () -> abrirPlayer(itens, k, false), () -> baixar(it), () -> {
                        boolean f = Dados.alternarFavorito(this, it);
                        falar(f ? "Favoritado" : "Tirado dos favoritos");
                    }}));
        }
        Button prox = null;
        if (temProxima) { prox = botao("Próxima página", () -> { pagina++; buscarPagina(); }); c.addView(prox); }
        if (pagina > 1) c.addView(botao("Página anterior", () -> { pagina--; buscarPagina(); }));
        c.addView(botao("Nova busca", this::mostrarBusca));
        c.addView(botao("Fechar o app e apagar a busca", this::fecharApp));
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
            c.addView(botaoComAcoes((i + 1) + ". " + it.t, (i + 1) + ". " + it.falado() + ", " + Nav.porId(it.siteId()).nome, () -> abrirPlayer(lista, k, Dados.soAudio(this)),
                    new String[]{"Baixar áudio", "Tirar dos favoritos"}, new Runnable[]{() -> baixar(it), () -> { Dados.alternarFavorito(this, it); falar("Tirado dos favoritos"); mostrarFavoritos(); }}));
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
        interruptor(c, "Avisar antes de tocar no alto-falante", "avisoAlto", true);
        interruptor(c, "Gestos no player", "gestos", true);
        interruptor(c, "Chacoalhar para silenciar", "chacoalhar", true);
        interruptor(c, "Silenciar também sai do app", "sairAoSilenciar", true);
        interruptor(c, "Notificação discreta", "notifNeutra", true);
        interruptor(c, "Lembrar buscas recentes", "guardarBuscas", true);
        interruptor(c, "Bloquear anúncios", "bloquear", true);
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
        c.addView(subtitulo("Sites"));
        c.addView(botao("Adicionar site", this::mostrarAdicionarSite));
        c.addView(subtitulo("Manutenção"));
        c.addView(botao("Apagar buscas recentes", () -> { Dados.limparBuscas(this); falar("Buscas apagadas"); }));
        c.addView(botao("Copiar relatório de erros", () -> { copiar("relatório", Reg.relatorio(versao())); falar("Relatório copiado. Cole na conversa."); }));
        c.addView(botao("Verificar atualização", () -> procurarAtualizacao(true)));
        c.addView(botao("Atualizar seletores dos sites agora", () -> {
            falar("Procurando");
            Remoto.atualizar(this, (msg, mudou) -> h.post(() -> { if (mudou) Nav.recarregar(this); falar(msg); }));
        }));
        c.addView(botao("Voltar aos seletores de fábrica", () -> { Remoto.limpar(this); Nav.recarregar(this); falar("Seletores de fábrica restaurados"); }));
        c.addView(texto("Seletores: versão " + Remoto.versaoEmUso(this), true));
        c.addView(texto("Versão " + versao(), true));
        c.addView(botao("Fechar o app e apagar a busca", this::fecharApp));
        c.addView(botao("Voltar", this::mostrarBusca));
        focar(t);
    }

    // ---------------------------------------------------------------- tela: adicionar site
    private EditText campoTexto(String dica) {
        EditText e = new EditText(this);
        e.setHint(dica);
        e.setContentDescription(dica + ". Campo de texto");
        e.setTextColor(TEXTO);
        e.setHintTextColor(SUAVE);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(16));
        e.setSingleLine(true);
        e.setPadding(dp(18), dp(12), dp(18), dp(12));
        e.setMinHeight(dp(56));
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[]{android.R.attr.state_focused}, forma(CARTAO2, DESTAQUE, dp(3)));
        st.addState(new int[]{}, forma(CARTAO, CARTAO2, dp(1)));
        e.setBackground(st);
        return e;
    }

    private void mostrarAdicionarSite() {
        LinearLayout c = nova(T_SITE_NOVO);
        TextView t = cabecalho("Adicionar site");
        c.addView(t);
        c.addView(texto("Cadastre um site pra tocar os links dele mais fácil (abre direto com \"Tocar link copiado\"). Isso não cria busca nesse site: cole o link de cada vídeo.", false));
        EditText campoNome = campoTexto("Nome do site");
        EditText campoBase = campoTexto("Endereço do site (https://exemplo.com)");
        EditText campoCookie = campoTexto("Cookie de idade, opcional (nome=valor)");
        c.addView(campoNome, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(campoBase, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(campoCookie, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(botao("Salvar site", () -> {
            String nome = campoNome.getText().toString().trim();
            String base = campoBase.getText().toString().trim();
            String cookie = campoCookie.getText().toString().trim();
            if (base.isEmpty()) base = "https://" + base;
            if (!base.toLowerCase(Locale.ROOT).startsWith("https://")) base = "https://" + base.replaceFirst("^https?://", "");
            Uri u;
            try { u = Uri.parse(base); } catch (Exception e) { u = null; }
            String host = u == null ? null : u.getHost();
            if (host == null || host.isEmpty()) { falar("Não entendi o endereço. Digite algo como https://exemplo.com"); return; }
            if (nome.isEmpty()) nome = host;
            Nav.Cfg s = new Nav.Cfg();
            s.id = Dados.idDeHost(host); s.nome = nome; s.base = "https://" + host; s.hosts.add(host);
            if (!cookie.isEmpty()) s.cookies.add(cookie);
            Dados.salvarSiteExtra(this, s);
            Nav.carregarExtras(this);
            falar("Site " + nome + " cadastrado.");
            mostrarAdicionarSite();
        }));
        List<Nav.Cfg> extras = Dados.sitesExtras(this);
        if (!extras.isEmpty()) {
            c.addView(subtitulo("Sites cadastrados"));
            for (Nav.Cfg s : extras)
                c.addView(botaoComAcoes(s.nome, s.nome + ", " + s.base, () -> falar(s.nome + ", " + s.base),
                        new String[]{"Apagar"}, new Runnable[]{() -> { Dados.apagarSiteExtra(this, s.id); Nav.carregarExtras(this); falar("Site apagado."); mostrarAdicionarSite(); }}));
        }
        c.addView(botao("Voltar", this::mostrarAjustes));
        focar(t);
    }

    private void interruptor(LinearLayout c, String nome, String chave, boolean padrao) {
        boolean ligado = Dados.p(this).getBoolean(chave, padrao);
        Button b = botao(nome + ", " + (ligado ? "ligado" : "desligado"), () -> {
            boolean novo = !Dados.p(this).getBoolean(chave, padrao);
            Dados.p(this).edit().putBoolean(chave, novo).apply();
            if (chave.equals("bloquear")) Nav.bloquear = novo;
            mostrarAjustes();
            falar(nome + ", " + (novo ? "ligado" : "desligado"));
        });
        c.addView(b);
    }

    // ---------------------------------------------------------------- atualização
    // Ao abrir o app: procura sozinho, baixa sozinho e, se o Android deixar instalar sem perguntar (o app foi instalado por ele mesmo)
    // e nada está tocando, instala. Se não, a tela de busca mostra o botão Instalar atualização.
    private JSONObject atualizacao;
    private boolean atualizacaoManual;

    private void procurarAtualizacao(boolean manual) {
        atualizacaoManual = manual;
        if (manual) falar("Procurando atualização");
        atualizador.verificar();
    }

    private void decidirInstalacao() {
        if (atualizacao == null) return;
        String v = atualizacao.optString("versionName");
        if (atualizador.podeInstalar() && atualizador.semPerguntar() && !tocando) {
            falar("Instalando a versão " + v + ". O app fecha; abra de novo depois.");
            Reg.a("atualização: instalando " + v + " sem perguntar");
            h.postDelayed(() -> atualizador.instalar(), 3500);
        } else {
            Reg.a("atualização " + v + " pronta; aguardando toque (semPerguntar=" + atualizador.semPerguntar() + ", podeInstalar=" + atualizador.podeInstalar() + ", tocando=" + tocando + ")");
            falar("A versão " + v + " está pronta. Na tela de busca, toque em Instalar atualização.");
            if (tela == T_BUSCA) mostrarBusca();
        }
    }

    /** Botão no alto da busca quando há atualização. */
    private void cartaoAtualizacao(LinearLayout c) {
        if (atualizacao == null) return;
        String v = atualizacao.optString("versionName");
        if (atualizacao.optBoolean("baixada")) {
            c.addView(botao("Instalar atualização, versão " + v, () -> {
                falar("Instalando a versão " + v + ". O app fecha; abra de novo depois.");
                h.postDelayed(() -> atualizador.instalar(), 3500);
            }));
        } else {
            c.addView(botao("Baixar e instalar a versão " + v, () -> { falar("Baixando a versão " + v); atualizador.baixar(); }));
        }
        String nov = atualizacao.optString("novidades");
        if (!nov.isEmpty()) c.addView(botao("Ouvir as novidades", () -> falar(nov)));
    }

    private final Atualizar.Ouvinte ouvinteAtualizacao = new Atualizar.Ouvinte() {
        @Override public void verificada(JSONObject j, String erro) {
            if (j == null) { Reg.a("atualização: não consegui verificar: " + erro); if (atualizacaoManual) falar("Não consegui verificar a atualização. " + erro); return; }
            if (j.optInt("versionCode") <= j.optInt("instalada")) {
                atualizacao = null;
                if (atualizacaoManual) falar("Você já tem a versão mais nova.");
                return;
            }
            atualizacao = j;
            Reg.a("atualização disponível: " + j.optString("versionName") + " (instalada " + j.optInt("instalada") + ")");
            if (j.optBoolean("baixada")) decidirInstalacao();
            else { falar("Versão " + j.optString("versionName") + " disponível. Baixando em segundo plano."); atualizador.baixar(); }
        }
        @Override public void progresso(int pct) { }
        @Override public void baixada(boolean ok, String erro) {
            if (atualizacao == null) return;
            if (ok) { try { atualizacao.put("baixada", true); } catch (Exception e) { /* nada */ } decidirInstalacao(); }
            else { Reg.a("atualização: download falhou: " + erro); falar("Não consegui baixar a atualização. " + erro); }
        }
        @Override public void resultado(String tipo, String erro) {
            if ("permissao".equals(tipo)) falar("Permita instalar apps deste app, volte e toque em Instalar atualização de novo.");
            else if ("perguntar".equals(tipo)) falar("Confirme a instalação na tela do sistema.");
            else if ("cancelada".equals(tipo)) falar("Instalação cancelada.");
            else if ("erro".equals(tipo)) { falar("A instalação falhou. " + erro); Reg.a("instalação: " + erro); }
        }
    };

    // ---------------------------------------------------------------- download e baixados
    private void baixar(Item it) {
        if (it.local()) { falar("Este já está baixado."); return; }
        Baixador.pedir(this, it.t, it.url(), it.siteId());
        falar("Baixando o áudio em segundo plano. Aviso a cada 25 por cento.");
    }

    /** O serviço de download avisa por aqui (fala, mesmo com outra tela aberta). */
    static void avisar(String t) {
        MainActivity m = ref;
        if (m != null) m.h.post(() -> { m.falar(t); if (m.tela == T_BAIXADOS) m.mostrarBaixadosSemFalar(); });
    }

    private void mostrarBaixados() { mostrarBaixadosSemFalar(); }

    private void mostrarBaixadosSemFalar() {
        LinearLayout c = nova(T_BAIXADOS);
        TextView t = cabecalho("Baixados");
        c.addView(t);
        baixados = Audio.listar(this);
        if (baixados.isEmpty()) c.addView(texto("Nada baixado ainda. Em um resultado, abra o menu de ações do TalkBack e escolha Baixar áudio, ou use o botão Baixar áudio no player.", false));
        final List<Item> fl = new ArrayList<>();
        for (Audio.Baixado b : baixados) fl.add(itemLocal(b));
        for (int i = 0; i < baixados.size(); i++) {
            final int k = i; final Audio.Baixado b = baixados.get(i);
            String dur = b.durMs > 0 ? Item.tempo((int) (b.durMs / 1000)) : "";
            c.addView(botaoComAcoes((i + 1) + ". " + b.nome + (b.durMs > 0 ? "  ·  " + relogio(b.durMs / 1000.0) : ""), (i + 1) + ". " + b.nome + (dur.isEmpty() ? "" : ", " + dur),
                    () -> abrirPlayer(fl, k, true), new String[]{"Apagar"}, new Runnable[]{() -> { Audio.apagar(this, b); falar("Apagado"); mostrarBaixadosSemFalar(); }}));
        }
        if (!baixados.isEmpty()) c.addView(botao("Apagar todos", () -> { for (Audio.Baixado b : baixados) Audio.apagar(this, b); falar("Tudo apagado"); mostrarBaixadosSemFalar(); }));
        c.addView(botao("Voltar", this::mostrarBusca));
        focar(t);
    }

    private Item itemLocal(Audio.Baixado b) {
        Item i = new Item();
        i.k = b.uri.toString(); i.u = b.uri.toString(); i.t = b.nome; i.s = "local";
        if (b.durMs > 0) i.d = relogio(b.durMs / 1000.0);
        return i;
    }

    // ---------------------------------------------------------------- player
    private void abrirPlayer(List<Item> lista, int k, boolean audio) {
        fila = new ArrayList<>(lista); indice = k; soAudio = audio;
        if (avisarAlto()) confirmarAlto(() -> tocarIndice(k)); else tocarIndice(k);
    }

    // ---- aviso do alto-falante
    private boolean permitiuAlto;

    /** Tem fone (cabo, USB, Bluetooth ou aparelho auditivo) como saída de som agora? */
    private boolean temFone() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_HEARING_AID
                        || (Build.VERSION.SDK_INT >= 31 && t == AudioDeviceInfo.TYPE_BLE_HEADSET)) return true;
            }
        } catch (Exception e) { Reg.a("saídas de som: " + e); }
        return false;
    }

    /** Pergunta antes de tocar sem fone. Depois de dizer sim, não pergunta de novo até um fone aparecer e sumir. */
    private boolean avisarAlto() {
        if (!Dados.avisoAlto(this)) return false;
        if (temFone()) { permitiuAlto = false; return false; }
        return !permitiuAlto;
    }

    private void confirmarAlto(Runnable ok) {
        Reg.a("sem fone conectado: perguntando antes de tocar");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Sem fone conectado")
                .setMessage("O som vai sair no alto-falante do aparelho. Tocar assim mesmo?")
                .setPositiveButton("Tocar no alto-falante", (d, w) -> { permitiuAlto = true; ok.run(); })
                .setNegativeButton("Não tocar", (d, w) -> falar("Não toquei. Conecte o fone e tente de novo."))
                .show();
    }

    /** Monta a tela do player uma vez por vídeo; os botões que mudam são atualizados no lugar, sem perder o foco. */
    private void desenharPlayer() {
        final Item atual = fila.get(indice);
        LinearLayout c = nova(T_PLAYER);
        TextView tit = cabecalho("Player");
        c.addView(tit);
        estadoPlayer = texto("Carregando", false);
        estadoPlayer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // muda a cada segundo: quem quer ouvir usa "Dizer posição"
        c.addView(estadoPlayer);
        if (Dados.gestos(this)) c.addView(areaGestos());
        botaoTocar = botao("Pausar", this::alternar);
        c.addView(botaoTocar);
        LinearLayout par = new LinearLayout(this);
        par.setOrientation(LinearLayout.HORIZONTAL);
        par.addView(meia("Voltar 10 segundos", () -> pular(-10)));
        par.addView(meia("Avançar 10 segundos", () -> pular(10)));
        c.addView(par);
        c.addView(botao("Dizer posição", this::dizerPosicao));
        LinearLayout par2 = new LinearLayout(this);
        par2.setOrientation(LinearLayout.HORIZONTAL);
        par2.addView(meia("Anterior", () -> trocar(-1)));
        par2.addView(meia("Próximo", () -> trocar(1)));
        c.addView(par2);
        botaoVel = botao("", () -> {
            float[] v = {0.75f, 1f, 1.25f, 1.5f, 2f};
            int p = 0; for (int i = 0; i < v.length; i++) if (Math.abs(v[i] - taxa) < 0.01f) p = i;
            taxa = v[(p + 1) % v.length];
            ctl("rate", taxa);
            botaoVel.setText("Velocidade " + formatarTaxa(taxa));
            falar("Velocidade " + formatarTaxa(taxa));
        });
        botaoVel.setText("Velocidade " + formatarTaxa(taxa));
        c.addView(botaoVel);
        botaoSono = botao("", () -> {
            int[] op = {0, 15, 30, 60};
            long resta = fimSono - System.currentTimeMillis();
            int atualMin = resta <= 0 ? 0 : resta <= 15 * 60000L ? 15 : resta <= 30 * 60000L ? 30 : 60;
            int prox = 0; for (int i = 0; i < op.length; i++) if (op[i] == atualMin) prox = (i + 1) % op.length;
            fimSono = op[prox] == 0 ? 0 : System.currentTimeMillis() + op[prox] * 60000L;
            textoSono();
            falar(op[prox] == 0 ? "Timer desligado" : "Vai pausar em " + op[prox] + " minutos");
        });
        textoSono();
        c.addView(botaoSono);
        if (!atual.local()) {
            botaoModo = botao("", () -> {
                soAudio = !soAudio; ajustarJanelaVideo(); textoModo();
                falar(soAudio ? "Só áudio" : "Com vídeo");
            });
            textoModo();
            c.addView(botaoModo);
            c.addView(botao("Baixar áudio", () -> baixar(atual)));
            botaoFav = botao("", () -> {
                boolean f = Dados.alternarFavorito(this, atual);
                textoFav(atual);
                falar(f ? "Favoritado" : "Tirado dos favoritos");
            });
            textoFav(atual);
            c.addView(botaoFav);
        } else { botaoModo = null; botaoFav = null; }
        c.addView(botao("Silenciar já", this::silenciarJa));
        c.addView(botao("Voltar à lista", () -> onBackPressed()));
        c.addView(botao("Fechar o app e apagar a busca", this::fecharApp));
        if (!atual.local()) {
            // a imagem do vídeo vem por último; no modo só áudio fica escondida
            tela_ = new SurfaceView(this);
            tela_.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            c.addView(tela_, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230)));
            ajustarJanelaVideo();
        } else tela_ = null;
        atualizarTextoPlayer();
        focar(botaoTocar);
    }

    /**
     * Área grande para quem enxerga ou usa sem leitor de tela: dois toques pausam, deslizar para os lados pula 10 s, para cima é o próximo,
     * para baixo o anterior, segurar diz a posição. Com TalkBack o mesmo está no menu de ações da área, e o toque duplo pausa.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private View areaGestos() {
        TextView v = new TextView(this);
        v.setText("Área de gestos\nDois toques: pausa\nDeslizar para os lados: pula 10 s\nPara cima: próximo. Para baixo: anterior\nSegurar: diz a posição");
        v.setTextColor(SUAVE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(14));
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(16), dp(24), dp(16), dp(24));
        v.setMinHeight(dp(150));
        v.setBackground(forma(CARTAO2, DESTAQUE, dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        v.setLayoutParams(lp);
        v.setFocusable(true);
        v.setContentDescription("Área do player. Toque duas vezes para pausar ou tocar. No menu de ações do leitor de tela: pular, trocar de vídeo e dizer a posição.");
        final int limite = dp(60);
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { alternar(); return true; }
            @Override public void onLongPress(MotionEvent e) { dizerPosicao(); }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || b == null) return false;
                float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > limite) pular(dx > 0 ? 10 : -10);
                else if (Math.abs(dy) > limite) trocar(dy < 0 ? 1 : -1);
                else return false;
                return true;
            }
        });
        v.setOnTouchListener((x, e) -> { gd.onTouchEvent(e); return true; });
        v.setOnClickListener(x -> alternar());   // o toque duplo do TalkBack
        final String[] nomes = {"Pausar ou tocar", "Voltar 10 segundos", "Avançar 10 segundos", "Próximo", "Anterior", "Dizer posição"};
        final Runnable[] acoes = {this::alternar, () -> pular(-10), () -> pular(10), () -> trocar(1), () -> trocar(-1), this::dizerPosicao};
        final int BASE = 0x7f0b0000;
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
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
        return v;
    }

    private void textoSono() {
        long resta = fimSono - System.currentTimeMillis();
        botaoSono.setText(resta > 0 ? "Timer de sono: " + (int) Math.ceil(resta / 60000.0) + " minutos. Mudar" : "Timer de sono: desligado. Mudar");
    }
    private void textoModo() { if (botaoModo != null) botaoModo.setText(soAudio ? "Modo: só áudio. Mudar para vídeo" : "Modo: com vídeo. Mudar para só áudio"); }
    private void textoFav(Item it) { if (botaoFav != null) botaoFav.setText(Dados.ehFavorito(this, it) ? "Tirar dos favoritos" : "Favoritar"); }

    private Button meia(String t, Runnable r) {
        Button b = botao(t.replace(" segundos", " s"), r);
        b.setContentDescription(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), dp(6), dp(3), dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    private void ajustarJanelaVideo() {
        if (tela_ != null) tela_.setVisibility(soAudio ? View.GONE : View.VISIBLE);
        if (tocador != null) { tocador.soAudio(soAudio); tocador.tela(soAudio ? null : tela_); }
    }

    private String formatarTaxa(float t) { return (t == (int) t ? String.valueOf((int) t) : String.valueOf(t)).replace('.', ',') + "x"; }

    /** Manda um comando ao player. */
    private void ctl(String cmd, double x) {
        if (tocador == null) return;
        switch (cmd) {
            case "play": tocador.tocar(); break;
            case "pause": tocador.pausar(); break;
            case "seek": tocador.pular(x); break;
            case "to": tocador.irPara(x); break;
            case "rate": tocador.taxa((float) x); break;
            case "mute": tocador.mudo(x > 0); break;
            default: break;
        }
    }

    private void pararFontes() {
        h.removeCallbacks(tique);
        h.removeCallbacks(vigia);
        geracaoPlayer++;
        if (tocador != null) { tocador.liberar(); tocador = null; }
    }

    private void tocarIndice(int k) {
        if (k < 0 || k >= fila.size()) return;
        indice = k; semVideo = true; tocando = false; tPos = 0; tDur = 0;
        final Item it = fila.get(k);
        tituloPlayer = it.t;
        pararFontes();
        local = it.local();
        desenharPlayer();
        falar("Abrindo " + it.t);
        Reproducao.iniciar(this);
        final int g = geracaoPlayer;
        tocador = new Tocador(this, new Tocador.Ouvinte() {
            @Override public void pronto(double dur) {
                if (g != geracaoPlayer) return;
                semVideo = false;
                Reg.a("pronto, duração " + (int) dur + " s");
                if (Math.abs(taxa - 1f) > 0.01f) ctl("rate", taxa);
                falar("Tocando. " + (dur > 0 ? Item.tempo((int) dur) : ""));
            }
            @Override public void acabou() { if (g == geracaoPlayer) acabouVideo(); }
            @Override public void erro(String m) {
                if (g != geracaoPlayer) return;
                Reg.a("erro do player: " + m);
                falar("Não consegui tocar. " + m);
                if (estadoPlayer != null) estadoPlayer.setText("Erro: " + m);
            }
        });
        h.postDelayed(vigia, 25000);
        if (local) {
            Reg.a("abrindo baixado " + it.t);
            iniciarTocador(it.u, null);
            return;
        }
        if (it.siteId().startsWith("tmp_")) {
            // link de site não cadastrado: se o app foi reaberto, o registro temporário sumiu; refaz pelo link guardado.
            String host = Uri.parse(it.url()).getHost();
            Nav.Cfg cfgTmp = new Nav.Cfg(); cfgTmp.id = it.siteId(); cfgTmp.nome = host; cfgTmp.base = "https://" + host; cfgTmp.hosts.add(host);
            Nav.registrarTemporario(cfgTmp);
        }
        Nav.usar(it.siteId());
        final String cookie = Nav.atual.cookieTexto(), pagina = it.url();
        final boolean so = soAudio;
        Reg.a("abrindo " + it.k + " em " + Nav.atual.nome + " (" + (so ? "só áudio" : "com vídeo") + ")");
        new Thread(() -> {
            try {
                final Nav.Cfg cfgSite = Nav.atual;
                final Hls.Fonte f = Hls.achar(pagina, cookie, so, null, cfgSite.mp4Baixa, cfgSite.mp4Alta);
                h.post(() -> {
                    if (g != geracaoPlayer || tocador == null) return;
                    Reg.a("fonte " + f.tipo + " em " + android.net.Uri.parse(f.url).getHost());
                    iniciarTocador(f.url, pagina);
                });
            } catch (Exception e) {
                final String m = e.getMessage() == null ? e.toString() : e.getMessage();
                h.post(() -> {
                    if (g != geracaoPlayer) return;
                    Reg.a("sem fonte de vídeo: " + m);
                    falar("Não consegui abrir o vídeo. " + m);
                    if (estadoPlayer != null) estadoPlayer.setText("Erro: " + m);
                });
            }
        }, "fonte").start();
    }

    private void iniciarTocador(String url, String referer) {
        if (tocador == null) return;
        tocador.tela(soAudio ? null : tela_);
        tocador.abrir(url, referer, soAudio);
        h.removeCallbacks(tique);
        h.post(tique);
    }

    private final Runnable tique = new Runnable() {
        @Override public void run() {
            if (tocador == null) return;
            if (!semVideo) aplicarEstado(tocador.tocando(), tocador.posicao(), tocador.duracao());
            h.postDelayed(this, 1000);
        }
    };

    private void aplicarEstado(boolean toc, double pos, double dur) {
        boolean antes = tocando;
        tocando = toc; tPos = pos; tDur = dur;
        if (antes != tocando && botaoTocar != null) botaoTocar.setText(tocando ? "Pausar" : "Tocar");
        atualizarTextoPlayer();
        long agora = System.currentTimeMillis();
        if (antes != tocando || agora - ultimoPublicado > 5000) { ultimoPublicado = agora; Reproducao.atualizar(tocando, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000)); }
        if (fimSono > 0 && agora >= fimSono) {
            fimSono = 0; ctl("pause", 0); falar("Timer de sono: pausado."); if (botaoSono != null) textoSono();
        }
    }

    /** Se nada tocou em 25 segundos, o relatório diz o estágio. */
    private final Runnable vigia = new Runnable() {
        @Override public void run() {
            if (tela != T_PLAYER || !semVideo) return;
            Reg.a("ainda carregando após 25 s");
            falar("Está demorando para carregar. Se não começar, use Copiar relatório nos ajustes.");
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
        if (!tocando && avisarAlto()) { confirmarAlto(this::alternar); return; }
        if (!tocando) { ctl("mute", 0); silenciado = false; }   // depois de "Silenciar já", Tocar volta com som
        ctl(tocando ? "pause" : "play", 0);
        tocando = !tocando;
        if (botaoTocar != null) botaoTocar.setText(tocando ? "Pausar" : "Tocar");
        falar(tocando ? "Tocando" : "Pausado");
        Reproducao.atualizar(tocando, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000));
    }

    private void pular(int s) {
        if (semVideo) { falar("Ainda carregando."); return; }
        ctl("seek", s);
        tPos = Math.max(0, tPos + s);
        falar(s > 0 ? "Avançou 10 segundos" : "Voltou 10 segundos");
    }

    private void trocar(int d) {
        int k = indice + d;
        if (k < 0) { falar("É o primeiro da lista."); return; }
        if (k >= fila.size()) {
            if (!local && temProxima && itens.size() == fila.size()) falar("Fim da página. Use Voltar à lista e Próxima página.");
            else falar("É o último da lista.");
            return;
        }
        tocarIndice(k);
    }

    private void acabouVideo() {
        if (Dados.proximoAuto(this) && indice + 1 < fila.size()) { falar("Próximo."); tocarIndice(indice + 1); }
        else { tocando = false; if (botaoTocar != null) botaoTocar.setText("Tocar"); falar("Terminou."); }
    }

    private void silenciarJa() {
        ctl("pause", 0);
        tocando = false; silenciado = true;
        Reg.a("silenciado (botão ou chacoalhada)");
        Reproducao.atualizar(false, tituloPlayer, (long) (tPos * 1000), (long) (tDur * 1000));
        if (botaoTocar != null) botaoTocar.setText("Tocar");
        falar("Silenciado");
        if (Dados.sairAoSilenciar(this)) moveTaskToBack(true);
    }

    private void fecharPlayer() {
        h.removeCallbacks(vigia);
        pararFontes();
        Reproducao.parar(this);
        tocando = false; semVideo = true; fimSono = 0; local = false; permitiuAlto = false;
    }

    /** Chamado pelo serviço (botões da notificação e da tela de bloqueio). */
    static void comando(String c) {
        MainActivity m = ref;
        if (m == null) return;
        m.h.post(() -> {
            switch (c) {
                case "tocar": if (!m.tocando) { m.ctl("mute", 0); m.ctl("play", 0); m.tocando = true; m.silenciado = false; } break;
                case "pausar": if (m.tocando) { m.ctl("pause", 0); m.tocando = false; } break;
                case "avancar": m.ctl("seek", 10); break;
                case "voltar": m.ctl("seek", -10); break;
                case "proximo": m.trocar(1); break;
                case "anterior": m.trocar(-1); break;
                default: break;
            }
            if (m.botaoTocar != null) m.botaoTocar.setText(m.tocando ? "Pausar" : "Tocar");
        });
    }
    static void comandoPos(double seg) {
        MainActivity m = ref;
        if (m != null) m.h.post(() -> m.ctl("to", seg));
    }

    /**
     * Fecha de verdade: para o som e os downloads, apaga as buscas (lista, termo, recentes) e o que a página escondida
     * guardou (cookies, cache, histórico), tira o app dos recentes e mata o processo. Favoritos e baixados ficam.
     */
    private void fecharApp() {
        falar("Fechando e apagando a busca");
        Reg.a("fechar o app");
        fecharPlayer();
        Baixador.cancelarTudo();
        Dados.limparBuscas(this);
        termo = ""; itens = new ArrayList<>(); fila = new ArrayList<>(); pagina = 1;
        try {
            site.cancelar();
            site.limpar();
            android.webkit.CookieManager.getInstance().removeAllCookies(null);
            android.webkit.CookieManager.getInstance().flush();
            android.webkit.WebStorage.getInstance().deleteAllData();
        } catch (Exception e) { /* nada */ }
        h.postDelayed(() -> {
            finishAndRemoveTask();
            h.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300);
        }, 900);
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
