package br.cenafalada.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * 3.6: mantém o app vivo durante a exportação. Sem isto, apagar a tela ou trocar de app no meio de uma exportação
 * longa deixava o Android livre para encerrar o processo, e o vídeo se perdia. Aviso fixo na barra com o andamento
 * e processador acordado. No Android 15 o tipo é "processamento de mídia"; antes, "sincronização de dados".
 */
public class ServicoExportar extends Service {
    private PowerManager.WakeLock cpu;

    /** Exportando tem prioridade: o download do YouTube não troca o aviso nem desliga o serviço no meio de uma exportação. */
    private static volatile boolean exportando = false, baixandoYt = false;

    static void ligar(Context c) { exportando = true; mandar(c, -1, false); }

    static void progresso(Context c, int pct) { exportando = true; mandar(c, pct, false); }

    /** 4.0: download do YouTube com a tela apagada. */
    static void baixando(Context c, int pct) { baixandoYt = true; if (!exportando) mandar(c, pct, true); }

    static void fimBaixar(Context c) { baixandoYt = false; if (!exportando) parar(c); }

    private static void mandar(Context c, int pct, boolean baixar) {
        try {
            Intent i = new Intent(c, ServicoExportar.class).putExtra("pct", pct).putExtra("baixar", baixar);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) { /* sem o aviso a exportação segue, só sem proteção */ }
    }

    static void desligar(Context c) { exportando = false; if (baixandoYt) { mandar(c, -1, true); return; } parar(c); }

    private static void parar(Context c) { try { c.stopService(new Intent(c, ServicoExportar.class)); } catch (Exception e) { /* já parou */ } }

    @Override
    @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent, int flags, int startId) {
        int pct = intent == null ? -1 : intent.getIntExtra("pct", -1);
        boolean baixar = intent != null && intent.getBooleanExtra("baixar", false);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null)
            nm.createNotificationChannel(new NotificationChannel("exportar", "Exportação", NotificationManager.IMPORTANCE_LOW));
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "exportar") : new Notification.Builder(this);
        b.setSmallIcon(baixar ? android.R.drawable.stat_sys_download : android.R.drawable.stat_sys_upload)
                .setContentTitle(baixar ? "Linear Video: baixando do YouTube" : "Linear Video: exportando")
                .setContentText(pct >= 0 ? pct + " por cento. Pode apagar a tela." : "Pode apagar a tela; eu continuo.")
                .setContentIntent(abrir).setOngoing(true).setOnlyAlertOnce(true)
                .setProgress(100, Math.max(0, pct), pct < 0);
        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 35) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING);
            else if (Build.VERSION.SDK_INT >= 29) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(8, n);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (cpu == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            cpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cena:exportar");
            cpu.acquire(3 * 60 * 60 * 1000L);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (cpu != null && cpu.isHeld()) cpu.release();
        cpu = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
