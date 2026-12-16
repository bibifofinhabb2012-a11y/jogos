package br.atendente.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Detecta sozinho, sem o Lançador, quando você está numa chamada do WhatsApp e quando liga o Não perturbe, e avisa o
 * programa (situacoes.js) por /api/app/gatilho, com o código que o Servico sorteia a cada vez que liga o programa.
 * Precisa do acesso às notificações (a pessoa liga uma vez em Permissões). Só lê a categoria e o pacote da
 * notificação de chamada: não lê o texto de nenhuma mensagem.
 */
public class Detector extends NotificationListenerService {
    private static final String[] ZAP = {"com.whatsapp", "com.whatsapp.w4b"};
    private static volatile boolean chamadaAvisada, vigiando, npAvisado;

    static boolean permitido(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(new ComponentName(c, Detector.class).flattenToString());
    }

    @Override public void onNotificationPosted(StatusBarNotification s) { if (ehChamada(s)) vigiar(); }
    @Override public void onNotificationRemoved(StatusBarNotification s) { if (ehChamada(s)) vigiar(); }

    @Override public void onListenerConnected() {
        try { onInterruptionFilterChanged(getCurrentInterruptionFilter()); } catch (Throwable e) { /* nada */ }
    }

    @Override public void onInterruptionFilterChanged(int filtro) {
        final boolean ligado = filtro != NotificationManager.INTERRUPTION_FILTER_ALL && filtro != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
        if (npAvisado == ligado) return;
        new Thread(() -> { if (avisar("nao_perturbe", ligado)) npAvisado = ligado; }, "detector-np").start();
    }

    private static boolean ehChamada(StatusBarNotification s) {
        String p = s.getPackageName();
        return (ZAP[0].equals(p) || ZAP[1].equals(p)) && Notification.CATEGORY_CALL.equals(s.getNotification().category);
    }

    private boolean chamadaAgora() {
        boolean nota = false;
        try {
            StatusBarNotification[] ss = getActiveNotifications();
            if (ss != null) for (StatusBarNotification s : ss) if (ehChamada(s)) { nota = true; break; }
        } catch (Throwable e) { return false; }
        if (!nota) return false;
        int m = ((AudioManager) getSystemService(AUDIO_SERVICE)).getMode();
        return m == AudioManager.MODE_IN_COMMUNICATION || m == AudioManager.MODE_IN_CALL;
    }

    /** Confere de tempos em tempos enquanto a chamada dura; reafirma a cada 30 s (o programa vence a chamada em 90 s). */
    private void vigiar() {
        if (Servico.tokenApp == null || vigiando) return;
        vigiando = true;
        new Thread(() -> {
            try {
                try { Thread.sleep(1500); } catch (InterruptedException e) { return; } // o modo do áudio muda um instante depois
                long ultimo = 0;
                int vazias = 0;
                while (true) {
                    boolean agora = chamadaAgora();
                    long t = System.currentTimeMillis();
                    if (agora) {
                        vazias = 0;
                        if (!chamadaAvisada || t - ultimo >= 30_000) { if (avisar("chamada", true)) { chamadaAvisada = true; ultimo = t; } }
                    } else if (chamadaAvisada) {
                        if (++vazias >= 2) { avisar("chamada", false); chamadaAvisada = false; return; }
                    } else return;
                    try { Thread.sleep(agora ? 5_000 : 3_000); } catch (InterruptedException e) { return; }
                }
            } finally { vigiando = false; }
        }, "detector-chamada").start();
    }

    private static boolean avisar(String tipo, boolean ativa) {
        String token = Servico.tokenApp;
        if (token == null) return false;
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(Node.ENDERECO + "/api/app/gatilho").openConnection();
            h.setConnectTimeout(2000);
            h.setReadTimeout(4000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Authorization", "Bearer " + token);
            h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = h.getOutputStream()) { o.write(new JSONObject().put("tipo", tipo).put("ativa", ativa).toString().getBytes(StandardCharsets.UTF_8)); }
            return h.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        } finally {
            if (h != null) h.disconnect();
        }
    }
}
