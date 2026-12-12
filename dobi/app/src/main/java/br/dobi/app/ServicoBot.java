package br.dobi.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Mantém o bot do WhatsApp (dobi/bot) rodando com um serviço em primeiro plano, como o Atendente.
 * Roda "node src/index.js" em 127.0.0.1; se cair, liga de novo com espera crescente. A saída vai para
 * files/registro-whatsapp.txt. Liga de novo quando o celular liga, se estava ligado.
 *
 * AVISO: o WhatsApp por Baileys é NÃO OFICIAL e pode derrubar o número. O app avisa antes de parear.
 */
public final class ServicoBot extends Service {
    static final String LIGAR = "br.dobi.app.BOT_LIGAR";
    static final String DESLIGAR = "br.dobi.app.BOT_DESLIGAR";
    private static final int NOTIFICACAO = 7;
    private static final String CANAL = "whatsapp-ligado";

    static volatile boolean ligado = false;

    private volatile Process processo;
    private volatile boolean querLigado = false;
    private Thread laco;
    private PowerManager.WakeLock trava;

    static void ligar(Context c) {
        Node.prefs(c).edit().putBoolean("whatsappLigado", true).apply();
        Intent i = new Intent(c, ServicoBot.class).setAction(LIGAR);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void desligar(Context c) {
        Node.prefs(c).edit().putBoolean("whatsappLigado", false).apply();
        c.startService(new Intent(c, ServicoBot.class).setAction(DESLIGAR));
    }

    static boolean deveFicarLigado(Context c) { return Node.prefs(c).getBoolean("whatsappLigado", false); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String acao = intent == null ? LIGAR : intent.getAction();
        if (DESLIGAR.equals(acao)) {
            Node.prefs(this).edit().putBoolean("whatsappLigado", false).apply();
            parar();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        querLigado = true;
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICACAO, notificacao(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTIFICACAO, notificacao());
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (trava == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            trava = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dobi:whatsapp");
            trava.setReferenceCounted(false);
            trava.acquire();
        }
        if (laco == null || !laco.isAlive()) {
            laco = new Thread(this::rodar, "dobi-whatsapp");
            laco.start();
        }
        return START_STICKY;
    }

    private void rodar() {
        int quedas = 0;
        while (querLigado) {
            long inicio = System.currentTimeMillis();
            try {
                Node.preparar(this);
                processo = Node.comando(this, "src/index.js").start();
                ligado = true;
                escrever("— WhatsApp ligado (Node " + Node.versaoDoNode(this) + ") —");
                try (BufferedReader r = new BufferedReader(new InputStreamReader(processo.getInputStream(), StandardCharsets.UTF_8))) {
                    String linha;
                    while ((linha = r.readLine()) != null) escrever(linha);
                }
                int saida = processo.waitFor();
                processo = null;
                ligado = false;
                if (!querLigado) break;
                escrever("— O programa parou (saída " + saida + ") —");
            } catch (Exception e) {
                processo = null;
                ligado = false;
                if (!querLigado) break;
                escrever("— Erro: " + (e.getMessage() == null ? e.toString() : e.getMessage()) + " —");
            }
            quedas = System.currentTimeMillis() - inicio > 120_000 ? 1 : quedas + 1;
            long espera = Math.min(300_000L, 10_000L * Math.max(1, quedas));
            try { Thread.sleep(espera); } catch (InterruptedException e) { break; }
        }
        ligado = false;
    }

    private void parar() {
        querLigado = false;
        ligado = false;
        Process p = processo;
        if (p != null) {
            p.destroy();
            try { if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly(); } catch (InterruptedException e) { p.destroyForcibly(); }
        }
        if (laco != null) laco.interrupt();
        if (trava != null && trava.isHeld()) trava.release();
        trava = null;
    }

    private Notification notificacao() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel ch = new NotificationChannel(CANAL, "WhatsApp ligado", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Fica na barra enquanto o WhatsApp do Dobi está ligado. Sem ela o Android desliga.");
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent parar = PendingIntent.getService(this, 1,
                new Intent(this, ServicoBot.class).setAction(DESLIGAR),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Dobi — WhatsApp")
                .setContentText("Recebendo mensagens do WhatsApp")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(abrir)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null, "Desligar o WhatsApp", parar).build());
        return b.build();
    }

    private synchronized void escrever(String linha) {
        File f = Node.registro(this);
        try {
            if (f.length() > 1_000_000) {
                byte[] tudo = java.nio.file.Files.readAllBytes(f.toPath());
                try (OutputStream o = new FileOutputStream(f)) { o.write(tudo, tudo.length / 2, tudo.length - tudo.length / 2); }
            }
            try (OutputStream o = new FileOutputStream(f, true)) { o.write((linha + "\n").getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception e) { /* sem espaço: segue */ }
    }

    @Override public void onDestroy() { if (querLigado) parar(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }

    /** Celular ligou ou o app foi atualizado: liga de novo, se estava ligado. */
    public static class Ligou extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
            if (!deveFicarLigado(c)) return;
            try { ligar(c); } catch (Exception e) { /* liga quando abrir o app */ }
        }
    }
}
