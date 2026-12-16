package br.atendente.app;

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
 * Mantém o atendimento ligado: um serviço com notificação fixa que roda o node src/index.js.
 * Se o programa parar sozinho, liga de novo em 10 segundos (e vai esperando mais se cair muitas vezes seguidas).
 * A cada 12 horas procura um programa mais novo (ProgramaNovo); se achar, reinicia com ele. Se o programa baixado
 * cair três vezes logo ao ligar, volta para o que veio no app.
 * Liga sozinho quando o celular liga e depois de uma atualização do app, se estava ligado.
 * A saída do programa vai para files/registro.txt (o botão Registro mostra o fim dele).
 */
public class Servico extends Service {
    static final String LIGAR = "br.atendente.app.LIGAR";
    static final String DESLIGAR = "br.atendente.app.DESLIGAR";
    static final String REINICIAR = "br.atendente.app.REINICIAR";
    private static final int NOTIFICACAO = 1;

    /** Estado para a tela: desligado, preparando, ligando, ligado, caiu. */
    static volatile String estado = "desligado";
    static volatile String detalhe = "";
    static volatile Runnable aoMudar;
    /** Código que só o app conhece, sorteado a cada vez que o programa liga (o Detector avisa chamada e Não perturbe com ele). */
    static volatile String tokenApp;

    private volatile Process processo;
    private Thread vigia;
    private volatile boolean reiniciando = false;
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

    /** Programa novo baixado: reinicia o node (se o atendimento estiver ligado). */
    static void reiniciar(Context c) {
        if (!deveFicarLigado(c)) return;
        try { c.startService(new Intent(c, Servico.class).setAction(REINICIAR)); } catch (Exception e) { /* liga com o novo na próxima vez */ }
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
            case "preparando": return "Preparando o programa do atendimento (só na primeira vez e depois de atualizar).";
            case "ligando": return "Ligando o atendimento.";
            case "ligado": return "Atendimento ligado.";
            case "caiu": return "O atendimento parou. Ligando de novo. " + detalhe;
            default: return "Atendimento desligado.";
        }
    }

    private Notification notificacao() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel("atendente") == null) {
            NotificationChannel ch = new NotificationChannel("atendente", "Atendimento ligado", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Fica na barra enquanto o atendimento está ligado. Sem ela o Android desliga o atendimento.");
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent parar = PendingIntent.getService(this, 1, new Intent(this, Servico.class).setAction(DESLIGAR),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "atendente") : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_notificacao)
                .setContentTitle("Atendente")
                .setContentText(frase())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(abrir)
                .addAction(new Notification.Action.Builder(null, "Desligar o atendimento", parar).build());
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
        if (REINICIAR.equals(acao) && laco != null && laco.isAlive()) {
            reiniciarPrograma();
            return START_STICKY;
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
            trava = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "atendente:ligado");
            trava.setReferenceCounted(false);
            trava.acquire();
        }
        if (laco == null || !laco.isAlive()) {
            laco = new Thread(this::rodar, "atendente");
            laco.start();
        }
        if (vigia == null || !vigia.isAlive()) {
            vigia = new Thread(this::procurarProgramas, "atendente-programa");
            vigia.start();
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
                tokenApp = java.util.UUID.randomUUID().toString();
                pb.environment().put("GATILHO_APP", tokenApp);
                pb.environment().put("AVISOS_APP", "1"); // linhas "@@aviso {json}" viram notificação (Lancador.avisar)
                processo = pb.start();
                escrever("— Atendimento ligado em " + agora() + " (Node " + Node.versaoDoNode(this) + ", programa " + Node.versaoPrograma(this) + ") —");
                try (BufferedReader r = new BufferedReader(new InputStreamReader(processo.getInputStream(), StandardCharsets.UTF_8))) {
                    String linha;
                    boolean avisou = false;
                    while ((linha = r.readLine()) != null) {
                        if (linha.startsWith("@@aviso ")) { Lancador.avisar(this, linha.substring(8)); continue; }
                        escrever(linha);
                        if (!avisou) { avisou = true; mudar("ligado", ""); }
                    }
                }
                int saida = processo.waitFor();
                processo = null;
                tokenApp = null;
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
            if (reiniciando) { reiniciando = false; quedasSeguidas = 0; continue; } // troca de programa: liga já
            quedasSeguidas = System.currentTimeMillis() - inicio > 120_000 ? 1 : quedasSeguidas + 1;
            // o programa baixado não para de pé: volta para o que veio no app
            if (quedasSeguidas >= 3 && Node.usaBaixado(this)) {
                escrever("— O programa baixado (" + Node.versaoBaixada(this) + ") caiu três vezes ao ligar. Voltando para o que veio no app. —");
                Node.descartarBaixado(this);
                quedasSeguidas = 0;
            }
            long espera = Math.min(300_000L, 10_000L * Math.max(1, quedasSeguidas));
            try { Thread.sleep(espera); } catch (InterruptedException e) { break; }
        }
        mudar("desligado", "");
    }

    /** Troca de programa: para o node; o laço liga de novo já com o programa novo. */
    private void reiniciarPrograma() {
        Process p = processo;
        if (p == null) return;
        reiniciando = true;
        escrever("— Reiniciando com o programa " + Node.versaoPrograma(this) + " —");
        p.destroy();
    }

    /** De 12 em 12 horas (e 2 minutos depois de ligar): programa novo? Baixa, confere e reinicia. */
    private void procurarProgramas() {
        try { Thread.sleep(120_000); } catch (InterruptedException e) { return; }
        while (querLigado) {
            ProgramaNovo.Resultado r = ProgramaNovo.procurar(this);
            if (r.novo) { escrever("— " + r.texto + " —"); reiniciarPrograma(); }
            try { Thread.sleep(12 * 3600_000L); } catch (InterruptedException e) { return; }
        }
    }

    private void parar() {
        querLigado = false;
        Process p = processo;
        if (p != null) {
            p.destroy(); // SIGTERM: o programa fecha o banco e a conexão com calma
            try { if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly(); } catch (InterruptedException e) { p.destroyForcibly(); }
        }
        if (laco != null) laco.interrupt();
        if (vigia != null) vigia.interrupt();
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

    /** Celular ligou ou o app foi atualizado: liga o atendimento de novo, se estava ligado. */
    public static class Ligou extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) && !"android.intent.action.QUICKBOOT_POWERON".equals(a)) return;
            if (!deveFicarLigado(c)) return;
            try { ligar(c); } catch (Exception e) { /* o Android não deixou: liga quando abrir o app */ }
        }
    }
}
