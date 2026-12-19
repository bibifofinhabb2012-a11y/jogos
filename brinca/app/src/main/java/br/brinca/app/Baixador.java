package br.brinca.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.File;
import java.util.ArrayDeque;

/** Baixa o áudio em segundo plano (serviço em primeiro plano, para o Android não matar com a tela apagada). */
public class Baixador extends Service {
    static final String CANAL = "baixando";
    static final int ID = 8, ID_FIM = 9;
    private static final ArrayDeque<String[]> fila = new ArrayDeque<>();   // {título, endereço, id do site}
    private static boolean rodando;
    private static volatile boolean cancelar;
    private PowerManager.WakeLock lock;

    /** Cancela o que está baixando e esvazia a fila. */
    static void cancelarTudo() { synchronized (fila) { fila.clear(); } cancelar = true; }

    static void pedir(Context c, String titulo, String url, String site) {
        synchronized (fila) { fila.add(new String[]{titulo, url, site}); }
        Intent i = new Intent(c, Baixador.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "cancelar".equals(i.getAction())) { cancelar = true; return START_NOT_STICKY; }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CANAL, "Downloads", NotificationManager.IMPORTANCE_LOW));
        startForeground(ID, notif("Brinca", "Baixando", -1), Build.VERSION.SDK_INT >= 29 ? android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0);
        synchronized (fila) {
            if (!rodando) { rodando = true; cancelar = false; new Thread(this::trabalhar, "baixador").start(); }
        }
        return START_NOT_STICKY;
    }

    private Notification notif(String titulo, String texto, int pct) {
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pi = PendingIntent.getActivity(this, 1, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent can = PendingIntent.getService(this, 2, new Intent(this, Baixador.class).setAction("cancelar"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(titulo).setContentText(texto).setContentIntent(pi).setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Cancelar", can).build());
        if (pct >= 0) b.setProgress(100, pct, false);
        return b.build();
    }

    private void atualizar(String texto, int pct) {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, notif("Brinca", texto, pct));
    }

    private void trabalhar() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "brinca:baixar");
        lock.acquire(60 * 60 * 1000L);
        try {
            while (true) {
                String[] it;
                synchronized (fila) { it = fila.poll(); if (it == null) { rodando = false; break; } }
                cancelar = false;
                baixarUm(it[0], it[1], it[2]);
            }
        } finally {
            if (lock.isHeld()) lock.release();
            stopForeground(true);
            stopSelf();
        }
    }

    private void baixarUm(String titulo, String url, String siteId) {
        File tmp = new File(getCacheDir(), "baixando.bin"), m4a = new File(getCacheDir(), "baixando.m4a");
        Nav.Cfg site = Nav.porId(siteId);
        try {
            Reg.a("download: " + titulo + " (" + url + ")");
            final int[] marca = {0};
            Hls.Ouvinte o = new Hls.Ouvinte() {
                @Override public void estagio(String t) { atualizar(t, -1); }
                @Override public void progresso(int pct) {
                    atualizar("Baixando " + pct + "%", pct);
                    int q = pct / 25;
                    if (q > marca[0] && pct < 100) { marca[0] = q; MainActivity.avisar("Baixando, " + (q * 25) + " por cento"); }
                }
                @Override public boolean cancelado() { return cancelar; }
            };
            long t0 = System.currentTimeMillis();
            String tipo = Hls.baixar(url, site == null ? "" : site.cookieTexto(), tmp, o, site == null ? null : site.mp4Baixa, site == null ? null : site.mp4Alta);
            long t1 = System.currentTimeMillis();
            atualizar("Extraindo o som", -1);
            Audio.extrair(tmp, m4a);
            Uri u = Audio.salvar(this, m4a, titulo);
            Reg.a("download pronto: " + tipo + ", " + (tmp.length() / 1024) + " KB baixados em " + (t1 - t0) + " ms, som em " + (m4a.length() / 1024) + " KB -> " + u);
            fim("Áudio baixado", Dados.notifNeutra(this) ? "Brinca" : titulo, "Áudio baixado. Está em Baixados e na pasta Música, Brinca.");
        } catch (Exception e) {
            String m = e.getMessage() == null ? e.toString() : e.getMessage();
            Reg.a("download falhou: " + e);
            if (cancelar) { fim("Download cancelado", "Brinca", "Download cancelado."); }
            else fim("Não consegui baixar", "Brinca", "Não consegui baixar. " + m);
        } finally {
            tmp.delete(); m4a.delete();
        }
    }

    private void fim(String titulo, String sub, String fala) {
        MainActivity.avisar(fala);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        b.setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(sub).setContentText(titulo).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(this, 3, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID_FIM, b.build());
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
