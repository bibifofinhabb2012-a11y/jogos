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
 * 2.23/2.24: a assistente (Ágata) atende os clientes no WhatsApp pelo Atendente. Quando o Atendente está no modo
 * "agata" ou "recado" (o bot fica quieto, sem o menu), é a Ágata quem responde cada mensagem — pela MESMA conta,
 * porque a mensagem chega na notificação do WhatsApp do aparelho e a resposta sai pela própria conversa (texto pela
 * notificação, áudio pelo Atendente).
 *
 * Estilos: "agata" (monta a resposta com a IA, usando o jeito dela e o resumo do perfil do Atendente; com "Confirmar"
 * ligado, mostra e espera; desligado, manda sozinha) e "recado" (um recado fixo, 1x/6h por conversa).
 *
 * Lapidação (2.24): pula grupos; não responde por cima de você (se você respondeu na mão, pausa a conversa);
 * só responde quem está salvo (opção); respeita um horário de atendimento (fora dele, cai no recado); tem um teto de
 * respostas por hora; responde também a notas de voz (transcreve); e guarda um registro do que respondeu.
 *
 * Roda a partir do Avisos, antes do Modo ausente e do "quer responder?". Reaproveita o Perguntador para mandar texto
 * (pela notificação) e áudio (pelo Atendente), o Atendimento para ler as mensagens, e o Transcricoes para os áudios.
 */
final class Secretaria {
    private Secretaria() {}

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<String, Runnable> esperando = new HashMap<>();
    private static final Map<String, String> ultimaRespondida = new HashMap<>(); // chave -> última mensagem já tratada
    private static final Map<String, Long> recadoEm = new HashMap<>();            // chave -> quando mandou o recado
    private static final Map<String, Long> pausado = new HashMap<>();             // chave -> até quando (você assumiu)
    private static final long RECADO_CADA = 6 * 60 * 60 * 1000L;                  // recado: no máximo 1 por 6h por conversa
    private static final long PAUSA_VOCE = 2 * 60 * 60 * 1000L;                    // você respondeu: pausa 2h
    private static final String[] APPS = {"com.whatsapp", "com.whatsapp.w4b"};

    private static boolean ehApp(String p) {
        for (String a : APPS) if (a.equals(p)) return true;
        return false;
    }

    /** O nome da conversa parece um número de telefone cru (não está salvo na agenda)? */
    private static boolean pareceNumero(String nome) {
        if (nome == null) return true;
        String s = nome.replaceAll("[\\s()\\-]", "");
        if (s.startsWith("+")) s = s.substring(1);
        return s.length() >= 7 && s.matches("\\d+");
    }

    /**
     * Chamado pelo Avisos. Devolve true quando a Secretaria cuidou (então o Modo ausente e o "quer responder?" ficam
     * quietos para esta notificação).
     */
    static boolean aoNotificar(Context c, StatusBarNotification s) {
        if (!AtendenteApp.respondendoSozinha(c)) return false;
        if (!ehApp(s.getPackageName()) || !Avisos.conta(s)) return false;
        if (Perguntador.acaoDeResposta(s) == null) return false; // sem como responder por aqui
        if (Atendimento.eGrupo(s)) return false;                 // grupos não
        Notification n = s.getNotification();
        if (n.category != null && !n.category.equals(Notification.CATEGORY_MESSAGE)
                && !n.category.equals(Notification.CATEGORY_SOCIAL)) return false;
        if (AtendenteApp.soSalvos(c) && pareceNumero(ChegouActivity.textos(s)[0])) return false; // só quem está salvo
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

    /** Você respondeu essa conversa na mão? (a última mensagem é sua, não do cliente). */
    private static boolean vocerespondeu(StatusBarNotification s) {
        List<Object[]> ms = Atendimento.mensagens(s);
        if (ms.isEmpty()) return false;
        Object[] ultima = ms.get(ms.size() - 1);
        return ((String) ultima[0]).isEmpty(); // remetente vazio = você
    }

    private static void cuidar(Context c, String chave) {
        StatusBarNotification s = achar(chave);
        if (s == null || !AtendenteApp.respondendoSozinha(c)) return;
        // não atrapalha em ligação
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) return;

        // você assumiu a conversa (respondeu na mão): pausa e sai
        if (vocerespondeu(s)) {
            synchronized (pausado) { pausado.put(chave, System.currentTimeMillis() + PAUSA_VOCE); }
            return;
        }
        synchronized (pausado) {
            Long ate = pausado.get(chave);
            if (ate != null && ate > System.currentTimeMillis()) return;
            if (ate != null) pausado.remove(chave);
        }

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

        // fora do horário de atendimento, cai no recado
        boolean foraDoHorario = !AtendenteApp.dentroDoHorario(c);
        String modo = foraDoHorario ? "recado" : AtendenteApp.modoAtende(c);

        if (modo.equals("recado")) {
            synchronized (recadoEm) {
                Long q = recadoEm.get(chave);
                if (q != null && System.currentTimeMillis() - q < RECADO_CADA) return;
            }
            if (!AtendenteApp.podeResponderAgora(c)) return;
            synchronized (recadoEm) { recadoEm.put(chave, System.currentTimeMillis()); }
            enviar(c, chave, nome, dica, AtendenteApp.recado(c), false);
            return;
        }

        // modo "agata": monta a resposta com a IA (se for áudio, transcreve antes)
        String recebida = textoRecebido(c, s, tt, dica);
        String resposta = montarResposta(c, nome, recebida);
        if (resposta == null || resposta.trim().isEmpty()) resposta = AtendenteApp.recado(c); // IA falhou: ao menos o recado
        resposta = resposta.trim();
        if (AtendenteApp.confirmar(c)) oferecer(c, s, nome, resposta);
        else {
            if (!AtendenteApp.podeResponderAgora(c)) return; // teto de respostas por hora (só no envio sozinho)
            enviar(c, chave, nome, dica, resposta, true);
        }
    }

    /** O que o cliente mandou: o texto; se não houver (nota de voz/mídia), tenta transcrever o áudio. */
    private static String textoRecebido(Context c, StatusBarNotification s, String[] tt, String dica) {
        String conversa = tt[2].isEmpty() ? tt[1] : tt[2];
        boolean temTexto = (dica != null && !dica.trim().isEmpty()) || (conversa != null && !conversa.trim().isEmpty());
        if (!temTexto && AtendenteApp.responderAudios(c)) {
            String t = Transcricoes.transcreverRecente(c, s.getNotification().when - 5000);
            if (!t.isEmpty()) return t;
        }
        return conversa == null ? "" : conversa;
    }

    /** Pede à IA uma resposta de atendimento, no jeito da assistente, com o resumo do perfil do Atendente. */
    private static String montarResposta(Context c, String nome, String conversa) {
        if (IA.chave(c).isEmpty() && !IaLocal.temModelo(c)) return null;
        try {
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
        if (ok) AtendenteApp.registrar(c, agora() + " " + (nome.isEmpty() ? "cliente" : nome) + ": " + texto);
        if (avisarFala && (telaLigada(c) || Fala.comFone(c))) {
            Voz.dizer(c, ok ? (nome.isEmpty() ? "Respondi." : "Respondi " + nome + ".") : "Não consegui responder " + nome + ".");
        } else if (!ok) {
            Fala.falar(c, "Não consegui responder " + nome + ".");
        }
    }

    private static String agora() {
        return new java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date());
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
