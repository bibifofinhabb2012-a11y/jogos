package br.pocodebolso.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

/** Guarda do TalkBack: se ele sair da lista de acessibilidade, espera um pouco e põe de volta. Desligada de fábrica. */
public class GuardaService extends Service {
    private final Handler h = new Handler(Looper.getMainLooper());
    private ContentObserver o;

    static void ligar(Context c, boolean on) {
        Dados.prefs(c).edit().putBoolean("guarda", on).apply();
        Intent i = new Intent(c, GuardaService.class);
        try { if (!on) c.stopService(i); else if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception e) { /* o Android não deixou agora; volta ao reabrir o app */ }
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && "parar".equals(i.getAction())) { Dados.prefs(this).edit().putBoolean("guarda", false).apply(); stopForeground(true); stopSelf(); return START_NOT_STICKY; }
        NotificationManager n = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        n.createNotificationChannel(new NotificationChannel("guarda", "Guarda do TalkBack", NotificationManager.IMPORTANCE_MIN));
        PendingIntent p = PendingIntent.getService(this, 1, new Intent(this, GuardaService.class).setAction("parar"), PendingIntent.FLAG_IMMUTABLE);
        Notification x = new Notification.Builder(this, "guarda").setSmallIcon(R.drawable.bloco).setContentTitle("Guarda do TalkBack ligada").setContentText("Se ele cair, eu religo.")
                .setContentIntent(PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).addAction(new Notification.Action.Builder(null, "Desligar a guarda", p).build()).build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, x, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, x);
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        if (o == null) {
            Poder.lembrarTalkback(this);
            o = new ContentObserver(h) { @Override public void onChange(boolean s) { h.removeCallbacks(conferir); h.postDelayed(conferir, 4000); } };
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor("enabled_accessibility_services"), false, o);
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor("accessibility_enabled"), false, o);
        }
        return START_STICKY;
    }
    private final Runnable conferir = () -> {
        // emprestado = desligado de propósito
        if (Dados.prefs(this).getBoolean("guarda", false) && !Dados.prefs(this).getBoolean("emprestado", false) && !Poder.talkback(this)) {
            String e = Poder.talkback(this, true);
            Dados.historico(this, e.isEmpty() ? "A guarda religou o TalkBack" : "A guarda não conseguiu religar o TalkBack: " + e);
        }
    };
    @Override public void onDestroy() { if (o != null) getContentResolver().unregisterContentObserver(o); h.removeCallbacksAndMessages(null); super.onDestroy(); }
}
