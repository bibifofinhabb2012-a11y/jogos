package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.service.notification.StatusBarNotification;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.23: a assistente (Ágata) atende os clientes no WhatsApp pelo Atendente. Quando o Atendente está no modo "agata"
 * ou "recado" (o bot do Atendente fica quieto, sem o menu), é a Ágata quem responde cada mensagem — pela MESMA conta,
 * porque a mensagem chega na notificação do WhatsApp do aparelho e a resposta sai pela própria conversa (texto pela
 * notificação, áudio pelo Atendente).
 *
 * Dois estilos:
 *  - "agata": monta a resposta com a IA (usando o jeito dela e o resumo do perfil do Atendente — preços, respostas
 *    prontas). Com "Confirmar antes de enviar" ligado, mostra a resposta e espera você tocar em Mandar; desligado,
 *    manda sozinha (áudio na voz dela, ou texto).
 *  - "recado": manda um recado fixo (uma vez a cada 6h por conversa), em áudio ou texto.
 *
 * Roda a partir do Avisos (serviço de notificações), antes do Modo ausente e do "quer responder?". Reaproveita o
 * Perguntador para mandar texto (pela notificação) e áudio (pelo Atendente), e o receptor Perguntador.Acao nos botões.
 */
final class Secretaria {
    private Secretaria() {}

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<String, Runnable> esperando = new HashMap<>();
    private static final Map<String, String> ultimaRespondida = new HashMap<>(); // chave -> última mensagem já tratada
    private static final Map<String, Long> recadoEm = new HashMap<>();            // chave -> quando mandou o recado
    private static final long RECADO_CADA = 6 * 60 * 60 * 1000L;                  // recado: no máximo 1 por 6h por conversa
    private static final String[] APPS = {"com.whatsapp", "com.whatsapp.w4b"};

    private static boolean ehApp(String p) {
        for (String a : APPS) if (a.equals(p)) return true;
        return false;
    }

    /**
     * Chamado pelo Avisos. Devolve true quando a Secretaria cuidou (então o Modo ausente e o "quer responder?" ficam
     * quietos para esta notificação).
     */
    static boolean aoNotificar(Context c, StatusBarNotification s) {
        if (!AtendenteApp.respondendoSozinha(c)) return false;
        if (!ehApp(s.getPackageName()) || !Avisos.conta(s)) return false;
        if (Perguntador.acaoDeResposta(s) == null) return false; // sem como responder por aqui
        Notification n = s.getNotification();
        if (n.category != null && !n.category.equals(Notification.CATEGORY_MESSAGE)
                && !n.category.equals(Notification.CATEGORY_SOCIAL)) return false;
        if ((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0 && n.when < System.currentTimeMillis() - 60000) return true; // atualização velha: já cuidei
        final Context app = c.getApplicationContext();
        final String chave = s.getKey();
        // espera 5s sem mensagem nova da mesma conversa, para pegar a última
        synchronized (esperando) {
            Runnable r = esperando.remove(chave);
            if (r != null) H.removeCallbacks(r);
            Runnable novo = () -> { synchronized (esperando) { esperando.remove(chave); } new Thread(() -> cuidar(app, chave)).start(); };
            esperando.put(chave, novo);
            H.postDelayed(novo, 5000);
        }
        return true;
    }

    private static StatusBarNotification achar(String chave) {
        for (StatusBarNotification s : Avisos.lista()) if (s.getKey().equals(chave)) return s;
        return null;
    }

    private static void cuidar(Context c, String chave) {
        StatusBarNotification s = achar(chave);
        if (s == null || !AtendenteApp.respondendoSozinha(c)) return;
        // não atrapalha em ligação
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) return;
        String[] tt = ChegouActivity.textos(s);
        String nome = tt[0];
        String dica = Perguntador.ultimaMensagem(s);
        // não responde a mesma mensagem duas vezes
        String marca = (dica == null ? "" : dica);
        synchronized (ultimaRespondida) {
            String antes = ultimaRespondida.get(chave);
            if (antes != null && antes.equals(marca)) return;
            ultimaRespondida.put(chave, marca);
        }

        String modo = AtendenteApp.modoAtende(c);
        if (modo.equals("recado")) {
            synchronized (recadoEm) {
                Long q = recadoEm.get(chave);
                if (q != null && System.currentTimeMillis() - q < RECADO_CADA) return;
                recadoEm.put(chave, System.currentTimeMillis());
            }
            enviar(c, chave, nome, dica, AtendenteApp.recado(c), false);
            return;
        }

        // modo "agata": monta a resposta com a IA
        String resposta = montarResposta(c, s, nome, dica);
        if (resposta == null || resposta.trim().isEmpty()) resposta = AtendenteApp.recado(c); // IA falhou: ao menos o recado
        resposta = resposta.trim();
        if (AtendenteApp.confirmar(c)) oferecer(c, s, nome, resposta);
        else enviar(c, chave, nome, dica, resposta, true);
    }

    /** Pede à IA uma resposta de atendimento, no jeito da assistente, com o resumo do perfil do Atendente. */
    private static String montarResposta(Context c, StatusBarNotification s, String nome, String dica) {
        if (IA.chave(c).isEmpty() && !IaLocal.temModelo(c)) return null;
        try {
            String[] tt = ChegouActivity.textos(s);
            String conversa = tt[2].isEmpty() ? tt[1] : tt[2];
            if (conversa.length() > 3000) conversa = conversa.substring(conversa.length() - 3000);
            String perfil = AtendenteApp.perfilResumo(c);
            String mem = Memoria.paraIA(c);
            StringBuilder corpo = new StringBuilder();
            corpo.append("Cliente: ").append(nome).append("\nMensagens (a última é a nova):\n").append(conversa);
            if (!perfil.isEmpty()) corpo.append("\n\nInformações do atendimento (use quando ajudarem):\n").append(perfil);
            if (!mem.isEmpty()) corpo.append("\n\nMemória da pessoa:\n").append(mem);
            List<Object> partes = new ArrayList<>();
            partes.add(corpo.toString());
            JSONObject o = ModoIA.json(IA.perguntar(c, partes, Persona.instrucao(c) + "\n\n" + INSTR));
            return o.optString("resposta").trim();
        } catch (Exception e) {
            return null;
        }
    }

    static final String INSTR = "Você está atendendo um cliente no WhatsApp, em nome da pessoa dona da conta. "
            + "Responda educada e breve (1 a 3 frases), no seu jeito, em português do Brasil. Use as informações do "
            + "atendimento quando ajudarem (o que é oferecido, preços, respostas prontas); se não souber algo, diga com "
            + "naturalidade que vai verificar e já retorna. NUNCA invente preços, horários ou combinados que não estejam "
            + "nas informações. Não se apresente como um robô nem diga que é uma IA. Responda SÓ com JSON: {\"resposta\":\"...\"}.";

    /** Manda a resposta (áudio na voz da assistente, se puder e a pessoa quiser; senão texto pela notificação). */
    private static void enviar(Context c, String chave, String nome, String dica, String texto, boolean avisarFala) {
        Context app = c.getApplicationContext();
        boolean audio = AtendenteApp.responderAudio(c) && Perguntador.podeAudio(c);
        boolean ok;
        if (audio) {
            try { Perguntador.enviarAudioSync(app, nome, dica, texto); ok = true; }
            catch (Exception e) { ok = Perguntador.mandar(app, chave, texto); }
        } else {
            ok = Perguntador.mandar(app, chave, texto);
        }
        if (avisarFala && (telaLigada(c) || Fala.comFone(c))) {
            Voz.dizer(c, ok ? (nome.isEmpty() ? "Respondi." : "Respondi " + nome + ".") : "Não consegui responder " + nome + ".");
        } else if (!ok) {
            Fala.falar(c, "Não consegui responder " + nome + ".");
        }
    }

    /** Com "confirmar" ligado: mostra a resposta pronta e espera a pessoa tocar em Mandar (ou Áudio). */
    private static void oferecer(Context c, StatusBarNotification s, String nome, String resposta) {
        String fala = (nome.isEmpty() ? "Chegou uma mensagem" : nome + " mandou mensagem") + ". Preparei uma resposta. Quer mandar?";
        if (telaLigada(c) || Fala.comFone(c)) Voz.dizer(c, fala);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel("responder") == null)
            nm.createNotificationChannel(new NotificationChannel("responder", "Quer responder? (assistente)", NotificationManager.IMPORTANCE_HIGH));
        int id = s.getKey().hashCode();
        String texto = resposta.length() > 400 ? resposta.substring(0, 400) + "…" : resposta;
        Notification.Builder b = new Notification.Builder(c, "responder").setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(Persona.nome(c) + " responde " + (nome.isEmpty() ? "o cliente" : nome))
                .setContentText(texto).setStyle(new Notification.BigTextStyle().bigText(texto)).setAutoCancel(true);
        android.graphics.Bitmap cara = Avatar.paraNotificacao(c, Avatar.FELIZ);
        if (cara != null) b.setLargeIcon(cara);
        // Mandar (texto, pela notificação do WhatsApp)
        Intent t = new Intent(c, Perguntador.Acao.class).setAction("responder:" + id).putExtra("chave", s.getKey()).putExtra("texto", resposta).putExtra("id", id);
        b.addAction(new Notification.Action.Builder(null, "Mandar", PendingIntent.getBroadcast(c, id * 4, t, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        // Mandar em áudio (na voz dela, pelo Atendente)
        if (Perguntador.podeAudio(c)) {
            Intent qa = new Intent(c, Perguntador.Acao.class).setAction("audio:" + id).putExtra("chave", s.getKey()).putExtra("texto", resposta).putExtra("audio", true).putExtra("id", id);
            b.addAction(new Notification.Action.Builder(null, "Mandar em áudio", PendingIntent.getBroadcast(c, id * 4 + 1, qa, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        try { nm.notify(id, b.build()); } catch (Exception e) { /* sem permissão de notificação */ }
    }

    private static boolean telaLigada(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isInteractive();
    }
}
