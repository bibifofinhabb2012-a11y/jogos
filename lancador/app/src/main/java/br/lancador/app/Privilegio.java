package br.lancador.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import rikka.shizuku.Shizuku;

/**
 * Comandos com mais poder, sem root, pelo Shizuku (app gratuito: a pessoa liga uma vez pela Depuração por Wi-Fi e ele
 * fica rodando com as permissões do "shell" do Android). Com ele, a Central de controle liga e desliga Wi-Fi, dados
 * móveis, modo avião, Bluetooth, localização, NFC, economia de bateria, e dá ao Lançador as permissões que o Android
 * só dá por tela de ajuste (mudar brilho e rotação, Não perturbe).
 */
class Privilegio {
    static final String PACOTE_SHIZUKU = "moe.shizuku.privileged.api";
    static final int PEDIDO = 4242;

    static boolean instalado(Context c) {
        try { c.getPackageManager().getPackageInfo(PACOTE_SHIZUKU, 0); return true; }
        catch (Exception e) { return false; }
    }

    /** O Shizuku está rodando (a pessoa ligou depois do último reinício)? */
    static boolean rodando() {
        try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; }
    }

    static boolean permitido() {
        try { return rodando() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable t) { return false; }
    }

    /** Pronto para usar: instalado, rodando e com permissão. */
    static boolean pronto() { return permitido(); }

    /** Em que pé está, para falar à pessoa. */
    static String estado(Context c) {
        if (!instalado(c)) return "Shizuku não instalado";
        if (!rodando()) return "Shizuku instalado, mas parado (abra o Shizuku e toque em Iniciar)";
        if (!permitido()) return "Shizuku rodando, falta permitir o Lançador";
        return "Shizuku pronto";
    }

    interface AoPermitir { void resposta(boolean ok); }
    private static Shizuku.OnRequestPermissionResultListener ouvinte;

    static void pedir(AoPermitir ao) {
        try {
            if (permitido()) { ao.resposta(true); return; }
            if (!rodando()) { ao.resposta(false); return; }
            if (ouvinte != null) Shizuku.removeRequestPermissionResultListener(ouvinte);
            ouvinte = (cod, res) -> {
                if (cod != PEDIDO) return;
                Shizuku.removeRequestPermissionResultListener(ouvinte);
                ouvinte = null;
                ao.resposta(res == PackageManager.PERMISSION_GRANTED);
            };
            Shizuku.addRequestPermissionResultListener(ouvinte);
            Shizuku.requestPermission(PEDIDO);
        } catch (Throwable t) { ao.resposta(false); }
    }

    /** Avisa quando o Shizuku liga ou desliga (ao abrir o app, a ligação com ele pode chegar um pouco depois). */
    static Object ouvir(Runnable r) {
        try {
            Shizuku.OnBinderReceivedListener a = r::run;
            Shizuku.OnBinderDeadListener b = r::run;
            Shizuku.addBinderReceivedListenerSticky(a);
            Shizuku.addBinderDeadListener(b);
            return new Object[]{a, b};
        } catch (Throwable t) { return null; }
    }

    static void pararDeOuvir(Object o) {
        if (!(o instanceof Object[])) return;
        try {
            Shizuku.removeBinderReceivedListener((Shizuku.OnBinderReceivedListener) ((Object[]) o)[0]);
            Shizuku.removeBinderDeadListener((Shizuku.OnBinderDeadListener) ((Object[]) o)[1]);
        } catch (Throwable t) { /* nada */ }
    }

    static void abrirShizuku(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(PACOTE_SHIZUKU);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=" + PACOTE_SHIZUKU));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception e) { /* nada */ }
    }

    /** Resultado de um comando: código de saída e o que ele escreveu. */
    static class Saida {
        final int cod; final String texto;
        Saida(int cod, String texto) { this.cod = cod; this.texto = texto; }
        boolean ok() { return cod == 0; }
    }

    /**
     * Roda um comando do shell pelo Shizuku. Chamar fora da linha principal. O newProcess é escondido na API 13
     * (a ideia deles é usar serviço próprio), mas continua lá; chamamos por reflexão, como muitos apps fazem.
     */
    static Saida rodar(String comando) {
        if (!pronto()) return new Saida(-1, "Shizuku não está pronto.");
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", comando}, null, null);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            int cod = p.waitFor();
            return new Saida(cod, sb.toString().trim());
        } catch (Throwable t) {
            return new Saida(-1, t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }
}
