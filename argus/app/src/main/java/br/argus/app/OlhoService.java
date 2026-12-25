package br.argus.app;

import android.Manifest;
import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.accessibility.AccessibilityWindowInfo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Os olhos: lê telas, fotografa e toca. Todo o trabalho roda numa linha só ("mesa"), fora da principal. */
public final class OlhoService extends AccessibilityService {
    static final String DESLIGADO = "o Argus não está ligado na acessibilidade";
    private static final String CANAL = "teste";
    private static final int AVISO = 1;

    static volatile OlhoService eu;
    /** Avisado (na linha principal) quando o serviço liga, desliga, ou o teste começa ou termina. */
    static volatile Runnable aoMudar;

    /** Pacote em teste, ou vazio. Lido de qualquer linha. */
    static volatile String emTeste = "";
    static volatile String nomeEmTeste = "";

    private final Handler principal = new Handler(Looper.getMainLooper());
    private HandlerThread linha;
    private Handler mesa;
    private AccessibilityButtonController.AccessibilityButtonCallback botao;

    // só na mesa
    private Teste teste;
    private List<AccessibilityNodeInfo> numerados;
    private Foto pendente;
    private boolean vaziaAntes;

    // escritos na linha principal, lidos na mesa
    private volatile String ultimoFoco = "", janelaAtual = "";
    private volatile boolean mudouJanela = true, rolou;
    private long primeiraMudanca;

    private static final class Foto { byte[] png; String motivo = "", arvore = ""; }

    // ---------- ciclo de vida ----------

    @Override protected void onServiceConnected() {
        linha = new HandlerThread("argus-mesa");
        linha.start();
        mesa = new Handler(linha.getLooper());
        mesa.post(() -> { if (Pasta.recuperar(this)) avisarPronto("O teste anterior foi interrompido. O relatório dele está salvo."); });
        botao = new AccessibilityButtonController.AccessibilityButtonCallback() {
            @Override public void onClicked(AccessibilityButtonController c) { mesa.post(OlhoService.this::apertouBotao); }
        };
        getAccessibilityButtonController().registerAccessibilityButtonCallback(botao);
        eu = this;
        mudou();
    }

    @Override public void onDestroy() {
        eu = null;
        emTeste = "";
        nomeEmTeste = "";
        if (botao != null) getAccessibilityButtonController().unregisterAccessibilityButtonCallback(botao);
        if (mesa != null) {
            mesa.removeCallbacksAndMessages(null);
            Context c = getApplicationContext();
            mesa.post(() -> {
                teste = null;
                c.getSystemService(NotificationManager.class).cancel(AVISO);
                Pasta.recuperar(c);
            });
            linha.quitSafely();
        }
        mudou();
        super.onDestroy();
    }

    @Override public void onInterrupt() { }

    private void mudou() {
        principal.post(() -> { Runnable r = aoMudar; if (r != null) r.run(); });
    }

    static boolean ligado(Context c) {
        if (eu != null) return true;
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (s == null) return false;
        ComponentName meu = new ComponentName(c, OlhoService.class);
        for (String p : s.split(":")) if (meu.equals(ComponentName.unflattenFromString(p))) return true;
        return false;
    }

    /** Serviço pronto; se acabou de ser ligado, espera um pouco por ele. */
    static OlhoService esperar(Context c) throws Falha {
        for (int i = 0; i < 40 && eu == null && ligado(c); i++) SystemClock.sleep(100);
        OlhoService s = eu;
        if (s == null) throw new Falha(DESLIGADO);
        return s;
    }

    /** Roda na mesa e espera a resposta. Nunca chamar da linha principal. */
    <T> T naMesa(Callable<T> c) throws Falha {
        FutureTask<T> f = new FutureTask<>(c);
        if (!mesa.post(f)) throw new Falha(DESLIGADO);
        try { return f.get(30, TimeUnit.SECONDS); }
        catch (ExecutionException e) {
            if (e.getCause() instanceof Falha) throw (Falha) e.getCause();
            throw new Falha("erro interno do Argus: " + Analise.limpo(String.valueOf(e.getCause())));
        } catch (TimeoutException e) {
            f.cancel(false);
            throw new Falha("o Argus demorou mais de 30 segundos para responder");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Falha("o comando foi interrompido");
        }
    }

    // ---------- eventos do app em teste ----------

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        String alvo = emTeste;
        if (alvo.isEmpty()) return;
        int tipo = e.getEventType();
        if (tipo == AccessibilityEvent.TYPE_WINDOWS_CHANGED) { agendar(); return; } // sem pacote; a leitura confere de quem é a janela
        if (e.getPackageName() == null || !alvo.contentEquals(e.getPackageName())) return;
        String classe = e.getClassName() == null ? "" : e.getClassName().toString();
        switch (tipo) {
            case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
                String t = Analise.limpo(String.join(" ", textos(e)));
                janelaAtual = Analise.curto(t.isEmpty() ? classe.substring(classe.lastIndexOf('.') + 1) : t, 120);
                mudouJanela = true;
                agendar();
                break;
            case AccessibilityEvent.TYPE_VIEW_SCROLLED:
                rolou = true;
                agendar();
                break;
            case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
                agendar();
                break;
            case AccessibilityEvent.TYPE_ANNOUNCEMENT:
                registrar("Anúncio", falado(e, classe));
                break;
            case AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED:
                if (!(e.getParcelableData() instanceof Notification)) registrar("Aviso na tela (toast)", falado(e, classe));
                break;
            case AccessibilityEvent.TYPE_VIEW_CLICKED:
                registrar("Tocou em", falado(e, classe));
                break;
            case AccessibilityEvent.TYPE_VIEW_LONG_CLICKED:
                registrar("Tocou e segurou em", falado(e, classe));
                break;
            case AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED:
                ultimoFoco = falado(e, classe);
                break;
            default:
        }
    }

    private static List<CharSequence> textos(AccessibilityEvent e) {
        List<CharSequence> r = new ArrayList<>();
        for (CharSequence s : e.getText()) if (s != null) r.add(s);
        return r;
    }

    /** O que está escrito em campo (senha ou não) nunca sai do evento. */
    private static String falado(AccessibilityEvent e, String classe) {
        if (e.isPassword()) return "campo de senha";
        if (classe.contains("EditText")) return "campo de edição";
        String d = Analise.limpo(e.getContentDescription());
        if (d.isEmpty()) d = Analise.limpo(String.join(", ", textos(e)));
        return d.isEmpty() ? "elemento sem texto (" + classe.substring(classe.lastIndexOf('.') + 1) + ")" : Analise.curto(d, 500);
    }

    private void registrar(String oQue, String texto) {
        Date agora = new Date();
        mesa.post(() -> { if (teste != null) teste.registrar(oQue, texto, agora); });
    }

    private final Runnable olhar = () -> {
        primeiraMudanca = 0;
        mesa.post(() -> olharTela(false));
    };

    /** Espera a tela assentar (meio segundo parada), mas nunca mais de dois segundos. */
    private void agendar() {
        long agora = SystemClock.uptimeMillis();
        if (primeiraMudanca == 0) primeiraMudanca = agora;
        principal.removeCallbacks(olhar);
        principal.postAtTime(olhar, Math.min(agora + 500, primeiraMudanca + 2000));
    }

    private void olharTela(boolean segundaVez) {
        if (teste == null) return;
        AccessibilityWindowInfo[] j = new AccessibilityWindowInfo[1];
        AccessibilityNodeInfo raiz = raizDoTeste(j);
        if (raiz == null) return;
        Leitor l = new Leitor(raiz, getResources().getDisplayMetrics().density);
        if (l.itens.isEmpty() && !segundaVez && !vaziaAntes) { // pode ser só a tela abrindo
            mesa.postDelayed(() -> olharTela(true), 1500);
            return;
        }
        vaziaAntes = l.itens.isEmpty();
        boolean soRolou = rolou && !mudouJanela;
        rolou = false;
        mudouJanela = false;
        String titulo = janelaAtual;
        if (j[0] != null && !Analise.limpo(j[0].getTitle()).isEmpty()) titulo = Analise.curto(Analise.limpo(j[0].getTitle()), 120);
        if (teste.leu(l.itens, titulo, soRolou, new Date())) guardarRascunho();
    }

    private void guardarRascunho() { Pasta.rascunho(this, teste.relatorio(new Date(), "")); }

    /** Janela do app em teste que está valendo (a ativa; senão, a de cima). */
    private AccessibilityNodeInfo raizDoTeste(AccessibilityWindowInfo[] qual) {
        AccessibilityNodeInfo achada = null;
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            if (achada != null && !w.isActive()) continue;
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null || r.getPackageName() == null || !teste.pacote.contentEquals(r.getPackageName())) continue;
            achada = r;
            qual[0] = w;
            if (w.isActive()) break;
        }
        return achada;
    }

    // ---------- começar, marcar, terminar ----------

    /** Por que este app não pode ser testado, ou null. */
    static String recusa(Context c, String pacote, String nome) {
        if (pacote.equals(c.getPackageName())) return "o Argus não testa a si mesmo";
        if (Restritos.banco(pacote, nome)) return "este parece ser um app de banco ou de pagamento, e o Argus não registra esses apps";
        if (pacote.equals(teclado(c))) return "este é o seu teclado, e o Argus não registra o teclado";
        return null;
    }

    private static String teclado(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return s == null ? "" : s.split("/")[0];
    }

    private String nomeDe(String pacote) throws PackageManager.NameNotFoundException {
        PackageManager pm = getPackageManager();
        ApplicationInfo a = pm.getApplicationInfo(pacote, 0);
        return Analise.limpo(a.loadLabel(pm));
    }

    /** Devolve um aviso, ou vazio se o app apareceu na tela. */
    String comecar(String pacote) throws Falha {
        if (teste != null) throw new Falha("já existe um teste de " + teste.nome + " em andamento; termine antes");
        PackageManager pm = getPackageManager();
        String nome;
        PackageInfo info;
        try {
            nome = nomeDe(pacote);
            info = pm.getPackageInfo(pacote, 0);
        } catch (PackageManager.NameNotFoundException e) { throw new Falha("o app " + pacote + " não está instalado"); }
        String nao = recusa(this, pacote, nome);
        if (nao != null) throw new Falha(nao);
        Intent abrir = pm.getLaunchIntentForPackage(pacote);
        if (abrir == null) throw new Falha("o app " + nome + " não tem tela para abrir");

        Date agora = new Date();
        String base = Restritos.paraPasta(nome, pacote) + "-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(agora);
        String pasta = base, usada = Pasta.prefs(this).getString("pasta", "");
        if (usada.equals(base) || usada.startsWith(base + "-")) {
            int n = usada.equals(base) ? 1 : Integer.parseInt(usada.substring(base.length() + 1));
            pasta = base + "-" + (n + 1);
        }
        AccessibilityManager am = getSystemService(AccessibilityManager.class);
        long codigo = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        String cabecalho = "App: " + nome + "\nPacote: " + pacote + "\nVersão do app: " + info.versionName + " (código " + codigo + ")"
            + "\nAparelho: " + Build.MANUFACTURER + " " + Build.MODEL
            + "\nAndroid: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), sistema " + Build.DISPLAY
            + "\nLeitor de tela por toque: " + (am.isTouchExplorationEnabled() ? "ligado" : "desligado")
            + "\nTamanho da letra: " + Math.round(getResources().getConfiguration().fontScale * 100) + " por cento"
            + "\nArgus: " + versao(this) + "\n";
        Pasta.abrir(this, pasta, nome);
        teste = new Teste(pacote, nome, pasta, cabecalho, agora);
        ultimoFoco = "";
        janelaAtual = "";
        mudouJanela = true;
        rolou = false;
        vaziaAntes = false;
        guardarRascunho();
        nomeEmTeste = nome;
        emTeste = pacote;
        mudou();
        notificar("Teste em andamento");
        falar("Teste de " + nome + " começado. Para marcar um problema ou terminar, use a notificação ou o botão de acessibilidade.");
        String aviso = "";
        abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(abrir); } catch (RuntimeException e) { aviso = "o Android não deixou abrir o app"; }
        boolean apareceu = false;
        for (int i = 0; i < 20 && aviso.isEmpty() && !apareceu; i++) {
            SystemClock.sleep(250);
            apareceu = raizDoTeste(new AccessibilityWindowInfo[1]) != null;
        }
        if (apareceu) principal.post(this::agendar);
        else if (aviso.isEmpty()) aviso = "o app não apareceu na tela em 5 segundos";
        if (!aviso.isEmpty()) { aviso += "; abra o app, que o teste já está valendo"; falar(aviso); }
        return aviso;
    }

    void marcar(String nota, boolean dePainel) throws Falha {
        exigirTeste();
        if (dePainel) { // a cortina está por cima: fecha e espera a animação
            if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            else sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
            SystemClock.sleep(900);
        }
        olharTela(true);
        marcarCom(nota, fotografar());
    }

    private void marcarCom(String nota, Foto f) {
        String imagem = null;
        if (f.png != null) {
            String nome = "problema-" + teste.proximaMarca() + ".png";
            try {
                Pasta.gravar(this, teste.pasta, nome, "image/png", f.png);
                imagem = nome;
            } catch (IOException e) { f.motivo = "não consegui gravar: " + Analise.limpo(e.getMessage()); }
        }
        teste.marcar(Analise.limpo(nota), ultimoFoco, imagem, f.motivo, f.arvore, new Date());
        guardarRascunho();
        String t = "Problema " + teste.marcados() + " marcado" + (imagem == null ? ", sem captura: " + f.motivo : ", com captura") + ".";
        notificar(t);
        vibrar();
        falar(t);
    }

    /** Devolve a pasta do relatório. */
    String terminar() throws Falha {
        exigirTeste();
        olharTela(true);
        String pasta = teste.pasta;
        String resumo = teste.telas() + (teste.telas() == 1 ? " tela, " : " telas, ") + teste.achados() + " problemas achados, " + teste.marcados() + " marcados";
        try { Pasta.fechar(this, teste.relatorio(new Date(), "")); }
        catch (IOException e) { throw new Falha("não consegui gravar o relatório: " + Analise.limpo(e.getMessage())); }
        teste = null;
        pendente = null;
        emTeste = "";
        nomeEmTeste = "";
        mudou();
        avisarPronto("Teste terminado: " + resumo + ". Relatório em Download, Argus.");
        return Pasta.caminho(this, pasta);
    }

    private void exigirTeste() throws Falha { if (teste == null) throw new Falha("não há teste em andamento"); }

    // ---------- botão de acessibilidade ----------

    /** Fotografa antes de abrir o menu, para a captura mostrar o app e não o menu. */
    private void apertouBotao() {
        if (teste == null) {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        if (MenuActivity.aberto) return;
        olharTela(true);
        pendente = fotografar();
        try { startActivity(new Intent(this, MenuActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { /* cai no plano B abaixo */ }
        mesa.postDelayed(() -> {
            if (MenuActivity.aberto || pendente == null || teste == null) return;
            Foto f = pendente; // o sistema não deixou o menu abrir: marca direto
            pendente = null;
            marcarCom("", f);
            falar("O menu não abriu, então marquei direto. Para terminar, use a notificação.");
        }, 2500);
    }

    void doMenu(boolean marca, String nota) {
        mesa.post(() -> {
            Foto f = pendente;
            pendente = null;
            if (marca && f != null && teste != null) marcarCom(nota, f);
        });
    }

    /** Pedidos da notificação e das telas do Argus: o resultado é falado. */
    void pedir(Callable<?> c) {
        mesa.post(() -> {
            try { c.call(); }
            catch (Falha e) { falar("Não deu: " + e.getMessage() + "."); }
            catch (Exception e) { falar("Não deu: erro interno do Argus, " + e + "."); }
        });
    }

    // ---------- captura ----------

    private Foto fotografar() {
        Foto f = new Foto();
        AccessibilityWindowInfo[] j = new AccessibilityWindowInfo[1];
        AccessibilityNodeInfo raiz = raizDoTeste(j);
        if (raiz == null) { f.motivo = "o app testado não estava na tela"; return f; }
        f.arvore = Leitor.arvore(raiz);
        List<Rect> senhas = new Leitor(raiz, getResources().getDisplayMetrics().density).senhas;
        if (Build.VERSION.SDK_INT < 30) { f.motivo = "este Android não permite captura por acessibilidade"; return f; }
        Rect area = new Rect();
        if (Build.VERSION.SDK_INT >= 34) j[0].getBoundsInScreen(area); // captura só da janela do app: nada de notificação nem teclado
        else if (!j[0].isActive()) { f.motivo = "havia outra tela por cima do app"; return f; }
        for (int vez = 0; vez < 3 && f.png == null; vez++) {
            if (vez > 0) SystemClock.sleep(700);
            tirar(j[0].getId(), area, senhas, f);
        }
        return f;
    }

    private void tirar(int janela, Rect area, List<Rect> senhas, Foto f) {
        CountDownLatch pronto = new CountDownLatch(1);
        ScreenshotResult[] veio = new ScreenshotResult[1];
        TakeScreenshotCallback cb = new TakeScreenshotCallback() {
            @Override public void onSuccess(ScreenshotResult r) { veio[0] = r; pronto.countDown(); }
            @Override public void onFailure(int erro) {
                f.motivo = erro == 6 ? "o app proíbe captura desta tela" : erro == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT
                    ? "capturas seguidas demais" : "o Android recusou a captura (código " + erro + ")";
                pronto.countDown();
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= 34) takeScreenshotOfWindow(janela, Runnable::run, cb);
            else takeScreenshot(Display.DEFAULT_DISPLAY, Runnable::run, cb);
            if (!pronto.await(5, TimeUnit.SECONDS)) { f.motivo = "a captura demorou demais"; return; }
        } catch (InterruptedException | RuntimeException e) { f.motivo = "a captura falhou: " + e; return; }
        if (veio[0] == null) return;
        try (android.hardware.HardwareBuffer b = veio[0].getHardwareBuffer()) {
            Bitmap h = Bitmap.wrapHardwareBuffer(b, veio[0].getColorSpace());
            if (h == null) { f.motivo = "a captura veio vazia"; return; }
            Bitmap m = h.copy(Bitmap.Config.ARGB_8888, true);
            Canvas tela = new Canvas(m);
            Paint preto = new Paint();
            preto.setColor(Color.BLACK);
            for (Rect r : senhas) { Rect d = new Rect(r); d.offset(-area.left, -area.top); tela.drawRect(d, preto); }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            m.compress(Bitmap.CompressFormat.PNG, 100, o);
            f.png = o.toByteArray();
            f.motivo = "";
            m.recycle();
            h.recycle();
        } catch (RuntimeException e) { f.motivo = "a captura falhou: " + e; }
    }

    // ---------- comandos do PC ----------

    /** A janela ativa; se o Android não disser qual é, a janela de app que está por cima. */
    private AccessibilityNodeInfo raizQualquer() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r != null) return r;
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            r = w.getRoot();
            if (r != null) return r;
        }
        return null;
    }

    private AccessibilityNodeInfo raizAtiva() throws Falha {
        if (Build.VERSION.SDK_INT >= 33) clearCache();
        // Durante a troca de tela o Android fica sem janela ativa por um instante: espera até 3 segundos.
        AccessibilityNodeInfo r = raizQualquer();
        for (int i = 0; i < 15 && r == null; i++) { SystemClock.sleep(200); r = raizQualquer(); }
        if (r == null) throw new Falha("o Android não mostrou a tela atual; ela pode estar apagada ou ainda mudando. Peça de novo");
        String p = r.getPackageName() == null ? "" : r.getPackageName().toString(), nome = "";
        try { nome = nomeDe(p); } catch (PackageManager.NameNotFoundException e) { /* pacote que o Argus não enxerga: vale só o nome do pacote */ }
        if (Restritos.banco(p, nome)) throw new Falha("a tela atual parece ser de banco ou de pagamento, e o Argus não mexe nela");
        if (p.equals(teclado(this))) throw new Falha("a tela atual é do teclado, e o Argus não mexe nela");
        return r;
    }

    String tela() throws Falha {
        numerados = null;
        Leitor l = new Leitor(raizAtiva(), getResources().getDisplayMetrics().density);
        numerados = l.nos;
        StringBuilder s = new StringBuilder("app=").append(l.pacote).append('\n');
        for (int i = 0; i < l.itens.size(); i++) {
            Item it = l.itens.get(i);
            s.append(i + 1).append('\t').append(it.tipo).append('\t').append(it.lido()).append('\t').append(it.clicavel ? "sim" : "nao").append('\n');
        }
        return s.toString();
    }

    void tocar(int numero, boolean segurar) throws Falha {
        raizAtiva(); // recusa banco, pagamento e teclado
        if (numerados == null) throw new Falha("peça a tela antes de tocar");
        if (numero < 1 || numero > numerados.size()) throw new Falha("não existe o elemento " + numero + "; a última tela tem " + numerados.size());
        AccessibilityNodeInfo n = numerados.get(numero - 1);
        if (!n.refresh() || !n.isVisibleToUser()) throw new Falha("o elemento " + numero + " não está mais na tela; peça a tela de novo");
        if (!n.isEnabled()) throw new Falha("o elemento " + numero + " está desativado");
        AccessibilityAction acao = segurar ? AccessibilityAction.ACTION_LONG_CLICK : AccessibilityAction.ACTION_CLICK;
        AccessibilityNodeInfo p = n;
        for (int i = 0; i < 6 && p != null; i++, p = p.getParent())
            if (p.getActionList().contains(acao) && p.performAction(acao.getId())) return;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        gesto(r.exactCenterX(), r.exactCenterY(), segurar ? 900 : 60);
    }

    private void gesto(float x, float y, long duracao) throws Falha {
        Path c = new Path();
        c.moveTo(Math.max(0, x), Math.max(0, y));
        GestureDescription g = new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(c, 0, duracao)).build();
        CountDownLatch pronto = new CountDownLatch(1);
        boolean[] foi = new boolean[1];
        boolean aceito = dispatchGesture(g, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { foi[0] = true; pronto.countDown(); }
            @Override public void onCancelled(GestureDescription d) { pronto.countDown(); }
        }, null);
        try { if (aceito) pronto.await(4, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (!foi[0]) throw new Falha("o elemento não aceitou o toque");
    }

    void escrever(String texto) throws Falha {
        AccessibilityNodeInfo n = raizAtiva().findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (n == null || !n.isEditable()) throw new Falha("nenhum campo de edição está com o foco; toque nele antes");
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto);
        if (!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) throw new Falha("o campo não aceitou o texto");
    }

    void rolar(boolean frente) throws Falha {
        AccessibilityNodeInfo[] melhor = new AccessibilityNodeInfo[1];
        AccessibilityAction acao = frente ? AccessibilityAction.ACTION_SCROLL_FORWARD : AccessibilityAction.ACTION_SCROLL_BACKWARD;
        int[] rolaveis = new int[1];
        maiorRolavel(raizAtiva(), acao, melhor, new long[1], rolaveis, 0);
        if (rolaveis[0] == 0) throw new Falha("nada rola nesta tela");
        if (melhor[0] == null || !melhor[0].performAction(acao.getId())) throw new Falha(frente ? "já está no fim" : "já está no começo");
    }

    private static void maiorRolavel(AccessibilityNodeInfo n, AccessibilityAction acao, AccessibilityNodeInfo[] melhor, long[] area, int[] rolaveis, int nivel) {
        if (n == null || nivel > 80) return;
        if (n.isScrollable() && n.isVisibleToUser()) {
            rolaveis[0]++;
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            long a = (long) r.width() * r.height();
            if (a > area[0] && n.getActionList().contains(acao)) { area[0] = a; melhor[0] = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) maiorRolavel(n.getChild(i), acao, melhor, area, rolaveis, nivel + 1);
    }

    void global(int acao) throws Falha {
        if (!performGlobalAction(acao)) throw new Falha("o Android recusou a ação");
    }

    // ---------- avisos ----------

    static String versao(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return "?"; }
    }

    void falar(String t) {
        AccessibilityManager am = getSystemService(AccessibilityManager.class);
        if (!am.isEnabled()) return;
        AccessibilityEvent e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT);
        e.setPackageName(getPackageName());
        e.setClassName(OlhoService.class.getName());
        e.getText().add(t);
        am.sendAccessibilityEvent(e);
    }

    private void vibrar() {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null) v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
    }

    static boolean podeNotificar(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private PendingIntent acao(String qual, int numero, boolean comTexto) {
        int f = PendingIntent.FLAG_UPDATE_CURRENT | (!comTexto ? PendingIntent.FLAG_IMMUTABLE : Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        return PendingIntent.getBroadcast(this, numero, new Intent(this, AcaoReceiver.class).setAction(qual), f);
    }

    private Notification.Builder base(String titulo, String texto) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CANAL, "Teste em andamento", NotificationManager.IMPORTANCE_LOW));
        return new Notification.Builder(this, CANAL).setSmallIcon(R.drawable.olho_branco).setColor(Color.rgb(14, 124, 134))
            .setContentTitle(titulo).setContentText(texto).setStyle(new Notification.BigTextStyle().bigText(texto)).setOnlyAlertOnce(true);
    }

    private void notificar(String texto) {
        if (teste == null) return;
        Icon i = Icon.createWithResource(this, R.drawable.olho_branco);
        Notification.Action nota = new Notification.Action.Builder(i, "Marcar com nota", acao(AcaoReceiver.NOTA, 2, true))
            .addRemoteInput(new RemoteInput.Builder(AcaoReceiver.NOTA).setLabel("O que aconteceu?").build()).build();
        Notification n = base("Argus testando " + teste.nome, texto).setOngoing(true)
            .addAction(new Notification.Action.Builder(i, "Marcar problema", acao(AcaoReceiver.MARCAR, 1, false)).build())
            .addAction(nota)
            .addAction(new Notification.Action.Builder(i, "Terminar", acao(AcaoReceiver.TERMINAR, 3, false)).build())
            .setDeleteIntent(acao(AcaoReceiver.VOLTAR, 4, false)) // no Android 14 em diante dá para dispensar: volta sozinha
            .build();
        getSystemService(NotificationManager.class).notify(AVISO, n);
    }

    void renotificar() { mesa.post(() -> notificar("Teste em andamento")); }

    private void avisarPronto(String texto) {
        PendingIntent ver = PendingIntent.getActivity(this, 5, new Intent(this, RelatorioActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        getSystemService(NotificationManager.class).notify(AVISO, base("Relatório do Argus pronto", texto).setContentIntent(ver).setAutoCancel(true).build());
        vibrar();
        falar(texto);
    }
}
