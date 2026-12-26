package br.pocodebolso.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Comandos com o poder do adb, pelo Shizuku. Sem ele o app continua funcionando no que não precisa disso. */
final class Shell {
    private Shell() {}
    static final String SHIZUKU = "moe.shizuku.privileged.api";
    static final int PEDIDO = 77;
    static final String BLOQUEIO = "O HyperOS bloqueou. Nas opções do desenvolvedor, ligue Depuração USB (Configurações de segurança) e tente de novo.";

    static final class Saida {
        final int cod; final String texto;
        Saida(int cod, String texto) { this.cod = cod; this.texto = texto; }
        boolean ok() { return cod == 0; }
        boolean bloqueada() { return texto.contains("SecurityException") || texto.contains("not allowed") || texto.contains("Operation not permitted") || texto.contains("Permission denial") || texto.contains("Permission Denial"); }
        /** Vazio se deu certo; senão o motivo em português. */
        String erro() { return bloqueada() ? BLOQUEIO : ok() ? "" : texto.isEmpty() ? "O comando falhou sem dizer o motivo (código " + cod + ")." : texto; }
    }

    static boolean instalado(Context c) {
        try { c.getPackageManager().getPackageInfo(SHIZUKU, 0); return true; } catch (Exception e) { return false; }
    }
    static boolean rodando() { try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; } }
    static boolean pronto() {
        try { return rodando() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (Throwable t) { return false; }
    }
    static String estado(Context c) {
        if (pronto()) return "ligado";
        if (rodando()) return "ligado, falta a permissão";
        return instalado(c) ? "desligado" : "não instalado";
    }
    static void pedir() { try { Shizuku.requestPermission(PEDIDO); } catch (Throwable t) { /* a tela mostra o estado */ } }

    static void abrir(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(SHIZUKU);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + SHIZUKU));
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception e) { /* sem loja */ }
    }

    /** Pede ao Shizuku para encerrar e confere. */
    static boolean encerrar() {
        if (!rodando()) return true;
        try { Method m = Shizuku.class.getMethod("exit"); m.invoke(null); } catch (Throwable t) { /* confere abaixo */ }
        for (int i = 0; i < 20 && rodando(); i++) dormir(100);
        return !rodando();
    }
    static void dormir(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    static Saida rodar(String comando) { return rodar(comando, 60, 2_000_000); }
    static String texto(String comando) { return rodar(comando).texto; }

    /** Fora da linha principal. O erro vem junto da saída. Passou do tempo, o processo é encerrado e vale o que já veio. */
    static Saida rodar(String comando, int segundos, int maximo) {
        if (!pronto()) return new Saida(-1, "O Shizuku não está pronto. Abra Shizuku e permissões na tela inicial.");
        Process p = null;
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            p = (Process) m.invoke(null, new String[]{"sh", "-c", "{ " + comando + "\n} 2>&1"}, null, null);
            final Process proc = p;
            final ByteArrayOutputStream b = new ByteArrayOutputStream();
            final boolean[] cortado = {false};
            Thread l = new Thread(() -> {
                try (InputStream in = proc.getInputStream()) {
                    byte[] x = new byte[16384]; int n;
                    while ((n = in.read(x)) > 0) synchronized (b) { if (b.size() < maximo) b.write(x, 0, Math.min(n, maximo - b.size())); else cortado[0] = true; }
                } catch (Exception e) { /* o processo acabou */ }
            });
            l.start();
            l.join(TimeUnit.SECONDS.toMillis(segundos));
            boolean demorou = l.isAlive();
            int cod = demorou ? -2 : p.waitFor();
            String s;
            synchronized (b) { s = b.toString(StandardCharsets.UTF_8.name()).trim(); }
            if (cortado[0]) s += "\n(saída cortada: era grande demais)";
            if (demorou) s += "\n(parei depois de " + segundos + " segundos)";
            return new Saida(cod, s);
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            return new Saida(-1, c.getClass().getSimpleName() + ": " + c.getMessage());
        } finally { if (p != null) try { p.destroy(); } catch (Throwable t) { /* já acabou */ } }
    }
}
