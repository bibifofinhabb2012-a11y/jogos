package br.mago.atendimento;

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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Mantém o Mago ligado: um serviço com notificação fixa ("Mago atendendo") que roda o node src/index.js.
 * Se o programa parar sozinho, liga de novo em 10 segundos (e vai esperando mais se cair muitas vezes seguidas).
 * Liga sozinho quando o celular liga e depois de uma atualização do app, se estava ligado.
 * A saída do programa vai para files/registro.txt (o botão Registro mostra o fim dele).
 */
public class Servico extends Service {
    static final String LIGAR = "br.mago.atendimento.LIGAR";
    static final String DESLIGAR = "br.mago.atendimento.DESLIGAR";
    private static final int NOTIFICACAO = 1;

    /** Estado para a tela: desligado, preparando, ligando, ligado, caiu. */
    static volatile String estado = "desligado";
    static volatile String detalhe = "";
    static volatile Runnable aoMudar;

    private volatile Process processo;
    private volatile boolean querLigado = false;
    private Thread laco;
    private PowerManager.WakeLock trava;
    private final Handler principal = new Handler(Looper.getMainLooper());

    static void ligar(Context c) {
        Node.prefs(c).edit().putBoolean("ligado", true).apply();
        Intent i = new Intent(c, Servico.class).setAction(LIGAR);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void desligar(Context c) {
        Node.prefs(c).edit().putBoolean("ligado", false).apply();
        c.startService(new Intent(c, Servico.class).setAction(DESLIGAR));
    }

    static boolean deveFicarLigado(Context c) { return Node.prefs(c).getBoolean("ligado", false); }

    private void mudar(String e, String d) {
        estado = e;
        detalhe = d == null ? "" : d;
        Runnable r = aoMudar;
        if (r != null) principal.post(r);
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && querLigado) nm.notify(NOTIFICACAO, notificacao());
        } catch (Exception x) { /* sem permissão de notificação */ }
    }

    static String frase() {
        switch (estado) {
            case "preparando": return "Preparando o programa do Mago (só na primeira vez e depois de atualizar).";
            case "ligando": return "Ligando o Mago.";
            case "ligado": return "Mago ligado e atendendo.";
            case "caiu": return "O Mago parou. Ligando de novo. " + detalhe;
            default: return "Mago desligado.";
        }
    }

    private Notification notificacao() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel("mago") == null) {
            NotificationChannel ch = new NotificationChannel("mago", "Mago atendendo", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Fica na barra enquanto o Mago está ligado. Sem ela o Android desliga o Mago.");
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent parar = PendingIntent.getService(this, 1, new Intent(this, Servico.class).setAction(DESLIGAR),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "mago") : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Atendimento do Mago")
                .setContentText(frase())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(abrir)
                .addAction(new Notification.Action.Builder(null, "Desligar o Mago", parar).build());
        return b.build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String acao = intent == null ? LIGAR : intent.getAction(); // intent nulo: o Android religou o serviço
        if (DESLIGAR.equals(acao)) {
            Node.prefs(this).edit().putBoolean("ligado", false).apply();
            parar();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        querLigado = true;
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICACAO, notificacao(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTIFICACAO, notificacao());
        } catch (Exception e) {
            // o Android não deixou ligar agora (por exemplo, sem a tela aberta): tenta de novo quando a pessoa abrir o app
            mudar("desligado", "O Android não deixou ligar em segundo plano agora. Abra o app.");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (trava == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            trava = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mago:atendendo");
            trava.setReferenceCounted(false);
            trava.acquire();
        }
        if (laco == null || !laco.isAlive()) {
            laco = new Thread(this::rodar, "mago");
            laco.start();
        }
        return START_STICKY;
    }

    private void rodar() {
        int quedasSeguidas = 0;
        while (querLigado) {
            long inicio = System.currentTimeMillis();
            try {
                mudar("preparando", "");
                Node.preparar(this);
                mudar("ligando", "");
                ProcessBuilder pb = Node.comando(this, "src/index.js");
                pb.environment().put("LOG", "info");
                processo = pb.start();
                escrever("— Mago ligado em " + agora() + " (Node " + Node.versaoDoNode(this) + ") —");
                try (BufferedReader r = new BufferedReader(new InputStreamReader(processo.getInputStream(), StandardCharsets.UTF_8))) {
                    String linha;
                    boolean avisou = false;
                    while ((linha = r.readLine()) != null) {
                        escrever(linha);
                        if (!avisou) { avisou = true; mudar("ligado", ""); }
                    }
                }
                int saida = processo.waitFor();
                processo = null;
                if (!querLigado) break;
                escrever("— O programa parou (saída " + saida + ") em " + agora() + " —");
                mudar("caiu", "Saída " + saida + ".");
            } catch (Exception e) {
                processo = null;
                if (!querLigado) break;
                String m = e.getMessage() == null ? e.toString() : e.getMessage();
                escrever("— Erro: " + m + " —");
                mudar("caiu", m);
            }
            quedasSeguidas = System.currentTimeMillis() - inicio > 120_000 ? 1 : quedasSeguidas + 1;
            long espera = Math.min(300_000L, 10_000L * quedasSeguidas);
            try { Thread.sleep(espera); } catch (InterruptedException e) { break; }
        }
        mudar("desligado", "");
    }

    private void parar() {
        querLigado = false;
        Process p = processo;
        if (p != null) {
            p.destroy(); // SIGTERM: o Mago fecha o banco e a conexão com calma
            try { if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly(); } catch (InterruptedException e) { p.destroyForcibly(); }
        }
        if (laco != null) laco.interrupt();
        if (trava != null && trava.isHeld()) trava.release();
        trava = null;
        mudar("desligado", "");
    }

    @Override public void onDestroy() {
        if (querLigado) parar();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private static String agora() { return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(new Date()); }

    /** Guarda a saída; quando passa de 1 MB, fica só a metade mais nova. */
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

    /** Celular ligou ou o app foi atualizado: liga o Mago de novo, se estava ligado. */
    public static class Ligou extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) && !"android.intent.action.QUICKBOOT_POWERON".equals(a)) return;
            if (!deveFicarLigado(c)) return;
            try { ligar(c); } catch (Exception e) { /* o Android não deixou: liga quando abrir o app */ }
        }
    }
}
