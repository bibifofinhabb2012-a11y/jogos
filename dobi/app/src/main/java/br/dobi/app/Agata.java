package br.dobi.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Ligação com a Ágata (a assistente do Lançador). Por ser da nossa leva de apps, o Dobi:
 *  - avisa cada mensagem nova por notificação, para a Ágata ler e oferecer "quer responder?"
 *    (o Lançador já anuncia e transcreve notificações; a nota de voz vira texto por lá);
 *  - deixa pronto o gancho para, na fase 1, a Ágata resumir a conversa e redigir a resposta.
 *
 * O caminho mais fundo (a Ágata mandar a resposta por aqui, como faz com o Atendente em /api/lancador)
 * fica para quando o núcleo real do Telegram estiver enviando mensagens. Ver dobi/ANOTACOES.md.
 */
final class Agata {
    private Agata() {}

    static final String CANAL = "mensagens";

    static void prepararCanal(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CANAL) == null) {
                NotificationChannel canal = new NotificationChannel(
                        CANAL, "Mensagens", NotificationManager.IMPORTANCE_HIGH);
                canal.setDescription("Avisos de mensagem nova, para a Ágata ler.");
                nm.createNotificationChannel(canal);
            }
        }
    }

    /** Avisa a chegada de uma mensagem. A Ágata (Lançador) lê a notificação e pode oferecer responder. */
    @SuppressWarnings("deprecation")
    static void avisarMensagem(Context c, Conversa conversa, Mensagem m) {
        prepararCanal(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;

        Intent abrir = new Intent(c, MainActivity.class)
                .putExtra("conversa", conversa.id)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(c, (int) conversa.id, abrir, flags);

        android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(c, CANAL)
                : new android.app.Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.sym_action_email)
                .setContentTitle(conversa.nome)
                .setContentText(m.texto)
                .setAutoCancel(true)
                .setContentIntent(pi);
        nm.notify((int) conversa.id, b.build());
    }
}
