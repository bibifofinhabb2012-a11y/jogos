package br.lancador.app;

import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Ajudante do Lançador (1.5): um serviço de acessibilidade que trabalha ao lado do TalkBack (ou de outro leitor), sem
 * tomar o lugar dele. Ele:
 *  - 2.2: aparece para a pessoa como "a assistente nos outros apps" (é o mesmo serviço; o nome vem da Persona). O atalho
 *    do volume (1.5 a 2.1) saiu: no HyperOS com o TalkBack ele não funcionava. Para chamar: o botão ou gesto de
 *    acessibilidade, o bloco dos ajustes rápidos, o assistente do Android ou pedindo à assistente;
 *  - botões sem nome: quando o leitor para num botão sem nome, a IA olha o desenho e fala o que ele parece fazer;
 *  - lê a tela de qualquer app (a árvore de acessibilidade) e tira a foto da tela sem pedir permissão a cada vez
 *    (Android 11+), para "O que tem nesta tela?" e para o agente que usa os apps;
 *  - mantém vivos os gatilhos das rotinas e o anúncio de quem está ligando (receptores registrados aqui, porque o
 *    Android mantém o serviço de acessibilidade sempre ligado, sem notificação fixa).
 */
public class Ajudante extends AccessibilityService {
    static Ajudante ativo;
    private final Handler h = new Handler(Looper.getMainLooper());

    static boolean ligado(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName cn = new ComponentName(c, Ajudante.class);
        return s != null && (s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString()));
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ajudante", Context.MODE_PRIVATE); }
    static boolean nomearBotoes(Context c) { return prefs(c).getBoolean("botoes", false) && !IA.chave(c).isEmpty(); }

    /**
     * 2.38: liga a assistente nos outros apps sozinha a cada abertura do Lançador (padrão: NÃO — ela fica desligada
     * até a pessoa pedir, numa das telas que já avisam quando falta). Antes disto, o Ajudante ligava sozinho sempre
     * que o Shizuku estava pronto (ver PermissoesActivity.autoLiberar), e por isso ficava ligado o tempo todo, o que
     * é exatamente o tipo de serviço de acessibilidade que o antifraude de banco observa.
     */
    static boolean autoLigar(Context c) { return prefs(c).getBoolean("auto_ligar", false); }
    static void autoLigar(Context c, boolean v) { prefs(c).edit().putBoolean("auto_ligar", v).apply(); }

    /**
     * 1.9.1: o que o Ajudante faz (Configurações, IA e assistente, Assistente nos outros apps, O que faz nos outros apps). Cada ajuda se liga e desliga sozinha;
     * "volume" e "botoes" já existiam com essas chaves. As outras começam ligadas.
     */
    static final String[][] AJUDAS = {
            {"tela", "Ler e descrever a tela", "pedindo à assistente ou pelo bloco dos ajustes rápidos: a IA conta o que tem na tela"},
            {"agente", "Tarefas nos apps", "o agente que mexe nos apps por você, sempre perguntando antes de enviar, pagar ou apagar"},
            {"rotinas", "Rotinas com o Lançador fechado", "carregador, fone, Bluetooth, desbloquear e ligações disparam as suas rotinas"},
            {"whatsapp", "Perceber quando você atende no WhatsApp", "o Atendimento do Lançador fica quieto na conversa que você abriu ou está escrevendo"},
            {"botao", "Botão ou gesto de acessibilidade", "abre a assistente; com o foco numa figurinha, descreve a figurinha"},
    };
    static boolean faz(Context c, String ajuda) { return prefs(c).getBoolean("faz_" + ajuda, true); }
    static void fazer(Context c, String ajuda, boolean v) {
        prefs(c).edit().putBoolean("faz_" + ajuda, v).apply();
        if (ajuda.equals("rotinas") && ativo != null) { if (v) Gatilhos.ligar(ativo); else Gatilhos.desligar(ativo); }
    }

    /** Apps em que o Ajudante não dá nome a botões (a pessoa escolhe; por exemplo, um app que já é acessível). */
    static boolean foraDosBotoes(Context c, String pacote) { return prefs(c).getStringSet("fora_botoes", java.util.Collections.emptySet()).contains(pacote); }
    static void botoesNoApp(Context c, String pacote, boolean sim) {
        java.util.Set<String> s = new java.util.HashSet<>(prefs(c).getStringSet("fora_botoes", java.util.Collections.emptySet()));
        if (sim) s.remove(pacote); else s.add(pacote);
        prefs(c).edit().putStringSet("fora_botoes", s).apply();
    }
    /** Pacotes que já têm nomes de botões guardados, com quantos. */
    static java.util.Map<String, Integer> appsComBotoes(Context c) {
        java.util.Map<String, Integer> m = new java.util.TreeMap<>();
        for (String k : prefs(c).getAll().keySet()) {
            if (!k.startsWith("b:")) continue;
            int i = k.indexOf('|');
            String p = i > 2 ? k.substring(2, i) : "";
            if (!p.isEmpty()) m.put(p, m.getOrDefault(p, 0) + 1);
        }
        return m;
    }
    static void esquecerBotoesDe(Context c, String pacote) {
        SharedPreferences.Editor ed = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) if (k.startsWith("b:" + pacote + "|")) ed.remove(k);
        ed.apply();
    }

    /** Abre a tela do Android onde se liga o ajudante; com o Shizuku, liga direto. */
    static void ligar(Context c, Runnable depois) {
        if (Privilegio.pronto()) {
            new Thread(() -> {
                String comp = new ComponentName(c, Ajudante.class).flattenToString();
                Privilegio.rodar("appops set " + c.getPackageName() + " ACCESS_RESTRICTED_SETTINGS allow");
                Privilegio.Saida s = Privilegio.rodar("settings get secure enabled_accessibility_services");
                String atual = s.texto == null ? "" : s.texto.trim();
                if (atual.equals("null")) atual = "";
                if (!atual.contains(comp)) {
                    String novo = atual.isEmpty() ? comp : atual + ":" + comp;
                    Privilegio.rodar("settings put secure enabled_accessibility_services " + novo);
                    Privilegio.rodar("settings put secure accessibility_enabled 1");
                }
                if (depois != null) new Handler(Looper.getMainLooper()).postDelayed(depois, 800);
            }).start();
            return;
        }
        try { c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { /* nada */ }
        if (depois != null) depois.run();
    }

    // ---------------------------------------------------------------- Pausa nos apps de banco (2.8)
    // Quando um banco vem para a frente, o Ajudante tira a si mesmo da lista de serviços de acessibilidade (deixando o
    // TalkBack), fica de olho no app da frente e, ao sair do banco, se recoloca. Tudo num script que roda DENTRO do
    // Shizuku (processo do shell): continua mesmo se o Lançador for fechado, então o Ajudante volta de qualquer jeito.
    // Enquanto o banco está aberto, o serviço está mesmo desligado — não é disfarce. Ver Banco.java.
    static volatile boolean pausando = false;

    static void pausarPorBanco(Context c) { pausarPorBanco(c, true); }

    /** antes = o Lançador está prestes a abrir o banco: o script espera o banco aparecer (até 20 s) antes de religar. */
    static void pausarPorBanco(Context c, boolean jaNoBanco) {
        synchronized (Ajudante.class) { if (pausando) return; pausando = true; }
        final boolean visto0 = jaNoBanco;
        final String comp = new ComponentName(c, Ajudante.class).flattenToString();
        final String pacote = c.getPackageName();
        StringBuilder pk = new StringBuilder();
        for (String p : Banco.lista(c)) pk.append(p).append(' ');
        final String pkgs = pk.toString().trim();
        new Thread(() -> {
            try {
                // o loop escreve nada na saída (evita SIGPIPE se o Lançador morrer): só mexe nos ajustes
                String s =
                        "C='" + comp + "'\n" +
                        "LOG=/sdcard/lancador-banco.txt\n" +
                        "L() { echo \"$(date +%T) $*\" >> $LOG 2>/dev/null; }\n" +
                        "[ -f $LOG ] && [ $(wc -c < $LOG) -gt 6000 ] && : > $LOG\n" +
                        "L \"--- pausa 2.33 (visto banco inicial=" + (visto0 ? 1 : 0) + ")\"\n" +
                        "PK='" + pkgs + "'\n" +
                        "appops set " + pacote + " ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1\n" +
                        "CUR=$(settings get secure enabled_accessibility_services 2>/dev/null)\n" +
                        "[ \"$CUR\" = null ] && CUR=''\n" +
                        "NEW=$(echo \"$CUR\" | tr ':' '\\n' | grep -v \"^" + pacote + "/\" | tr '\\n' ':' | sed 's/:*$//')\n" +
                        "settings put secure enabled_accessibility_services \"$NEW\" >/dev/null 2>&1\n" +
                        "L \"desligou o Ajudante; ficou: $NEW\"\n" +
                        "i=0\n" +
                        "LF=''\n" +
                        "V=" + (visto0 ? 1 : 0) + "\n" +
                        "while [ $i -lt 1800 ]; do\n" +
                        "  F=$(dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity|mCurrentFocus' | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -n1 | cut -d/ -f1)\n" +
                        "  [ \"$F\" != \"$LF\" ] && { L \"frente: '$F' (visto banco=$V, seg=$i)\"; LF=\"$F\"; }\n" +
                        "  case \" $PK \" in *\" $F \"*) V=1 ;; *) [ -n \"$F\" ] && { [ $V = 1 ] || [ $i -ge 20 ] ; } && break ;; esac\n" +
                        "  sleep 1\n" +
                        "  i=$((i+1))\n" +
                        "done\n" +
                        "L \"religando: saiu do laço com frente '$F', visto banco=$V, seg=$i\"\n" +
                        "CUR=$(settings get secure enabled_accessibility_services 2>/dev/null)\n" +
                        "[ \"$CUR\" = null ] && CUR=''\n" +
                        "case \":$CUR:\" in *\":$C:\"*|*\":" + pacote + "/.Ajudante:\"*) : ;; *) settings put secure enabled_accessibility_services \"${CUR:+$CUR:}$C\" >/dev/null 2>&1 ;; esac\n" +
                        "settings put secure accessibility_enabled 1 >/dev/null 2>&1\n";
                Privilegio.rodar(s);
            } finally {
                pausando = false;
            }
        }).start();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        ativo = this;
        aplicarConfig();
        // 2.0: o Ajudante só recebe do Android o que as funções ligadas usam (ver aplicarConfig)
        prefs(this).registerOnSharedPreferenceChangeListener(mudouAjuste);
        Atendimento.prefs(this).registerOnSharedPreferenceChangeListener(mudouAjuste);
        IA.prefs(this).registerOnSharedPreferenceChangeListener(mudouAjuste);
        // botão de acessibilidade (ou gesto de acessibilidade do Android): Falar com a assistente
        try {
            getAccessibilityButtonController().registerAccessibilityButtonCallback(new AccessibilityButtonController.AccessibilityButtonCallback() {
                @Override public void onClicked(AccessibilityButtonController c) {
                    if (Agente.rodando) { Agente.parar(Ajudante.this); return; }
                    if (!faz(Ajudante.this, "botao")) return;
                    if (figurinhaComFoco(false)) return;
                    // 2.2: o gesto pode falar o resumo do que chegou, sem tirar a pessoa do app
                    if (Persona.atalho(Ajudante.this).equals("resumo")) Resumo.falar(Ajudante.this);
                    else abrir(Persona.telaDoAtalho(Ajudante.this));
                }
            });
        } catch (Throwable e) { /* nada */ }
        if (faz(this, "rotinas")) Gatilhos.ligar(this);
    }

    // ---------------------------------------------------------------- Mais leve (2.0)
    // Antes o Ajudante pedia ao Android todos os eventos (inclusive cada mudança de conteúdo da tela) e todos os itens,
    // até os que não importam, em todos os apps. Isso pesa no celular inteiro junto com o TalkBack. Agora cada coisa
    // só é pedida enquanto uma função ligada precisa dela.
    private final SharedPreferences.OnSharedPreferenceChangeListener mudouAjuste = (sp, k) -> reconfigurar();
    private int leituraCompleta = 0;

    /** Refaz o que o Ajudante pede ao Android (chamar quando um ajuste muda ou o agente começa e termina). */
    static void reconfigurar() { Ajudante a = ativo; if (a != null) a.h.post(a::aplicarConfig); }

    private void aplicarConfig() {
        AccessibilityServiceInfo i = getServiceInfo();
        if (i == null) return;
        boolean agente = Agente.rodando;
        int ev = 0;
        if (nomearBotoes(this) || !"nao".equals(modoFigurinhas(this))) ev |= AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED;
        if (faz(this, "whatsapp") && Atendimento.ligado(this)) ev |= AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED;
        if (agente) ev |= AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
        if (Banco.pausarLigado(this)) ev |= AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        int f = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        if (faz(this, "botao")) f |= AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON;
        if (agente || leituraCompleta > 0) f |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        i.eventTypes = ev;
        i.flags = f;
        i.notificationTimeout = agente ? 100 : 400;
        try { setServiceInfo(i); } catch (Exception e) { /* nada */ }
    }

    /** Para ler a tela inteira (descrever, agente): pede também os itens que não importam, só durante a leitura. */
    void lerTudo(boolean sim) { leituraCompleta = Math.max(0, leituraCompleta + (sim ? 1 : -1)); aplicarConfig(); }

    @Override
    public boolean onUnbind(Intent intent) {
        try {
            prefs(this).unregisterOnSharedPreferenceChangeListener(mudouAjuste);
            Atendimento.prefs(this).unregisterOnSharedPreferenceChangeListener(mudouAjuste);
            IA.prefs(this).unregisterOnSharedPreferenceChangeListener(mudouAjuste);
        } catch (Exception e) { /* nada */ }
        Gatilhos.desligar(this);
        if (ativo == this) ativo = null;
        return super.onUnbind(intent);
    }

    @Override public void onInterrupt() {}

    private void abrir(Class<?> c) {
        try { startActivity(new Intent(this, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
        catch (Exception e) { Fala.falar(this, "Não consegui abrir."); }
    }

    // ---------------------------------------------------------------- Descrever o que está no foco (2.2)

    /**
     * Do bloco dos ajustes rápidos ou do pedido à assistente: se o foco do leitor está (ou acabou de estar) numa figurinha,
     * descreve a figurinha; senão, descreve a tela. Espera a janela da assistente ou o painel fecharem.
     */
    void descreverFoco() {
        h.postDelayed(() -> { if (!figurinhaComFoco(true)) descreverTela(false); }, 900);
    }

    private void vibrar() {
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createOneShot(60, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception e) { /* nada */ }
    }

    // ---------------------------------------------------------------- Ler a tela

    interface AoCapturar { void pronto(Bitmap b, String erro); }

    /** Foto da tela, sem pedir permissão (Android 11+). */
    void capturar(AoCapturar ao) {
        if (Build.VERSION.SDK_INT < 30) { ao.pronto(null, "precisa do Android 11 ou mais novo"); return; }
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    Bitmap hw = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                    Bitmap b = hw == null ? null : hw.copy(Bitmap.Config.ARGB_8888, false);
                    try { r.getHardwareBuffer().close(); } catch (Exception e) { /* nada */ }
                    ao.pronto(b, b == null ? "a foto veio vazia" : null);
                }
                @Override public void onFailure(int cod) { ao.pronto(null, "o Android não deixou (código " + cod + ")"); }
            });
        } catch (Exception e) { ao.pronto(null, e.getMessage()); }
    }

    /** A janela do app que está na frente (não a do teclado, nem a do próprio leitor). */
    AccessibilityNodeInfo raizDoApp() {
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && w.isActive()) { AccessibilityNodeInfo r = w.getRoot(); if (r != null) return r; }
            }
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION) { AccessibilityNodeInfo r = w.getRoot(); if (r != null) return r; }
            }
        } catch (Exception e) { /* nada */ }
        return getRootInActiveWindow();
    }

    /**
     * 2.7: toca no interruptor principal da tela de ajustes aberta (como o do ponto de acesso), e volta.
     * O Android 13+ não tem comando do Shizuku confiável para o roteador; por isso a assistente toca por você.
     * Procura um interruptor perto de uma das palavras; sem achar, o primeiro interruptor da tela. Devolve pelo "fim" o estado novo ("ligado", "desligado") ou null.
     */
    static void tocarInterruptor(String[] palavras, java.util.function.Consumer<String> fim) {
        Ajudante a = ativo;
        if (a == null) { fim.accept(null); return; }
        a.h.postDelayed(() -> {
            AccessibilityNodeInfo r = a.raizDoApp();
            AccessibilityNodeInfo alvo = null, primeiro = null;
            java.util.ArrayDeque<AccessibilityNodeInfo> fila = new java.util.ArrayDeque<>();
            if (r != null) fila.add(r);
            int vistos = 0;
            while (!fila.isEmpty() && vistos++ < 600) {
                AccessibilityNodeInfo n = fila.poll();
                if (n == null) continue;
                if (n.isCheckable()) {
                    if (primeiro == null) primeiro = n;
                    String perto = textoPerto(n);
                    for (String p : palavras) if (perto.contains(p)) { alvo = n; break; }
                    if (alvo != null) break;
                }
                for (int k = 0; k < n.getChildCount(); k++) fila.add(n.getChild(k));
            }
            if (alvo == null) alvo = primeiro;
            if (alvo == null) { fim.accept(null); return; }
            boolean antes = alvo.isChecked();
            AccessibilityNodeInfo clicar = alvo;
            while (clicar != null && !clicar.isClickable()) clicar = clicar.getParent();
            if (clicar == null || !clicar.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { fim.accept(null); return; }
            a.h.postDelayed(() -> { a.performGlobalAction(GLOBAL_ACTION_BACK); fim.accept(antes ? "desligado" : "ligado"); }, 900);
        }, 1800);
    }

    private static String textoPerto(AccessibilityNodeInfo n) {
        StringBuilder b = new StringBuilder();
        AccessibilityNodeInfo p = n.getParent();
        for (AccessibilityNodeInfo x : new AccessibilityNodeInfo[]{n, p}) {
            if (x == null) continue;
            if (x.getText() != null) b.append(x.getText()).append(' ');
            if (x.getContentDescription() != null) b.append(x.getContentDescription()).append(' ');
            for (int k = 0; k < x.getChildCount(); k++) { AccessibilityNodeInfo c = x.getChild(k); if (c != null && c.getText() != null) b.append(c.getText()).append(' '); }
        }
        return b.toString().toLowerCase(java.util.Locale.ROOT);
    }

    /** Pacote do app da frente. */
    String appDaFrente() {
        AccessibilityNodeInfo r = raizDoApp();
        return r == null || r.getPackageName() == null ? "" : r.getPackageName().toString();
    }

    /**
     * A tela em texto, numerada, para a IA: cada item com tipo, texto, se dá para tocar, escrever ou rolar.
     * nos recebe os nós na mesma ordem dos números (o agente toca pelo número).
     */
    String telaEmTexto(List<AccessibilityNodeInfo> nos) {
        AccessibilityNodeInfo r = raizDoApp();
        if (r == null) return "(não consegui ler a tela)";
        StringBuilder s = new StringBuilder();
        s.append("App: ").append(nomeDoApp(r.getPackageName() == null ? "" : r.getPackageName().toString())).append('\n');
        percorrer(r, s, nos, 0);
        return s.length() > 12000 ? s.substring(0, 12000) + "\n(…)" : s.toString();
    }

    private void percorrer(AccessibilityNodeInfo n, StringBuilder s, List<AccessibilityNodeInfo> nos, int nivel) {
        if (n == null || !n.isVisibleToUser() || nivel > 40 || nos.size() > 400) return;
        CharSequence t = n.getText(), d = n.getContentDescription();
        String txt = (t == null ? "" : t.toString().trim());
        String desc = (d == null ? "" : d.toString().trim());
        boolean toca = n.isClickable() || n.isLongClickable(), escreve = n.isEditable(), rola = n.isScrollable();
        if (toca || escreve || rola || !txt.isEmpty() || !desc.isEmpty()) {
            nos.add(n);
            String cls = n.getClassName() == null ? "" : n.getClassName().toString();
            cls = cls.substring(cls.lastIndexOf('.') + 1);
            s.append('[').append(nos.size()).append("] ").append(cls);
            if (!txt.isEmpty()) s.append(" \"").append(txt.length() > 200 ? txt.substring(0, 200) + "…" : txt).append('"');
            if (!desc.isEmpty() && !desc.equals(txt)) s.append(" (").append(desc).append(')');
            if (n.getViewIdResourceName() != null) s.append(" id=").append(n.getViewIdResourceName().replaceAll(".*:id/", ""));
            if (toca) s.append(" [toque]");
            if (escreve) s.append(" [escrever]");
            if (rola) s.append(" [rolar]");
            if (n.isCheckable()) s.append(n.isChecked() ? " [marcado]" : " [desmarcado]");
            if (!n.isEnabled()) s.append(" [desativado]");
            if (n.isSelected()) s.append(" [selecionado]");
            s.append('\n');
        }
        for (int k = 0; k < n.getChildCount(); k++) percorrer(n.getChild(k), s, nos, nivel + 1);
    }

    String nomeDoApp(String p) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p, 0)).toString(); } catch (Exception e) { return p; }
    }

    /** "O que tem nesta tela?": foto + árvore para a IA; a resposta abre na janela de respostas. */
    void descreverTela(boolean lerTexto) {
        if (!faz(this, "tela")) { Fala.falar(this, "Ler e descrever a tela está desligado. Configurações, IA e assistente, Assistente nos outros apps, O que faz nos outros apps."); return; }
        if (IA.chave(this).isEmpty()) { Fala.falar(this, "Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        Fala.falar(this, "Olhando a tela.", true);
        List<AccessibilityNodeInfo> nos = new ArrayList<>();
        lerTudo(true);
        String arvore;
        try { arvore = telaEmTexto(nos); } finally { lerTudo(false); }
        capturar((b, erro) -> {
            TelaGuardada.foto = b;
            TelaGuardada.arvore = arvore;
            abrirDescrever(lerTexto);
        });
    }

    private void abrirDescrever(boolean lerTexto) {
        try {
            startActivity(new Intent(this, DescreverActivity.class).setAction(lerTexto ? DescreverActivity.LER_TELA_PRONTA : DescreverActivity.DESCREVER_TELA_PRONTA)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { Fala.falar(this, "Não consegui abrir a descrição."); }
    }

    /** Guarda a última foto e a árvore entre o ajudante e a janela da descrição. */
    static final class TelaGuardada { static Bitmap foto; static String arvore; }

    // ---------------------------------------------------------------- 2.1: Descrever figurinhas

    /** auto: quando o leitor para numa figurinha; pedir: pelo gesto de acessibilidade, o bloco ou a assistente; nao: desligado. */
    static String modoFigurinhas(Context c) { return prefs(c).getString("figurinhas", "pedir"); }
    static final String[] MODOS_FIGURINHAS = {"auto", "pedir", "nao"};
    static final String[] NOMES_FIGURINHAS = {"Sozinho, quando o leitor para nela", "Quando eu pedir (gesto de acessibilidade, bloco ou pedindo)", "Desligado"};

    static final String INSTR_FIGURINHA = "Você descreve figurinhas do WhatsApp para uma pessoa cega, em português do Brasil. "
            + "Uma frase curta, de até 25 palavras: quem ou o que aparece, a expressão e o que está fazendo. "
            + "Não comece com 'Figurinha', 'A imagem' nem 'Uma imagem'. Se houver texto escrito, termine com: Escrito: e o texto exato. "
            + "Não suponha o gênero quando não der para ver.";

    /** É uma figurinha do WhatsApp (no balão da conversa ou na bandeja de figurinhas)? */
    static boolean ehFigurinha(AccessibilityNodeInfo n) {
        if (n == null || n.getPackageName() == null || !Atendimento.eDoWhatsApp(n.getPackageName().toString())) return false;
        String d = (n.getContentDescription() == null ? "" : n.getContentDescription().toString()) + " " + (n.getText() == null ? "" : n.getText().toString());
        d = d.toLowerCase(java.util.Locale.ROOT);
        String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(java.util.Locale.ROOT);
        return d.contains("figurinha") || d.contains("sticker") || id.contains("sticker");
    }

    /** A figurinha em que o leitor parou por último (para o pedido que vem depois, de outra janela). */
    private AccessibilityNodeInfo focoFigurinha;
    private long focoFigurinhaQuando = 0;

    /**
     * Se o foco do leitor está numa figurinha, descreve só ela. recente: vale também a última em que ele parou há pouco
     * (o bloco e a assistente tiram o foco dela).
     */
    private boolean figurinhaComFoco(boolean recente) {
        if ("nao".equals(modoFigurinhas(this))) return false;
        try {
            AccessibilityNodeInfo f = findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (f != null && ehFigurinha(f)) { descreverFigurinha(f, true); return true; }
            if (recente && focoFigurinha != null && System.currentTimeMillis() - focoFigurinhaQuando < 120000 && focoFigurinha.refresh()) {
                descreverFigurinha(focoFigurinha, true);
                return true;
            }
        } catch (Exception e) { /* nada */ }
        return false;
    }

    private long ultimaFigurinha = 0;
    private String ultimaFigurinhaLugar = "";

    void descreverFigurinha(AccessibilityNodeInfo n, boolean pedido) {
        if (IA.chave(this).isEmpty()) { if (pedido) Fala.falar(this, "Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.width() < 16 || r.height() < 16) return;
        String lugar = r.toShortString();
        long agora = System.currentTimeMillis();
        if (!pedido && agora - ultimaFigurinha < 1200 && lugar.equals(ultimaFigurinhaLugar)) return;
        ultimaFigurinha = agora;
        ultimaFigurinhaLugar = lugar;
        if (pedido) Fala.falar(this, "Olhando a figurinha.", true);
        h.postDelayed(() -> capturar((b, erro) -> {
            if (b == null) { if (pedido) Fala.falar(this, "Não consegui ver a figurinha: " + erro); return; }
            Rect c = new Rect(Math.max(0, r.left), Math.max(0, r.top), Math.min(b.getWidth(), r.right), Math.min(b.getHeight(), r.bottom));
            if (c.width() < 16 || c.height() < 16) return;
            Bitmap pedaco = Bitmap.createBitmap(b, c.left, c.top, c.width(), c.height());
            String chave = "f:" + impressao(pedaco);
            String ja = prefs(this).getString(chave, "");
            if (!ja.isEmpty()) { Leitura.dizer(this, ja); return; }
            new Thread(() -> {
                try {
                    List<Object> partes = new ArrayList<>();
                    partes.add(IA.reduzir(pedaco, 512));
                    partes.add("Descreva esta figurinha.");
                    String d = IA.perguntar(this, partes, INSTR_FIGURINHA).trim().replace("\n", " ");
                    if (d.isEmpty()) return;
                    if (d.length() > 300) d = d.substring(0, 300);
                    prefs(this).edit().putString(chave, d).apply();
                    Leitura.dizer(this, d);
                } catch (Exception x) { if (pedido) Fala.falar(this, "Não consegui descrever: " + x.getMessage()); }
            }).start();
        }), pedido ? 150 : 350);
    }

    /** Impressão da imagem (dHash 9x8): a mesma figurinha dá o mesmo código, mesmo em outro lugar da tela. */
    static String impressao(Bitmap b) {
        Bitmap p = Bitmap.createScaledBitmap(b, 9, 8, true);
        long bits = 0;
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            bits <<= 1;
            if (cinza(p.getPixel(x, y)) > cinza(p.getPixel(x + 1, y))) bits |= 1;
        }
        return Long.toHexString(bits);
    }
    private static int cinza(int c) { return ((c >> 16) & 0xff) * 3 + ((c >> 8) & 0xff) * 6 + (c & 0xff); }

    static int quantasFigurinhas(Context c) {
        int n = 0;
        for (String k : prefs(c).getAll().keySet()) if (k.startsWith("f:")) n++;
        return n;
    }

    static void esquecerFigurinhas(Context c) {
        SharedPreferences.Editor ed = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) if (k.startsWith("f:")) ed.remove(k);
        ed.apply();
    }

    // ---------------------------------------------------------------- Botões sem nome

    private long ultimoBotao = 0;
    private String ultimaChave = "";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        int t = e.getEventType();
        if (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            Agente.telaMudou();
            String pkg = e.getPackageName() == null ? "" : e.getPackageName().toString();
            if (!pkg.equals(getPackageName()) && Banco.pausaAutomatica(this) && Banco.eBanco(this, pkg)) { Banco.avisarRisco(this); pausarPorBanco(this); }
        }
        if (t == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) Agente.telaMudou();
        if (t == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) { if (!faz(this, "whatsapp")) return; try { Atendimento.digitando(this, e); } catch (Throwable x) { /* nada */ } return; }
        if (t != AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) return;
        String mf = modoFigurinhas(this);
        if (!"nao".equals(mf)) {
            AccessibilityNodeInfo fn = e.getSource();
            if (fn != null && ehFigurinha(fn)) {
                if ("auto".equals(mf)) { descreverFigurinha(fn, false); return; }
                focoFigurinha = AccessibilityNodeInfo.obtain(fn);
                focoFigurinhaQuando = System.currentTimeMillis();
                return;
            }
        }
        if (!nomearBotoes(this)) return;
        AccessibilityNodeInfo n = e.getSource();
        if (n == null || !semNome(n)) return;
        if (e.getPackageName() != null && e.getPackageName().toString().equals(getPackageName())) return;
        if (e.getPackageName() != null && foraDosBotoes(this, e.getPackageName().toString())) return;
        String chave = chaveDoBotao(n);
        String ja = prefs(this).getString("b:" + chave, "");
        if (!ja.isEmpty()) { Leitura.dizer(this, ja); return; }
        long agora = System.currentTimeMillis();
        if (agora - ultimoBotao < 1200 && chave.equals(ultimaChave)) return;
        ultimoBotao = agora;
        ultimaChave = chave;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        String app = nomeDoApp(e.getPackageName() == null ? "" : e.getPackageName().toString());
        h.postDelayed(() -> capturar((b, erro) -> {
            if (b == null || r.width() < 4 || r.height() < 4) return;
            Rect c = new Rect(Math.max(0, r.left - 6), Math.max(0, r.top - 6), Math.min(b.getWidth(), r.right + 6), Math.min(b.getHeight(), r.bottom + 6));
            if (c.width() < 4 || c.height() < 4) return;
            Bitmap pedaco = Bitmap.createBitmap(b, c.left, c.top, c.width(), c.height());
            new Thread(() -> {
                try {
                    List<Object> partes = new ArrayList<>();
                    partes.add(IA.reduzir(pedaco, 384));
                    partes.add("Botão sem nome no app " + app + ".");
                    String nome = IA.perguntar(this, partes, INSTR_BOTAO).trim().replace("\n", " ").replace(".", "");
                    if (nome.isEmpty() || nome.length() > 60) return;
                    prefs(this).edit().putString("b:" + chave, nome).apply();
                    Leitura.dizer(this, "Parece: " + nome);
                } catch (Exception x) { /* calado: não atrapalha o leitor */ }
            }).start();
        }), 250);
    }

    static final String INSTR_BOTAO = "Você dá nome a botões de apps para uma pessoa cega, em português do Brasil. Recebe a imagem de um botão sem nome. "
            + "Responda só o nome da ação, em até 4 palavras, como: Compartilhar, Mais opções, Enviar áudio, Voltar, Curtir, Fechar, Pesquisar, Menu. "
            + "Se não der para saber, responda: Botão com ícone de <descrição curta do desenho>.";

    static boolean semNome(AccessibilityNodeInfo n) {
        if (!(n.isClickable() || n.isLongClickable())) return false;
        // 1.9.1: campos de edição não são botões. O leitor já diz "campo de edição" e o rótulo dele fica em outro lugar
        // da tela; a IA só adivinhava ("parece um campo de telefone") e atrapalhava.
        if (n.isEditable()) return false;
        CharSequence cls = n.getClassName();
        if (cls != null && (cls.toString().contains("EditText") || cls.toString().contains("AutoComplete") || cls.toString().contains("SearchView"))) return false;
        if (n.getLabeledBy() != null) return false;
        if (n.getInputType() != 0) return false;
        if (temTexto(n)) return false;
        for (int k = 0; k < n.getChildCount(); k++) { AccessibilityNodeInfo f = n.getChild(k); if (f != null && temTexto(f)) return false; }
        return true;
    }

    private static boolean temTexto(AccessibilityNodeInfo n) {
        CharSequence t = n.getText(), d = n.getContentDescription();
        return (t != null && t.toString().trim().length() > 0) || (d != null && d.toString().trim().length() > 0)
                || (Build.VERSION.SDK_INT >= 26 && n.getHintText() != null && n.getHintText().length() > 0);
    }

    private static String chaveDoBotao(AccessibilityNodeInfo n) {
        String p = n.getPackageName() == null ? "" : n.getPackageName().toString();
        String id = n.getViewIdResourceName();
        if (id != null) return p + "|" + id;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return p + "|" + n.getClassName() + "|" + r.width() + "x" + r.height() + "@" + (r.left / 20) + "," + (r.top / 20);
    }

    static int quantosBotoes(Context c) {
        int n = 0;
        for (String k : prefs(c).getAll().keySet()) if (k.startsWith("b:")) n++;
        return n;
    }

    static void esquecerBotoes(Context c) {
        SharedPreferences.Editor ed = prefs(c).edit();
        for (String k : prefs(c).getAll().keySet()) if (k.startsWith("b:")) ed.remove(k);
        ed.apply();
    }
}
