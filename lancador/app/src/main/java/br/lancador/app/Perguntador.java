package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Quer responder?" (1.6): quando chega uma mensagem que dá para responder, a assistente conta com o jeito dela
 * ("A Ana mandou um beijo e disse que está vindo. Quer responder?") e oferece três respostas prontas, ditar ou
 * escrever. Se a mensagem não pede resposta, só conta. Abre a janela de responder por cima (pelo Ajudante) com a tela
 * ligada; com a tela desligada, fica uma notificação com as respostas como botões.
 * Quando perguntar (pref "perguntar" da persona): nunca (padrão), só pessoas importantes, quando a IA achar que precisa,
 * sempre.
 */
final class Perguntador {
    private Perguntador() {}

    static final String[] MODOS = {"nunca", "importantes", "ia", "sempre"};
    static final String[] NOMES_MODOS = {"Nunca", "Só das pessoas importantes", "Quando a IA achar que a mensagem pede resposta", "Sempre que der para responder"};
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<String, Runnable> esperando = new HashMap<>();
    private static final Map<String, Long> ultimaVez = new HashMap<>();

    /** 2.31: pausa com prazo. Até quando o Perguntador fica calado (0 = sem pausa; Long.MAX_VALUE = até religar). */
    static final String[] PAUSAS = {"Sem pausa", "1 hora", "Até amanhã de manhã", "Até eu religar"};
    static long pausaAte(Context c) { return Persona.prefs(c).getLong("pausa_ate", 0); }
    static boolean pausado(Context c) { long t = pausaAte(c); return t != 0 && System.currentTimeMillis() < t; }
    static int pausaIndice(Context c) { long t = pausaAte(c); return t == 0 || !pausado(c) ? 0 : t == Long.MAX_VALUE ? 3 : t - System.currentTimeMillis() < 3600_000L + 60_000 ? 1 : 2; }
    static void pausar(Context c, int k) {
        long t = 0;
        if (k == 1) t = System.currentTimeMillis() + 3600_000L;
        else if (k == 2) { java.util.Calendar g = java.util.Calendar.getInstance(); g.add(java.util.Calendar.DAY_OF_YEAR, g.get(java.util.Calendar.HOUR_OF_DAY) < 8 ? 0 : 1); g.set(java.util.Calendar.HOUR_OF_DAY, 8); g.set(java.util.Calendar.MINUTE, 0); g.set(java.util.Calendar.SECOND, 0); t = g.getTimeInMillis(); }
        else if (k == 3) t = Long.MAX_VALUE;
        Persona.prefs(c).edit().putLong("pausa_ate", t).apply();
    }

    static String modo(Context c) { return Persona.prefs(c).getString("perguntar", "nunca"); }

    static Notification.Action acaoDeResposta(StatusBarNotification s) {
        Notification.Action[] as = s.getNotification().actions;
        if (as == null) return null;
        for (Notification.Action a : as) if (a != null && a.getRemoteInputs() != null && a.getRemoteInputs().length > 0) return a;
        return null;
    }

    /** O Perguntador vai cuidar desta notificação (então o Anuncios não fala de novo). */
    static boolean vaiCuidar(Context c, StatusBarNotification s) {
        String m = modo(c);
        if (pausado(c) || m.equals("nunca") || acaoDeResposta(s) == null || IA.chave(c).isEmpty() && !IaLocal.temModelo(c)) return false;
        return !m.equals("importantes") || Anuncios.eImportante(c, ChegouActivity.textos(s)[0]);
    }

    /** Chamado pelo Avisos. Espera 4 segundos sem novas mensagens da mesma conversa antes de perguntar. */
    static void aoNotificar(Context c, StatusBarNotification s) {
        if (!Avisos.conta(s) || !vaiCuidar(c, s)) return;
        Notification n = s.getNotification();
        if (n.category != null && !n.category.equals(Notification.CATEGORY_MESSAGE) && !n.category.equals(Notification.CATEGORY_EMAIL)
                && !n.category.equals(Notification.CATEGORY_SOCIAL)) return;
        if ((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0 && n.when < System.currentTimeMillis() - 60000) return; // atualização velha
        Context app = c.getApplicationContext();
        String chave = s.getKey();
        synchronized (esperando) {
            Runnable r = esperando.remove(chave);
            if (r != null) H.removeCallbacks(r);
            Runnable novo = () -> { synchronized (esperando) { esperando.remove(chave); } perguntar(app, chave); };
            esperando.put(chave, novo);
            H.postDelayed(novo, Recursos.ligado(c, "rajada") ? 10000 : 4000); // 2.30: rajada espera mais
        }
    }

    private static StatusBarNotification achar(String chave) {
        for (StatusBarNotification s : Avisos.lista()) if (s.getKey().equals(chave)) return s;
        return null;
    }

    static final String INSTR = "Chegou uma mensagem para a pessoa. Responda SÓ com JSON: {\"precisa\":true ou false,\"fala\":\"...\",\"respostas\":[\"...\",\"...\",\"...\"]}. "
            + "precisa: a mensagem pede ou merece resposta (pergunta, convite, recado carinhoso, combinado)? Avisos, propaganda e mensagens automáticas: false. "
            + "fala: o que você diz à pessoa, com o seu jeito, em uma ou duas frases curtas, contando quem mandou e o essencial; se precisa for true, termine perguntando "
            + "se ela quer responder (varie o jeito de perguntar). respostas: três respostas curtas que a PESSOA mandaria, no tom da conversa dela "
            + "(não no seu), diferentes entre si; vazias se precisa for false.";

    /** 2.30: o que a IA recebe a mais, conforme os Recursos da Ágata ligados. */
    private static String extras(Context c) {
        String x = "";
        if (Recursos.ligado(c, "certeza")) x += " Inclua também \"certeza\": número de 0 a 100, o quanto você tem certeza de que a mensagem pede resposta.";
        if (Recursos.ligado(c, "resumo")) x += " Se chegaram várias mensagens novas seguidas, a fala resume todas numa frase só.";
        return x;
    }

    private static void perguntar(Context c, String chave) {
        StatusBarNotification s = achar(chave);
        if (s == null) return;
        // não atrapalha: em ligação, ou com a própria conversa aberta
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) return;
        Ajudante aj = Ajudante.ativo;
        if (aj != null && s.getPackageName().equals(aj.appDaFrente())) return;
        String[] tt = ChegouActivity.textos(s);
        synchronized (ultimaVez) {
            Long antes = ultimaVez.get(tt[0] + s.getPackageName());
            if (antes != null && System.currentTimeMillis() - antes < 20000) return;
            ultimaVez.put(tt[0] + s.getPackageName(), System.currentTimeMillis());
        }
        // 2.30: Recursos da Ágata. Quem decide ficar calada anota em "o que ela deixou passar".
        final String conv = Recursos.conversa(s), sig = Recursos.assinatura(s), todo = Recursos.tudo(s);
        final boolean prioridade = Recursos.ligado(c, "conteudo") && Recursos.prioritario(todo);
        if (Recursos.ligado(c, "lembrar") && Recursos.jaPerguntou(conv, sig)) return;
        if (Recursos.ligado(c, "propria") && Recursos.ultimaEhPropria(s)) { Recursos.marcarPerguntada(conv, sig); return; }
        if (!prioridade && Recursos.ligado(c, "atalhos") && (Recursos.atalhoSemIA(s) || Atendimento.eGrupo(s))) {
            Recursos.marcarPerguntada(conv, sig);
            Recursos.passou(c, s, Atendimento.eGrupo(s) ? "mensagem de grupo" : "só emoji, figurinha ou ok");
            return;
        }
        if (!prioridade && Recursos.ligado(c, "freios") && !Recursos.freioPermite(conv)) { Recursos.passou(c, s, "avisei há pouco desta conversa"); return; }
        Recursos.marcarPerguntada(conv, sig);
        Recursos.registrarAviso(conv);
        if (Recursos.ligado(c, "alerta") && Recursos.contatoNovo(c, conv) && (Recursos.dinheiro(todo) || Recursos.senhaOuCodigo(todo)))
            H.post(() -> Voz.dizer(c, "Atenção. Contato novo falando de dinheiro ou código. Pode ser golpe. Não passe código nem faça pagamento por mensagem.", true));
        else Recursos.contatoNovo(c, conv);
        new Thread(() -> {
            try {
                String app = nomeDoApp(c, s.getPackageName());
                String conversa = tt[2].isEmpty() ? tt[1] : tt[2];
                if (conversa.length() > 3000) conversa = conversa.substring(conversa.length() - 3000);
                List<Object> partes = new ArrayList<>();
                String mem = Memoria.paraIA(c);
                partes.add("App: " + app + "\nDe: " + tt[0] + "\nMensagens (a última é a nova):\n" + conversa + (mem.isEmpty() ? "" : "\n\nMemória da pessoa:\n" + mem));
                JSONObject o = ModoIA.json(IA.perguntar(c, partes, Persona.instrucao(c) + "\n\n" + INSTR + extras(c)));
                boolean forcada = modo(c).equals("sempre") || modo(c).equals("importantes");
                boolean precisa = o.optBoolean("precisa") || forcada;
                if (!forcada && Recursos.ligado(c, "certeza") && o.optInt("certeza", 100) < 70) precisa = false;
                if (prioridade) precisa = true;
                String fala = o.optString("fala").trim();
                if (fala.isEmpty()) fala = tt[0] + " mandou mensagem. Quer responder?";
                List<String> rs = new ArrayList<>();
                JSONArray a = o.optJSONArray("respostas");
                if (a != null) for (int k = 0; k < a.length() && rs.size() < 3; k++) if (!a.optString(k).trim().isEmpty()) rs.add(a.optString(k).trim());
                String f = fala;
                final boolean pre = precisa;
                H.post(() -> mostrar(c, s, f, pre, rs));
            } catch (Exception e) { /* calado: a notificação continua lá */ }
        }).start();
    }

    private static String nomeDoApp(Context c, String p) {
        PackageManager pm = c.getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(); } catch (Exception e) { return p; }
    }

    private static void mostrar(Context c, StatusBarNotification s, String fala, boolean precisa, List<String> rs) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        boolean telaLigada = pm != null && pm.isInteractive();
        boolean fone = Fala.comFone(c);
        boolean calmo = Recursos.ligado(c, "momento") && Recursos.momentoCalmo(c); // 2.30: Não perturbe ou silencioso
        if (!precisa) {
            // 2.30: antes falava em toda mensagem, mesmo a que não pedia resposta
            if (Recursos.ligado(c, "silencio")) {
                if ((fone || Anuncios.eImportante(c, ChegouActivity.textos(s)[0])) && !calmo) Voz.dizer(c, fala);
                else Recursos.passou(c, s, "não pedia resposta");
                return;
            }
            if ((telaLigada || fone) && !calmo) Voz.dizer(c, fala);
            return;
        }
        Painel.contar(c, "perguntou");
        if ((telaLigada || fone) && !calmo) Voz.dizer(c, fala);
        Intent i = new Intent(c, ResponderActivity.class).putExtra("chave", s.getKey()).putExtra("fala", fala)
                .putStringArrayListExtra("respostas", new ArrayList<>(rs)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Ajudante aj = Ajudante.ativo;
        if (telaLigada && aj != null && !calmo) {
            try { aj.startActivity(i); return; } catch (Exception e) { /* cai na notificação */ }
        }
        notificar(c, s, fala, rs, i);
    }

    private static void notificar(Context c, StatusBarNotification s, String fala, List<String> rs, Intent abrir) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel("responder") == null)
            nm.createNotificationChannel(new NotificationChannel("responder", "Quer responder? (assistente)", NotificationManager.IMPORTANCE_HIGH));
        int id = s.getKey().hashCode();
        Notification.Builder b = new Notification.Builder(c, "responder").setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(Persona.nome(c)).setContentText(fala).setStyle(new Notification.BigTextStyle().bigText(fala)).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, id, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        android.graphics.Bitmap cara = Avatar.paraNotificacao(c, Avatar.FELIZ); // mensagem chegou: cara simpática
        if (cara != null) b.setLargeIcon(cara);
        // 2.30: dinheiro, endereço ou senha: sem botão que manda com um toque; a resposta passa pela janela
        boolean delicado = Recursos.ligado(c, "sozinha") && Recursos.delicado(Recursos.tudo(s));
        for (int k = 0; k < (delicado ? 0 : Math.min(2, rs.size())); k++) {
            Intent q = new Intent(c, Acao.class).setAction("responder:" + id + ":" + k).putExtra("chave", s.getKey()).putExtra("texto", rs.get(k)).putExtra("id", id);
            b.addAction(new Notification.Action.Builder(null, rs.get(k), PendingIntent.getBroadcast(c, id * 4 + k, q, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        if (podeAudio(c) && !rs.isEmpty() && !delicado) {
            Intent qa = new Intent(c, Acao.class).setAction("audio:" + id).putExtra("chave", s.getKey()).putExtra("texto", rs.get(0)).putExtra("audio", true).putExtra("id", id);
            b.addAction(new Notification.Action.Builder(null, "Áudio: " + rs.get(0), PendingIntent.getBroadcast(c, id * 4 + 3, qa, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        b.addAction(new Notification.Action.Builder(null, "Outra resposta", PendingIntent.getActivity(c, id + 1, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        try { nm.notify(id, b.build()); } catch (Exception e) { /* sem permissão de notificação */ }
    }

    /** Manda a resposta pela própria notificação do app (sem abrir o app). */
    static boolean mandar(Context c, String chave, String texto) {
        StatusBarNotification s = achar(chave);
        if (s == null) return false;
        Notification.Action ac = acaoDeResposta(s);
        if (ac == null) return false;
        RemoteInput[] ri = ac.getRemoteInputs();
        Intent i = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        Bundle r = new Bundle();
        for (RemoteInput q : ri) r.putCharSequence(q.getResultKey(), texto);
        RemoteInput.addResultsToIntent(ri, i, r);
        try { ac.actionIntent.send(c, 0, i); Recursos.marcarRespondida(s); return true; } catch (Exception e) { return false; }
    }

    /** A assistente pode mandar a resposta como áudio (na voz dela) pelo Atendente? */
    static boolean podeAudio(Context c) {
        return AudioOpus.disponivel() && AtendenteApp.ligado(c);
    }

    /**
     * Gera a voz da assistente para 'texto' e manda como mensagem de voz pelo Atendente, para a conversa de 'nome'
     * (nome que apareceu na notificação) e 'dica' (o texto da mensagem recebida, que o Atendente usa para achar a
     * conversa certa pela mensagem que acabou de chegar — bem melhor que só o nome). Bloqueia (chame fora da linha
     * principal), não fala nada e devolve a frase de sucesso; lança em qualquer falha. Peça comum do botão e do Modo ausente.
     */
    static String enviarAudioSync(Context c, String nome, String dica, String texto) throws Exception {
        if (texto == null || texto.trim().isEmpty()) throw new Exception("não há o que mandar");
        if ((nome == null || nome.trim().isEmpty()) && (dica == null || dica.trim().isEmpty())) throw new Exception("não sei de quem é a conversa");
        Context app = c.getApplicationContext();
        java.io.File wav = java.io.File.createTempFile("agata", ".wav", app.getCacheDir());
        try {
            if (!AudioOpus.gerarAudio(app, texto, wav)) throw new Exception("não consegui gerar a voz");
            return AtendenteApp.mandarAudio(app, nome, dica, wav);
        } finally {
            wav.delete();
        }
    }

    /**
     * Gera a voz da assistente para 'texto' e manda como mensagem de voz pelo Atendente, para a conversa de 'nome'
     * (o nome que apareceu na notificação) e 'dica'. Roda fora da linha principal e fala o resultado.
     */
    static void mandarAudio(Context c, String nome, String dica, String texto) {
        if (texto == null || texto.trim().isEmpty()) { Fala.falar(c, "Não há o que mandar."); return; }
        Context app = c.getApplicationContext();
        Fala.falar(app, "Gravando o áudio.");
        new Thread(() -> {
            try {
                Fala.falar(app, enviarAudioSync(app, nome, dica, texto));
            } catch (Exception e) {
                Fala.falar(app, "Não consegui mandar o áudio: " + e.getMessage());
            }
        }).start();
    }

    /** O texto da última mensagem recebida nesta notificação (sem o "Nome: " da frente), para o Atendente casar a conversa. */
    static String ultimaMensagem(StatusBarNotification s) {
        if (s == null) return "";
        String[] tt = ChegouActivity.textos(s);
        String full = tt[2].isEmpty() ? tt[1] : tt[2];
        if (full == null) return "";
        int nl = full.lastIndexOf('\n');
        String ultima = nl >= 0 ? full.substring(nl + 1) : full;
        int dp = ultima.indexOf(": ");
        if (dp > 0 && dp <= 40) ultima = ultima.substring(dp + 2); // tira "Fulano: "
        return ultima.trim();
    }

    /** Como mandarAudio, mas acha o nome e a dica da conversa pela chave da notificação. */
    static void mandarAudioDaChave(Context c, String chave, String texto) {
        StatusBarNotification s = achar(chave);
        mandarAudio(c, s != null ? ChegouActivity.textos(s)[0] : "", ultimaMensagem(s), texto);
    }

    /** Botão de resposta na notificação da assistente. */
    public static class Acao extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (i.getBooleanExtra("audio", false)) {
                mandarAudioDaChave(c, i.getStringExtra("chave"), i.getStringExtra("texto"));
            } else {
                boolean ok = mandar(c, i.getStringExtra("chave"), i.getStringExtra("texto"));
                Fala.falar(c, ok ? "Mandei: " + i.getStringExtra("texto") : "Não consegui mandar: a mensagem já foi dispensada.");
            }
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(i.getIntExtra("id", 0));
        }
    }
}
