package br.tarotacessivel.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Aviso fixo "Chamada com o consulente em andamento" (versão 1.16). É o jeito que o Android tem de saber que o app
 * está em uso mesmo com a tela apagada: sem ele, o HyperOS e outros sistemas que economizam bateria podem fechar
 * o app e cortar a chamada. Liga quando a chamada começa e desliga quando ela acaba; não faz mais nada.
 */
public class ChamadaServico extends Service {
    private static final String CANAL = "chamada";

    static void ligar(Context c) {
        try {
            Intent i = new Intent(c, ChamadaServico.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) { /* sem o aviso, a chamada segue enquanto o app estiver aberto */ }
    }

    static void desligar(Context c) {
        try { c.stopService(new Intent(c, ChamadaServico.class)); } catch (Exception e) { }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null) {
                NotificationChannel ch = new NotificationChannel(CANAL, "Chamada com o consulente", NotificationManager.IMPORTANCE_LOW);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
            Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
            Notification n = b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentTitle("Ânima: chamada com o consulente")
                    .setContentText("Em andamento. Toque para voltar ao app.")
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build();
            if (Build.VERSION.SDK_INT >= 30) {
                int tipos = 0;
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) tipos |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) tipos |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                if (tipos == 0) { stopSelf(); return START_NOT_STICKY; }
                startForeground(1, n, tipos);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent i) { stopSelf(); }
}
