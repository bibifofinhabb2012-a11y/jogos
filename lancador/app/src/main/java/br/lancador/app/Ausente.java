package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Modo ausente (2.19): quando a pessoa não pode atender (dormindo, longe, em atendimento), a assistente responde
 * sozinha, UMA vez por contato, quem mandar mensagem no WhatsApp, com uma mensagem que a pessoa escreve (e pode pedir
 * ajuda à IA para montar). Fica tudo no celular. Só funciona quando a pessoa liga o modo.
 *
 * A resposta é em texto pela própria ação "Responder" da notificação. Desde a 2.20, se o Atendente estiver ligado e a
 * opção "Responder em áudio" marcada, a assistente manda a mesma mensagem como áudio (a voz dela) pelo Atendente — que
 * conecta pelo protocolo do WhatsApp e consegue o que a notificação não deixa. Se o áudio falhar (Atendente desligado,
 * conversa desconhecida), cai no texto, para a pessoa nunca ficar sem resposta. Para o áudio sair do SEU número, ligue
 * o Atendente na MESMA conta de WhatsApp. O avatar do Modo ausente (perfil "avatar_ausente", à parte do da tela
 * inicial) aparece na notificação de status enquanto o modo está ligado.
 */
final class Ausente {
    private Ausente() {}

    static final String PERFIL_AVATAR = "avatar_ausente";
    static final String MARCADOR = "{nome}"; // vira o nome da assistente no envio
    private static final String CANAL = "ausente";
    private static final int ID_STATUS = 0x0A05E7E; // id fixo da notificação de status
    private static final long UMA_VEZ_MS = 6 * 60 * 60 * 1000L; // no máximo 1 resposta por contato a cada 6h
    static final String[] APPS = {"com.whatsapp", "com.whatsapp.w4b"};

    static boolean ligado(Context c) { return Persona.prefs(c).getBoolean("ausente", false); }

    static String mensagemPadrao(Context c) {
        return "Oi! Aqui é a " + MARCADOR + ", a assistente virtual. No momento não posso atender, "
                + "mas já registrei a sua mensagem e logo te respondo. Obrigada por entender! 💛";
    }

    /** O texto guardado (ou o padrão), ainda com o marcador {nome}. */
    static String mensagem(Context c) {
        String m = Persona.prefs(c).getString("ausente_msg", "").trim();
        return m.isEmpty() ? mensagemPadrao(c) : m;
    }

    /** O texto como vai ser enviado, com o nome da assistente no lugar do marcador. */
    static String mensagemFinal(Context c) {
        String n = Persona.nome(c);
        return mensagem(c).replace(MARCADOR, n).replace("{assistente}", n).replace("{Nome}", n);
    }

    static void definirMensagem(Context c, String m) {
        Persona.prefs(c).edit().putString("ausente_msg", m == null ? "" : m.trim()).apply();
    }

    private static android.content.SharedPreferences estado(Context c) {
        return c.getSharedPreferences("ausente_estado", Context.MODE_PRIVATE);
    }

    /** Liga ou desliga. Ao ligar, zera a memória de quem já foi respondido e o registro de quem chamou. */
    static void ligar(Context c, boolean on) {
        Persona.prefs(c).edit().putBoolean("ausente", on).apply();
        if (on) estado(c).edit().remove("respondidos").remove("log").apply();
        Context app = c.getApplicationContext();
        if (on) mostrarStatus(app); else cancelarStatus(app);
    }

    // ---------------------------------------------------------------- Chegou mensagem

    /** Chamado pelo Avisos. Devolve true quando o Modo ausente cuidou desta notificação (então o "quer responder?"
     *  fica quieto). "Cuidou" vale mesmo quando não responde de novo (contato repetido), para não perguntar à toa. */
    static boolean aoNotificar(Context c, StatusBarNotification s) {
        if (!ligado(c) || !dentroDoHorario(c) || !Avisos.conta(s)) return false;
        if (!ehApp(s.getPackageName())) return false;
        Notification n = s.getNotification();
        if (n.category != null && !n.category.equals(Notification.CATEGORY_MESSAGE)
                && !n.category.equals(Notification.CATEGORY_SOCIAL)) return false;
        if ((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0 && n.when < System.currentTimeMillis() - 60000) return false;
        if (Perguntador.acaoDeResposta(s) == null) return false; // sem como responder
        String quem = ChegouActivity.textos(s)[0];
        if (quem == null || quem.trim().isEmpty()) quem = "alguém";
        String chaveContato = s.getPackageName() + "|" + quem.trim();
        if (respondidoRecente(c, chaveContato)) return true; // já respondi há pouco: cuido, mas não repito
        marcarRespondido(c, chaveContato);
        registrar(c, quem.trim());
        boolean ok;
        if (responderEmAudio(c) && Perguntador.podeAudio(c)) {
            // manda em áudio pelo Atendente, em segundo plano; se falhar, cai no texto pela notificação
            final Context app = c.getApplicationContext();
            final String nome = quem.trim(), dica = Perguntador.ultimaMensagem(s), key = s.getKey(), msg = mensagemFinal(c);
            new Thread(() -> {
                try { Perguntador.enviarAudioSync(app, nome, dica, msg); }
                catch (Exception e) { Perguntador.mandar(app, key, msg); }
            }).start();
            ok = true;
        } else {
            ok = Perguntador.mandar(c, s.getKey(), mensagemFinal(c));
        }
        if (ok) { somar(c); mostrarStatus(c.getApplicationContext()); }
        return true;
    }

    // 2.28: horário do recado. Desligado = responde a qualquer hora. De 22h às 7h vira a meia-noite.
    static boolean horario(Context c) { return Persona.prefs(c).getBoolean("ausente_horario", false); }
    static void horario(Context c, boolean on) { Persona.prefs(c).edit().putBoolean("ausente_horario", on).apply(); }
    static int horaDe(Context c) { return Persona.prefs(c).getInt("ausente_de", 22); }
    static int horaAte(Context c) { return Persona.prefs(c).getInt("ausente_ate", 7); }
    static void horas(Context c, int de, int ate) { Persona.prefs(c).edit().putInt("ausente_de", de).putInt("ausente_ate", ate).apply(); }
    static boolean dentroDoHorario(Context c) {
        if (!horario(c)) return true;
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int de = horaDe(c), ate = horaAte(c);
        return de == ate ? true : de < ate ? (h >= de && h < ate) : (h >= de || h < ate);
    }

    static boolean responderEmAudio(Context c) { return Persona.prefs(c).getBoolean("ausente_audio", false); }
    static void responderEmAudio(Context c, boolean on) { Persona.prefs(c).edit().putBoolean("ausente_audio", on).apply(); }

    private static boolean ehApp(String p) {
        for (String a : APPS) if (a.equals(p)) return true;
        return false;
    }

    private static boolean respondidoRecente(Context c, String chave) {
        try {
            JSONObject o = new JSONObject(estado(c).getString("respondidos", "{}"));
            long t = o.optLong(chave, 0);
            return t > 0 && System.currentTimeMillis() - t < UMA_VEZ_MS;
        } catch (Exception e) { return false; }
    }

    private static void marcarRespondido(Context c, String chave) {
        try {
            JSONObject o = new JSONObject(estado(c).getString("respondidos", "{}"));
            o.put(chave, System.currentTimeMillis());
            estado(c).edit().putString("respondidos", o.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    // ---------------------------------------------------------------- Quem chamou (registro)

    private static void registrar(Context c, String quem) {
        try {
            JSONArray a = new JSONArray(estado(c).getString("log", "[]"));
            JSONObject it = new JSONObject();
            it.put("quem", quem);
            it.put("quando", System.currentTimeMillis());
            a.put(it);
            // guarda no máximo os 50 últimos
            while (a.length() > 50) a.remove(0);
            estado(c).edit().putString("log", a.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    private static void somar(Context c) {
        estado(c).edit().putInt("conta", estado(c).getInt("conta", 0) + 1).apply();
    }

    /** Lista "fulano, há 10 minutos" de quem chamou enquanto o modo esteve ligado, do mais novo ao mais velho. */
    static List<String> quemChamou(Context c) {
        List<String> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(estado(c).getString("log", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject it = a.getJSONObject(i);
                r.add(it.optString("quem") + " — " + Atendimento.quando(it.optLong("quando")));
            }
        } catch (Exception e) { /* nada */ }
        return r;
    }

    static void limparLog(Context c) { estado(c).edit().remove("log").apply(); }

    // ---------------------------------------------------------------- Notificação de status

    static void mostrarStatus(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CANAL) == null) {
            NotificationChannel ch = new NotificationChannel(CANAL, "Modo ausente", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        String nome = Persona.nome(c);
        List<String> ch = quemChamou(c);
        String txt = ch.isEmpty() ? "Respondendo sozinha quem chamar no WhatsApp. Toque em Desligar quando voltar."
                : (ch.size() == 1 ? "1 pessoa chamou: " + ch.get(0) : ch.size() + " pessoas chamaram enquanto você esteve fora.");
        Intent desl = new Intent(c, Acao.class).setAction("ausente_desligar");
        Notification.Builder b = new Notification.Builder(c, CANAL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(nome + " no Modo ausente")
                .setContentText(txt).setStyle(new Notification.BigTextStyle().bigText(txt))
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Desligar o Modo ausente",
                        PendingIntent.getBroadcast(c, 1, desl, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        try {
            Intent abrir = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            b.setContentIntent(PendingIntent.getActivity(c, 2, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Exception e) { /* nada */ }
        android.graphics.Bitmap cara = Avatar.paraNotificacaoDoPerfil(c, PERFIL_AVATAR, Avatar.FELIZ);
        if (cara != null) b.setLargeIcon(cara);
        try { nm.notify(ID_STATUS, b.build()); } catch (Exception e) { /* sem permissão de notificação */ }
    }

    static void cancelarStatus(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_STATUS);
    }

    /** Botão "Desligar" da notificação de status. */
    public static class Acao extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if ("ausente_desligar".equals(i.getAction())) {
                ligar(c, false);
                Fala.falar(c, "Modo ausente desligado.");
            }
        }
    }
}
