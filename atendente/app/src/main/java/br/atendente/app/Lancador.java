package br.atendente.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * Ligação com o Lançador Acessível (br.lancador.app), outro app do mesmo celular.
 *
 * - Avisos: o programa escreve "@@aviso {titulo, texto, tipo, pedido}" na saída; o Servico entrega aqui e vira
 *   notificação no canal "Pedidos e avisos". O Lançador lê as notificações (Avisos) e fala as do Atendente.
 * - Ligar ao Lançador: o Lançador abre esta tela com startActivityForResult (ação br.atendente.app.LIGAR_LANCADOR).
 *   Só aceita quem é o pacote br.lancador.app (getCallingPackage). A pessoa confirma e a tela devolve um código
 *   novo (64 letras), guardado também em dados/lancador.json, onde o programa lê. Com ele, o Lançador usa
 *   http://127.0.0.1:38150/api/lancador (estado, pedidos, confirmar pagamento, enviar uma lista).
 * - Ligar e desligar o atendimento: ação br.atendente.app.COMANDO com os extras "codigo" e "fazer" (ligar,
 *   desligar). Uma tela sem nada visível, porque o Android só deixa ligar o serviço com o app na frente.
 *   Aqui vale só o código (sem conferir o pacote), porque o Lançador abre sem esperar resposta.
 * - Desligar do Lançador: Mais opções, "Desligar do Lançador" apaga o código.
 */
public class Lancador extends Activity {
    static final String PACOTE = "br.lancador.app";
    static final String LIGAR = "br.atendente.app.LIGAR_LANCADOR";
    static final String COMANDO = "br.atendente.app.COMANDO";
    private static int proximoAviso = 100;

    static File arquivo(Context c) { return new File(Node.dados(c), "lancador.json"); }
    static String codigo(Context c) { return Node.prefs(c).getString("codigoLancador", ""); }
    static boolean ligado(Context c) { return !codigo(c).isEmpty(); }

    static void desligar(Context c) {
        Node.prefs(c).edit().remove("codigoLancador").apply();
        arquivo(c).delete();
    }

    /** Linha "@@aviso {json}" do programa: notificação que toca e abre o Atendente. */
    static void avisar(Context c, String json) {
        try {
            JSONObject j = new JSONObject(json);
            String titulo = j.optString("titulo", "Atendente");
            String texto = j.optString("texto", "");
            NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("avisos") == null) {
                NotificationChannel ch = new NotificationChannel("avisos", "Pedidos e avisos", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("Pedido novo, comprovante, envios programados e WhatsApp desconectado. O Lançador Acessível pode falar estes avisos.");
                nm.createNotificationChannel(ch);
            }
            PendingIntent abrir = PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "avisos") : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_notificacao)
                    .setContentTitle(titulo)
                    .setContentText(texto)
                    .setStyle(new Notification.BigTextStyle().bigText(texto))
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setContentIntent(abrir)
                    .setAutoCancel(true);
            Bundle extras = new Bundle();
            extras.putString("atendente.tipo", j.optString("tipo", ""));
            extras.putInt("atendente.pedido", j.optInt("pedido", 0));
            b.addExtras(extras);
            synchronized (Lancador.class) { nm.notify(proximoAviso++, b.build()); if (proximoAviso > 400) proximoAviso = 100; }
        } catch (Exception e) { /* json estranho ou sem permissão de notificação: fica no registro */ }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String quem = getCallingPackage();
        String acao = getIntent().getAction();
        // comando: vale o código (o Lançador abre sem esperar resposta, então não há quem chamou para conferir)
        if (COMANDO.equals(acao)) { comando(); return; }
        if (!PACOTE.equals(quem)) { responder(RESULT_CANCELED, "Só o Lançador Acessível pode pedir isso.", null); return; }
        if (!LIGAR.equals(acao)) { responder(RESULT_CANCELED, "Pedido desconhecido.", null); return; }
        new AlertDialog.Builder(this)
                .setTitle("Ligar o Atendente ao Lançador?")
                .setMessage("O Lançador Acessível vai poder falar os avisos de pedidos, contar os pedidos, confirmar pagamentos, mandar os envios programados e ligar ou desligar o atendimento, quando você pedir a ele. Dá para desfazer em Mais opções, Desligar do Lançador.")
                .setPositiveButton("Ligar", (d, w) -> ligar())
                .setNegativeButton("Agora não", (d, w) -> responder(RESULT_CANCELED, "Você não ligou.", null))
                .setOnCancelListener(d -> responder(RESULT_CANCELED, "Você não ligou.", null))
                .show();
    }

    private void ligar() {
        try {
            byte[] r = new byte[32];
            new SecureRandom().nextBytes(r);
            StringBuilder s = new StringBuilder();
            for (byte x : r) s.append(String.format("%02x", x));
            String cod = s.toString();
            File f = arquivo(this);
            f.getParentFile().mkdirs();
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(new JSONObject().put("token", cod).toString().getBytes(StandardCharsets.UTF_8)); }
            Node.prefs(this).edit().putString("codigoLancador", cod).apply();
            Intent i = new Intent().putExtra("codigo", cod).putExtra("endereco", Node.ENDERECO).putExtra("versao", versao());
            responder(RESULT_OK, "Atendente ligado ao Lançador.", i);
        } catch (Exception e) {
            responder(RESULT_CANCELED, "Não consegui ligar: " + e.getMessage(), null);
        }
    }

    private void comando() {
        String cod = getIntent().getStringExtra("codigo");
        if (cod == null || !cod.equals(codigo(this))) { responder(RESULT_CANCELED, "O Lançador não está ligado ao Atendente. Ligue de novo.", null); return; }
        String fazer = getIntent().getStringExtra("fazer");
        if ("ligar".equals(fazer)) {
            if (!Node.prefs(this).getBoolean("configurado", false)) { responder(RESULT_CANCELED, "O Atendente ainda não foi configurado. Abra o Atendente.", null); return; }
            try { Servico.ligar(this); responder(RESULT_OK, "Ligando o atendimento.", null); }
            catch (Exception e) { responder(RESULT_CANCELED, "O Android não deixou ligar agora. Abra o Atendente.", null); }
        } else if ("desligar".equals(fazer)) {
            Servico.desligar(this);
            responder(RESULT_OK, "Atendimento desligado.", null);
        } else if ("estado".equals(fazer)) {
            responder(RESULT_OK, Servico.frase(), null);
        } else responder(RESULT_CANCELED, "Pedido desconhecido.", null);
    }

    private String versao() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    private void responder(int r, String texto, Intent i) {
        if (i == null) i = new Intent();
        i.putExtra("texto", texto).putExtra("ligado", Servico.deveFicarLigado(this));
        setResult(r, i);
        finish();
    }
}
