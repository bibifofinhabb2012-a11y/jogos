package br.lancador.app;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ouve as notificações (1.3), com a permissão Acesso a notificações que a pessoa dá uma vez. Serve para:
 *  - o número em cada ícone e no que o leitor de tela fala ("WhatsApp, 3 mensagens novas");
 *  - a lista O que chegou, onde dá para ler, abrir, responder e dispensar.
 * Nada sai do celular: as notificações só são lidas aqui.
 */
public class Avisos extends NotificationListenerService {
    static Avisos ativo;
    /** Chamado (na linha principal) quando as notificações mudam. */
    static Runnable aoMudar;
    /** A lista O que chegou, aberta (também chamada quando muda). */
    static Runnable aoMudarLista;
    private static final Map<String, Integer> contagem = new HashMap<>();
    private static final Handler H = new Handler(Looper.getMainLooper());

    static boolean permitido(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(new ComponentName(c, Avisos.class).flattenToString());
    }

    /** Quantas notificações novas o app tem (pelo pacote). */
    static int quantas(String pacote) {
        synchronized (contagem) { Integer n = contagem.get(pacote); return n == null ? 0 : n; }
    }

    static int total() {
        synchronized (contagem) { int t = 0; for (int n : contagem.values()) t += n; return t; }
    }

    @Override public void onListenerConnected() { ativo = this; recontar(); try { if (Ausente.ligado(this)) Ausente.mostrarStatus(getApplicationContext()); } catch (Throwable e) { /* nada */ } }
    @Override public void onListenerDisconnected() { if (ativo == this) ativo = null; synchronized (contagem) { contagem.clear(); } avisar(); }
    @Override public void onNotificationPosted(StatusBarNotification s) {
        recontar();
        try { if (android.app.Notification.CATEGORY_CALL.equals(s.getNotification().category)) Situacoes.aoMudar(this); } catch (Throwable e) { /* nada */ }
        if (aoMudarLista != null) avisar();
        // 1.5: áudios do WhatsApp, anúncios (fone, pessoas importantes, golpe) e rotinas com gatilho de notificação
        try { Transcricoes.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
        // 1.7: o Atendimento dos clientes vem primeiro; quando ele cuida, o anúncio e o "quer responder?" ficam quietos
        // 2.30: assunto de dinheiro, endereço ou senha: nenhuma resposta automática (Recursos da Ágata)
        boolean cuidado = false;
        try { cuidado = Recursos.naoResponderSozinha(this, s); } catch (Throwable e) { /* nada */ }
        boolean atendendo = false;
        if (!cuidado) try { atendendo = Atendimento.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
        // 2.23: a assistente atende os clientes pelo Atendente (modo "agata"/"recado"); quando cuida, os outros ficam quietos
        boolean secretaria = false;
        if (!atendendo && !cuidado) try { secretaria = Secretaria.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
        if (!atendendo && !secretaria) try { Anuncios.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
        try { Gatilhos.notificacao(this, s); } catch (Throwable e) { /* nada */ }
        // 2.19: o Modo ausente responde sozinho; quando cuida, não pergunta "quer responder?"
        boolean ausente = false;
        if (!atendendo && !secretaria && !cuidado) try { ausente = Ausente.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
        if (!atendendo && !secretaria && !ausente) try { Perguntador.aoNotificar(this, s); } catch (Throwable e) { /* nada */ }
    }
    @Override public void onNotificationRemoved(StatusBarNotification s) {
        recontar();
        if (aoMudarLista != null) avisar();
        try { Situacoes.aoMudar(this); } catch (Throwable e) { /* nada */ }
    }
    @Override public void onInterruptionFilterChanged(int filtro) {
        try { Situacoes.naoPerturbe(this, filtro != android.app.NotificationManager.INTERRUPTION_FILTER_ALL && filtro != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN); } catch (Throwable e) { /* nada */ }
    }

    /** As notificações que contam: as que a pessoa pode dispensar, sem o resumo de grupo (o WhatsApp manda um a mais). */
    static boolean conta(StatusBarNotification s) {
        Notification n = s.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        if (!s.isClearable()) return false;
        return !s.getPackageName().equals("android") && !s.getPackageName().equals("com.android.systemui");
    }

    /** Mensagens numa notificação (conversas mostram várias numa só). */
    static int mensagens(StatusBarNotification s) {
        Notification n = s.getNotification();
        Parcelable[] ms = n.extras == null ? null : n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms != null && ms.length > 0) return ms.length;
        return n.number > 0 ? n.number : 1;
    }

    private void recontar() {
        Map<String, Integer> novo = new HashMap<>();
        try {
            StatusBarNotification[] ss = getActiveNotifications();
            if (ss != null) for (StatusBarNotification s : ss) {
                if (!conta(s)) continue;
                Integer v = novo.get(s.getPackageName());
                novo.put(s.getPackageName(), (v == null ? 0 : v) + mensagens(s));
            }
        } catch (Exception e) { return; }
        boolean mudou;
        synchronized (contagem) { mudou = !novo.equals(contagem); contagem.clear(); contagem.putAll(novo); }
        if (mudou) avisar();
    }

    private static void avisar() {
        H.removeCallbacks(chamar);
        H.postDelayed(chamar, 250);
    }
    private static final Runnable chamar = () -> { if (aoMudar != null) aoMudar.run(); if (aoMudarLista != null) aoMudarLista.run(); };

    /** As notificações de agora, da mais nova para a mais velha (vazia sem a permissão). */
    static List<StatusBarNotification> lista() {
        List<StatusBarNotification> r = new ArrayList<>();
        Avisos a = ativo;
        if (a == null) return r;
        try {
            StatusBarNotification[] ss = a.getActiveNotifications();
            if (ss != null) for (StatusBarNotification s : ss) {
                if ((s.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                if (s.getPackageName().equals("android") || s.getPackageName().equals("com.android.systemui")) continue;
                r.add(s);
            }
        } catch (Exception e) { /* nada */ }
        Collections.sort(r, (x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
        return r;
    }

    static void dispensar(String chave) { Avisos a = ativo; if (a != null) try { a.cancelNotification(chave); } catch (Exception e) { /* nada */ } }
    static void dispensarTodas() { Avisos a = ativo; if (a != null) try { a.cancelAllNotifications(); } catch (Exception e) { /* nada */ } }
}
