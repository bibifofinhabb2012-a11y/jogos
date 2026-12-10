package br.lancador.app;

import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.format.DateUtils;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * O que chegou (1.3): as notificações em lista, da mais nova para a mais velha, com o app, quem mandou e o texto.
 * Tocar abre; as ações do TalkBack: responder (quando o app deixa, como o WhatsApp), as ações do próprio app
 * (Marcar como lida...), ler tudo, copiar e dispensar.
 */
public class ChegouActivity extends TelaBase {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("O que chegou");
        botaoBarra("Fechar", this::finish);
        botaoBarra("Atualizar", () -> { desenhar(); falar(titulo.getContentDescription().toString()); });
        botaoBarra("Dispensar todas", () -> confirmar("Dispensar todas as notificações?", "As que o app deixa dispensar somem da lista e da barra.", "Dispensar todas", () -> {
            Avisos.dispensarTodas(); falar("Dispensadas."); h.postDelayed(this::desenhar, 500);
        }));
        h.postDelayed(this::focarTitulo, 200);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx < 0) { voltarDeslizando(-1); return true; } return false; }

    // 1.4: resumo da IA no alto (sozinho, se ligado em Configurações; ou pelo pedido "resumir")
    private String resumo = null;
    private boolean resumindo = false;

    private void resumir() {
        if (resumindo) return;
        if (!IA.temTexto(this)) { falar("Falta a chave da IA: Configurações, IA e assistente, Serviços e chaves."); return; }
        resumindo = true;
        resumo = "A IA está resumindo…";
        desenhar();
        List<StatusBarNotification> l = filtradas();
        rodarFora(() -> {
            String r;
            try { r = ModoIA.resumir(this, l); } catch (Exception e) { r = "Não deu para resumir: " + e.getMessage(); }
            String fr = r;
            h.post(() -> { resumindo = false; resumo = fr; desenhar(); if (vistaResumo != null) focar(vistaResumo); });
        });
    }
    private android.view.View vistaResumo;

    private List<StatusBarNotification> filtradas() {
        List<StatusBarNotification> l = Avisos.lista();
        String so = getIntent().getStringExtra("pacote");
        if (so != null && !so.isEmpty()) l.removeIf(x -> !x.getPackageName().equals(so));
        return l;
    }

    @Override protected void onResume() {
        super.onResume();
        Avisos.aoMudarLista = mudou;
        Transcricoes.aoChegar = () -> falar("Chegou a transcrição de um áudio. Para ver, toque em Atualizar.");
        desenhar();
        // 2.2: o resumo geral saiu daqui (ação Resumo do que chegou, widget e tela Agora); aqui fica só o de um app, quando pedido
        if (resumo == null && Avisos.permitido(this) && getIntent().getBooleanExtra("resumir", false) && !filtradas().isEmpty()) resumir();
    }

    @Override protected void onPause() { super.onPause(); if (Avisos.aoMudarLista == mudou) Avisos.aoMudarLista = null; Transcricoes.aoChegar = null; }

    private int vistas = -1;
    /** Chegou ou saiu notificação com a lista aberta: avisa, sem redesenhar (o foco do leitor de tela não pula). */
    private final Runnable mudou = () -> {
        String so = getIntent().getStringExtra("pacote");
        int n = 0;
        for (StatusBarNotification x : Avisos.lista()) if (so == null || so.isEmpty() || x.getPackageName().equals(so)) n++;
        if (vistas >= 0 && n > vistas) falar("Chegou notificação nova. Para ver, toque em Atualizar, embaixo.");
    };

    private void desenhar() {
        limpar();
        if (!Avisos.permitido(this)) {
            texto("Para ver o que chegou e o número de mensagens em cada ícone, o Lançador precisa do Acesso a notificações. Nada sai do celular.");
            if (Privilegio.pronto()) linha("Liberar pelo Shizuku (mais fácil: libera a configuração restrita e dá o acesso de uma vez)", null, () -> liberarPeloShizuku(this, ok -> h.post(() -> {
                falar(ok ? "Pronto: acesso a notificações dado." : "O Shizuku não conseguiu. Use os passos abaixo.");
                h.postDelayed(this::desenhar, 1200);
            })), null);
            linha("Dar o acesso a notificações", null, () -> {
                falar("Ligue o Lançador Acessível na lista e volte.");
                try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { falar("Não achei a tela de ajuste."); }
            }, null);
            if (Build.VERSION.SDK_INT >= 33) {
                linha("Abrir as informações do app (para Permitir configurações restritas)", null, () -> {
                    try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { falar("Não achei a tela do app."); }
                }, null);
            }
            titulo.setContentDescription("O que chegou, sem permissão");
            return;
        }
        List<StatusBarNotification> l = Avisos.lista();
        String so = getIntent().getStringExtra("pacote");
        if (so != null && !so.isEmpty()) { l.removeIf(x -> !x.getPackageName().equals(so)); fixarTitulo("O que chegou: " + nomeDoApp(so)); }
        vistas = l.size();
        titulo.setContentDescription(titulo.getText() + ", " + (l.isEmpty() ? "nada" : l.size() == 1 ? "1 notificação" : l.size() + " notificações"));
        if (l.isEmpty()) { texto("Nenhuma notificação agora."); return; }
        vistaResumo = null;
        // 1.5: áudios do WhatsApp transcritos nas últimas 24 horas
        List<org.json.JSONObject> tr = new ArrayList<>();
        for (org.json.JSONObject o : Transcricoes.lista(this)) if (System.currentTimeMillis() - o.optLong("quando") < 86400000L && tr.size() < 5) tr.add(o);
        if (!tr.isEmpty()) {
            cabecalho("Áudios transcritos");
            for (org.json.JSONObject o : tr) {
                String quando = DateUtils.getRelativeTimeSpanString(o.optLong("quando"), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
                String t = "Áudio" + (o.optString("quem").isEmpty() ? "" : " de " + o.optString("quem")) + ", " + quando + ": " + o.optString("texto");
                List<Object[]> as = new ArrayList<>();
                as.add(acao("Copiar o texto", () -> { ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE); if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Áudio", o.optString("texto"))); falar("Copiado."); }));
                as.add(acao("Todos os áudios transcritos", () -> startActivity(new Intent(this, AudiosActivity.class))));
                linha(t, null, () -> Respostas.mostrarTexto(this, "Áudio" + (o.optString("quem").isEmpty() ? "" : " de " + o.optString("quem")), o.optString("texto"), null), as);
            }
            cabecalho("Notificações");
        }
        if (resumo != null) { cabecalho("Resumo da IA"); vistaResumo = texto(resumo); cabecalho("Todas"); }
        else if (IA.temTexto(this)) linha("Resumo do que chegou", null, () -> Resumo.mostrar(this, null), null);
        for (StatusBarNotification s : l) {
            String app = nomeDoApp(s.getPackageName());
            String[] tt = textos(s);
            String quando = DateUtils.getRelativeTimeSpanString(s.getPostTime(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            String mostrado = app + (tt[0].isEmpty() ? "" : ": " + tt[0]) + (tt[1].isEmpty() ? "" : "\n" + tt[1]);
            String falado = app + (tt[0].isEmpty() ? "" : ", " + tt[0]) + (tt[1].isEmpty() ? "" : ". " + tt[1]) + ". " + quando
                    + (s.isOngoing() ? ", fixa" : "");
            List<Object[]> as = new ArrayList<>();
            Notification n = s.getNotification();
            if (n.contentIntent != null) as.add(acao("Abrir", () -> abrir(s)));
            if (n.actions != null) for (Notification.Action ac : n.actions) {
                if (ac == null || ac.title == null) continue;
                RemoteInput[] ri = ac.getRemoteInputs();
                if (ri != null && ri.length > 0) as.add(acao("Responder: " + ac.title, () -> responder(s, ac, ri)));
                else as.add(acao(ac.title.toString(), () -> enviar(ac.actionIntent, null, ac.title.toString())));
            }
            String tudo = app + "\n" + tt[0] + "\n\n" + tt[2];
            as.add(acao("Ler tudo", () -> new AlertDialog.Builder(this).setTitle(app).setMessage(tt[0] + "\n\n" + tt[2] + "\n\n" + quando).setPositiveButton("Fechar", null).show()));
            as.add(acao("Copiar o texto", () -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Notificação", tudo));
                falar("Copiado.");
            }));
            if (s.isClearable()) as.add(acao("Dispensar", () -> { Avisos.dispensar(s.getKey()); falar("Dispensada."); h.postDelayed(this::desenhar, 400); }));
            linha(mostrado, falado, () -> { if (n.contentIntent != null) abrir(s); else menu(app, as); }, as);
        }
    }

    /** Pelo Shizuku: libera a configuração restrita (Android 13+) e dá o Acesso a notificações ao Lançador. */
    static void liberarPeloShizuku(android.content.Context c, Privilegio.AoPermitir ao) {
        new Thread(() -> {
            String p = c.getPackageName();
            Privilegio.rodar("appops set " + p + " ACCESS_RESTRICTED_SETTINGS allow");
            Privilegio.Saida s = Privilegio.rodar("cmd notification allow_listener " + p + "/" + Avisos.class.getName());
            ao.resposta(s.ok() || Avisos.permitido(c));
        }).start();
    }

    private String nomeDoApp(String p) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p, 0)).toString(); }
        catch (Exception e) { return p; }
    }

    /** {título, texto curto, texto completo}. Em conversas, junta as últimas mensagens com quem mandou. */
    static String[] textos(StatusBarNotification s) {
        Bundle e = s.getNotification().extras;
        if (e == null) return new String[]{"", "", ""};
        CharSequence t = e.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence x = e.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence big = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
        Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        StringBuilder conv = new StringBuilder();
        if (ms != null) for (Parcelable p : ms) {
            if (!(p instanceof Bundle)) continue;
            Bundle m = (Bundle) p;
            CharSequence quem = m.getCharSequence("sender");
            CharSequence txt = m.getCharSequence("text");
            if (txt == null) continue;
            conv.append(conv.length() > 0 ? "\n" : "").append(quem != null ? quem + ": " : "").append(txt);
        }
        CharSequence[] linhas = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (conv.length() == 0 && linhas != null) for (CharSequence l : linhas) conv.append(conv.length() > 0 ? "\n" : "").append(l);
        String curto = x != null ? x.toString() : "";
        String completo = conv.length() > 0 ? conv.toString() : big != null ? big.toString() : curto;
        return new String[]{t != null ? t.toString() : "", curto, completo};
    }

    private Bundle opcoes() {
        if (Build.VERSION.SDK_INT >= 34) {
            ActivityOptions o = ActivityOptions.makeBasic();
            o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
            return o.toBundle();
        }
        return null;
    }

    private void abrir(StatusBarNotification s) {
        Notification n = s.getNotification();
        if (n.contentIntent == null) return;
        if (enviar(n.contentIntent, null, null) && (n.flags & Notification.FLAG_AUTO_CANCEL) != 0) Avisos.dispensar(s.getKey());
    }

    private boolean enviar(PendingIntent pi, Intent dados, String feito) {
        if (pi == null) return false;
        try {
            pi.send(this, 0, dados, null, null, null, opcoes());
            if (feito != null) falar(feito + ".");
            h.postDelayed(this::desenhar, 700);
            return true;
        } catch (Exception e) { falar("O app não aceitou."); return false; }
    }

    private void responder(StatusBarNotification s, Notification.Action ac, RemoteInput[] ri) {
        if (!ModoIA.ligado(this, ModoIA.RESPOSTAS)) { escrever(s, ac, ri, ""); return; }
        String[] tt = textos(s);
        falar("Pensando em respostas…");
        rodarFora(() -> {
            List<String> r;
            try { r = ModoIA.sugerirRespostas(this, tt[0].isEmpty() ? nomeDoApp(s.getPackageName()) : tt[0], tt[2].isEmpty() ? tt[1] : tt[2]); }
            catch (Exception e) { r = new ArrayList<>(); }
            List<String> fr = r;
            h.post(() -> {
                if (fr.isEmpty()) { escrever(s, ac, ri, ""); return; }
                List<Object[]> op = new ArrayList<>();
                for (String x : fr) op.add(acao("Mandar: " + x, () -> mandar(ac, ri, x)));
                for (String x : fr) op.add(acao("Mudar antes de mandar: " + x, () -> escrever(s, ac, ri, x)));
                op.add(acao("Escrever outra", () -> escrever(s, ac, ri, "")));
                menu("Respostas sugeridas", op);
            });
        });
    }

    private void mandar(Notification.Action ac, RemoteInput[] ri, String t) {
        Intent i = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        Bundle r = new Bundle();
        for (RemoteInput q : ri) r.putCharSequence(q.getResultKey(), t);
        RemoteInput.addResultsToIntent(ri, i, r);
        enviar(ac.actionIntent, i, "Resposta mandada");
    }

    private void escrever(StatusBarNotification s, Notification.Action ac, RemoteInput[] ri, String inicial) {
        EditText e = new EditText(this);
        e.setHint("Sua resposta");
        e.setContentDescription("Sua resposta");
        e.setText(inicial);
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(e);
        String[] tt = textos(s);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Responder " + (tt[0].isEmpty() ? nomeDoApp(s.getPackageName()) : tt[0])).setView(f)
                .setPositiveButton("Mandar", (x, k) -> {
                    String t = e.getText().toString().trim();
                    if (t.isEmpty()) return;
                    mandar(ac, ri, t);
                }).setNegativeButton("Cancelar", null).create();
        d.setOnShowListener(x -> e.requestFocus());
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }
}
