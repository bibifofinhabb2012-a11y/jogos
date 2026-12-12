package br.dobi.app;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Mantém a conexão com o mensageiro viva com a tela apagada (serviço em primeiro plano).
 * Fase 1: quando o núcleo real do Telegram estiver recebendo mensagens em segundo plano,
 * é este serviço que o segura. Por ora, só mantém o núcleo instanciado e a notificação fixa
 * exigida pelo Android.
 */
public final class ServicoConexao extends Service {

    public static void ligar(Context c) {
        Intent i = new Intent(c, ServicoConexao.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    public static void desligar(Context c) {
        c.stopService(new Intent(c, ServicoConexao.class));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Agata.prepararCanal(this);
        Notification n = (Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, Agata.CANAL)
                : new Notification.Builder(this))
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Dobi")
                .setContentText("Recebendo mensagens")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        Mensageiros.manterVivo(this);
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
