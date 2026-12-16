package br.lancador.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Recursos da Ágata (2.30, plano em PLANO-AGATA.md): interruptores que acalmam o "Quer responder?" e cuidam do que é sensível.
 * Cada recurso tem um id, nasce desligado (menos os de cuidado) e é lido por quem usa, com {@link #ligado}.
 * Tudo aqui é local e sem IA, exceto onde a explicação diz que a IA ajuda.
 */
class Recursos {
    /** id, nome, o que faz (lido pelo leitor de tela), nasce ligado ("1") ou não ("0"), bloco. */
    static final String[][] LISTA = {
            {"lembrar", "Lembrar de mensagem já perguntada", "Não pergunta de novo sobre a mesma mensagem. Não usa IA.", "0", "A"},
            {"propria", "Ignorar mensagem sua", "Quando a última mensagem da conversa é sua, não pergunta nada. Não usa IA.", "0", "A"},
            {"silencio", "Silêncio quando não precisa responder", "Se a mensagem não pede resposta, fica calada. Só fala com fone ou se for pessoa importante. Ligado desde o início.", "1", "A"},
            {"certeza", "Só perguntar com certeza alta", "A IA diz o quanto tem certeza de que pede resposta, e abaixo de 70 por cento fica calada. Usa a IA que já está ligada.", "0", "A"},
            {"atalhos", "Atalhos sem IA", "Emoji, figurinha, ok e mensagens de grupo não chamam a IA e não avisam. Não usa IA.", "0", "A"},
            {"freios", "Freios nos avisos", "No máximo um aviso por conversa a cada 5 minutos e 6 por hora. Não usa IA.", "0", "A"},
            {"rajada", "Juntar rajada em uma pergunta", "Espera 10 segundos sem mensagem nova antes de perguntar, em vez de 4. Não usa IA.", "0", "A"},
            {"resumo", "Resumir rajada em uma frase", "Quando chegam várias mensagens seguidas, a fala resume todas numa frase. Usa a IA que já está ligada.", "0", "A"},
            {"momento", "Respeitar o momento", "Com o Não perturbe ligado ou o celular no silencioso, não fala em voz alta nem abre a janela. Só deixa a notificação. Não usa IA.", "0", "A"},
            {"conteudo", "Prioridade por conteúdo", "Mensagem sobre dinheiro, saúde, urgência ou código sempre pergunta, mesmo com os freios e o silêncio ligados. Ligado desde o início. Não usa IA.", "1", "A"},
            {"passou", "Guardar o que ela deixou passar", "Anota a mensagem quando ficou calada, para você ver depois em Respostas automáticas. Não usa IA.", "0", "A"},
            {"sozinha", "Nunca responder sozinha sobre dinheiro, endereço ou senha", "As respostas automáticas e os botões de resposta rápida não valem para esse assunto. Quem responde é você. Ligado desde o início.", "1", "B"},
            {"alerta", "Alerta de contato novo falando de dinheiro ou código", "Quando alguém que ainda não tinha aparecido fala de dinheiro, senha ou código, a Ágata avisa em voz alta que pode ser golpe. Ligado desde o início.", "1", "B"},
    };
    static final String[] BLOCOS = {"Acalmar o que avisa", "Cuidados"};

    /** Perfis: quais ids ficam ligados. */
    static final String[] PERFIS = {"Quieta", "Equilibrada", "Tudo ligado"};
    private static final String[] QUIETA = {"lembrar", "propria", "silencio", "certeza", "atalhos", "freios", "rajada", "momento", "conteudo", "passou", "sozinha", "alerta"};
    private static final String[] EQUILIBRADA = {"lembrar", "propria", "silencio", "atalhos", "freios", "momento", "conteudo", "passou", "sozinha", "alerta"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("recursos", Context.MODE_PRIVATE); }

    static boolean nasceLigado(String id) {
        for (String[] r : LISTA) if (r[0].equals(id)) return r[3].equals("1");
        return false;
    }
    static boolean ligado(Context c, String id) { return prefs(c).getBoolean(id, nasceLigado(id)); }
    static void ligar(Context c, String id, boolean v) { prefs(c).edit().putBoolean(id, v).remove("perfil_k").apply(); }
    /** Perfil aplicado por último (0 a 2), ou -1 se algum recurso foi mexido depois. */
    static int perfilAtual(Context c) { return prefs(c).getInt("perfil_k", -1); }

    static int quantosLigados(Context c) {
        int n = 0;
        for (String[] r : LISTA) if (ligado(c, r[0])) n++;
        return n;
    }

    /** Aplica um perfil e devolve quantos recursos ficaram ligados. */
    static int aplicarPerfil(Context c, int k) {
        List<String> on = new ArrayList<>();
        for (String s : k == 0 ? QUIETA : k == 1 ? EQUILIBRADA : new String[0]) on.add(s);
        SharedPreferences.Editor e = prefs(c).edit();
        for (String[] r : LISTA) e.putBoolean(r[0], k == 2 || on.contains(r[0]));
        e.putInt("perfil_k", k);
        e.apply();
        return quantosLigados(c);
    }

    // ---------------------------------------------------------------- assuntos

    private static final Pattern DINHEIRO = Pattern.compile("r\\$\\s?\\d|\\b(pix|transfer\\w*|boleto|dinheiro|pagament\\w*|pagar|fatura|deposit\\w*|emprestimo|cartao|conta bancaria|cobranca|reais)\\b");
    private static final Pattern SENHA = Pattern.compile("\\b(senha|codigo|token|cvv|cpf|verificacao|autenticacao)\\b");
    private static final Pattern ENDERECO = Pattern.compile("\\b(endereco|cep|onde voce mora|onde mora|manda a localizacao|sua localizacao)\\b");
    private static final Pattern URGENTE = Pattern.compile("\\b(urgente|urgencia|socorro|emergencia|hospital|acidente|ambulancia|passando mal|internad\\w*|pronto socorro|me ajuda|preciso de ajuda)\\b");

    static boolean dinheiro(String t) { return DINHEIRO.matcher(Acoes.simples(t)).find(); }
    static boolean senhaOuCodigo(String t) { return SENHA.matcher(Acoes.simples(t)).find(); }
    static boolean endereco(String t) { return ENDERECO.matcher(Acoes.simples(t)).find(); }
    static boolean urgente(String t) { return URGENTE.matcher(Acoes.simples(t)).find(); }
    /** Dinheiro, endereço ou senha: nada responde sozinho. */
    static boolean delicado(String t) { return dinheiro(t) || endereco(t) || senhaOuCodigo(t); }
    /** Dinheiro, saúde, urgência ou código: sempre pergunta. */
    static boolean prioritario(String t) { return dinheiro(t) || senhaOuCodigo(t) || urgente(t); }

    // ---------------------------------------------------------------- a mensagem da notificação

    /** O texto de tudo que a notificação mostra (para procurar assuntos). */
    static String tudo(StatusBarNotification s) {
        String[] tt = ChegouActivity.textos(s);
        return tt[0] + "\n" + tt[1] + "\n" + tt[2];
    }

    /** Conversa = app mais título. */
    static String conversa(StatusBarNotification s) { return s.getPackageName() + "|" + ChegouActivity.textos(s)[0].trim(); }

    private static Bundle ultimaDoBloco(StatusBarNotification s) {
        Bundle e = s.getNotification().extras;
        if (e == null) return null;
        Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms == null || ms.length == 0 || !(ms[ms.length - 1] instanceof Bundle)) return null;
        return (Bundle) ms[ms.length - 1];
    }

    /** Texto da última mensagem mais o horário dela: muda quando chega mensagem nova, não quando o app só repete o aviso. */
    static String assinatura(StatusBarNotification s) {
        Bundle m = ultimaDoBloco(s);
        long t = m != null && m.containsKey("time") ? m.getLong("time") : s.getNotification().when;
        return conversa(s) + "|" + Perguntador.ultimaMensagem(s) + "|" + t;
    }

    /** A última mensagem é sua? No estilo de conversa das notificações, mensagem sua vem sem remetente e as de outros com nome. */
    static boolean ultimaEhPropria(StatusBarNotification s) {
        Bundle e = s.getNotification().extras;
        if (e == null) return false;
        Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms == null || ms.length == 0 || !(ms[ms.length - 1] instanceof Bundle)) return false;
        Bundle u = (Bundle) ms[ms.length - 1];
        CharSequence quem = u.getCharSequence("sender");
        if (quem != null) {
            String q = Acoes.simples(quem.toString());
            return q.equals("voce") || q.equals("you") || q.equals("eu") || q.equals("me");
        }
        if (u.getParcelable("sender_person") != null) return false;
        for (Parcelable p : ms) if (p instanceof Bundle && ((Bundle) p).getCharSequence("sender") != null) return true; // alguém aparece com nome; sem nome é você
        return false;
    }

    private static final Pattern SO_RISO_OU_OK = Pattern.compile("^(ok+|okay|blz|beleza|certo|show|valeu|vlw|obrigad[oa]|obg|kkk+|k+|rs+|haha+|hehe+|tá|ta|tmj|uhum|aham|boa|top)[!. ]*$");

    /** Mensagem que só tem emoji, figurinha, risada ou "ok": não vale chamar a IA. */
    static boolean atalhoSemIA(StatusBarNotification s) {
        String u = Perguntador.ultimaMensagem(s).trim();
        if (u.isEmpty()) return true;
        String t = Acoes.simples(u);
        if (t.contains("figurinha") || t.contains("sticker")) return true;
        if (SO_RISO_OU_OK.matcher(t).matches()) return true;
        // só símbolos, emoji e pontuação (nenhuma letra nem número)
        for (int i = 0; i < u.length(); ) {
            int cp = u.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    // ---------------------------------------------------------------- memória curta (por conversa)

    private static final Map<String, String> perguntadas = new HashMap<>();
    private static final Map<String, List<Long>> avisos = new HashMap<>();

    static synchronized boolean jaPerguntou(String conv, String sig) { return sig.equals(perguntadas.get(conv)); }
    static synchronized void marcarPerguntada(String conv, String sig) { perguntadas.put(conv, sig); }

    /** Depois de você mandar uma resposta pelo Lançador: essa conversa fica como respondida. */
    static void marcarRespondida(StatusBarNotification s) {
        if (s != null) marcarPerguntada(conversa(s), assinatura(s));
    }

    /** Freios: no máximo um aviso por conversa a cada 5 minutos e 6 por hora no total. */
    static synchronized boolean freioPermite(String conv) {
        long agora = System.currentTimeMillis();
        List<Long> da = avisos.get(conv);
        if (da != null && !da.isEmpty() && agora - da.get(da.size() - 1) < 5 * 60000L) return false;
        int naHora = 0;
        for (List<Long> l : avisos.values()) for (long t : l) if (agora - t < 3600000L) naHora++;
        return naHora < 6;
    }
    static synchronized void registrarAviso(String conv) {
        List<Long> l = avisos.get(conv);
        if (l == null) { l = new ArrayList<>(); avisos.put(conv, l); }
        long agora = System.currentTimeMillis();
        l.add(agora);
        while (l.size() > 12 || (!l.isEmpty() && agora - l.get(0) > 3600000L)) l.remove(0);
    }

    // ---------------------------------------------------------------- momento

    /** Não perturbe ligado, ou o celular no silencioso ou só vibrando. */
    static boolean momentoCalmo(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL) return true;
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            return am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
        } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- contatos já vistos (para o alerta de contato novo)

    private static Set<String> conhecidos;

    /** Primeira vez que esta conversa aparece? Guarda para a próxima. */
    static synchronized boolean contatoNovo(Context c, String conv) {
        if (conhecidos == null) {
            conhecidos = new HashSet<>();
            try {
                JSONArray a = new JSONArray(prefs(c).getString("conhecidos", "[]"));
                for (int i = 0; i < a.length(); i++) conhecidos.add(a.optString(i));
            } catch (Exception e) { /* começa vazio */ }
        }
        if (conhecidos.contains(conv)) return false;
        conhecidos.add(conv);
        if (conhecidos.size() > 400) { conhecidos.clear(); conhecidos.add(conv); }
        prefs(c).edit().putString("conhecidos", new JSONArray(conhecidos).toString()).apply();
        return true;
    }

    // ---------------------------------------------------------------- o que ela deixou passar

    private static String ultimaAnotada = "";

    /** Anota uma mensagem que ficou sem aviso. Guarda as 30 últimas. */
    static synchronized void passou(Context c, StatusBarNotification s, String motivo) {
        Painel.contar(c, "passou");
        if (!ligado(c, "passou") || s == null) return;
        try {
            String sig = assinatura(s) + "|" + motivo;
            if (sig.equals(ultimaAnotada)) return;
            ultimaAnotada = sig;
            String[] tt = ChegouActivity.textos(s);
            String u = Perguntador.ultimaMensagem(s);
            JSONObject o = new JSONObject().put("t", System.currentTimeMillis()).put("quem", tt[0].trim())
                    .put("txt", u.length() > 140 ? u.substring(0, 140) : u).put("motivo", motivo);
            JSONArray velha = new JSONArray(prefs(c).getString("passou", "[]"));
            JSONArray nova = new JSONArray().put(o);
            for (int i = 0; i < velha.length() && nova.length() < 30; i++) nova.put(velha.get(i));
            prefs(c).edit().putString("passou", nova.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    /** As anotações, da mais nova para a mais velha: {quando, quem, texto, motivo}. */
    static List<String[]> listaPassou(Context c) {
        List<String[]> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("passou", "[]"));
            java.text.DateFormat f = new java.text.SimpleDateFormat("dd/MM 'às' HH:mm", new java.util.Locale("pt", "BR"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new String[]{f.format(new java.util.Date(o.optLong("t"))), o.optString("quem"), o.optString("txt"), o.optString("motivo")});
            }
        } catch (Exception e) { /* nada */ }
        return l;
    }

    static void limparPassou(Context c) { prefs(c).edit().remove("passou").apply(); ultimaAnotada = ""; }

    // ---------------------------------------------------------------- nunca responder sozinha

    /**
     * O Avisos chama antes das respostas automáticas. Se a mensagem fala de dinheiro, endereço ou senha e alguma forma de
     * responder sozinho está ligada, devolve true: nada responde por você e a mensagem fica anotada.
     */
    static boolean naoResponderSozinha(Context c, StatusBarNotification s) {
        if (!ligado(c, "sozinha") || !Avisos.conta(s)) return false;
        if (RespostasActivity.ligados(c).isEmpty()) return false;
        if (!delicado(tudo(s))) return false;
        passou(c, s, "falava de dinheiro, endereço ou senha, então não respondi sozinha");
        return true;
    }
}
