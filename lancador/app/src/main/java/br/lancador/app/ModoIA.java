package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Funções de IA que trabalham sozinhas (1.4). Cada uma tem o seu interruptor em Configurações, IA e assistente,
 * e todas começam desligadas: mandam textos ou imagens para o Groq ou o Gemini, com a chave da própria pessoa.
 * As descrições ficam guardadas no celular, para não gastar a IA duas vezes com a mesma coisa.
 */
final class ModoIA {
    private ModoIA() {}

    static final String ICONES = "ia_icones", RESUMO = "ia_resumo", RESPOSTAS = "ia_respostas", ARQUIVOS = "ia_arquivos",
            DESBLOQUEAR = "ia_desbloquear", SACUDIR = "ia_sacudir";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("modo_ia", Context.MODE_PRIVATE); }
    static boolean ligado(Context c, String qual) { return prefs(c).getBoolean(qual, false) && !IA.chave(c).isEmpty(); }
    static boolean marcado(Context c, String qual) { return prefs(c).getBoolean(qual, false); }
    static void marcar(Context c, String qual, boolean v) { prefs(c).edit().putBoolean(qual, v).apply(); }

    /** Wi-Fi (ou rede sem cobrança): o que a IA faz sozinha em lote só roda assim. */
    static boolean redeLivre(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Descrições de ícones

    private static SharedPreferences icones(Context c) { return c.getSharedPreferences("ia_icones_feitos", Context.MODE_PRIVATE); }
    static String descricaoDoIcone(Context c, String comp) { return comp == null ? "" : icones(c).getString(comp, ""); }

    static final String INSTR_ICONE = "Você ajuda uma pessoa cega a conhecer os apps do celular, em português do Brasil. "
            + "Recebe o ícone de um app, o nome e o pacote. Responda em no máximo duas frases curtas, sem repetir o nome do app: "
            + "primeiro o desenho do ícone (formas e cores principais); depois, para que o app serve. Sem listas, sem markdown.";

    /** Pede a descrição de um ícone (fora da linha principal) e guarda. */
    static String descreverIcone(Context c, String comp, String nome, Drawable icone) throws Exception {
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(0xFFFFFFFF);
        icone.setBounds(0, 0, 192, 192);
        icone.draw(cv);
        List<Object> partes = new ArrayList<>();
        partes.add(b);
        partes.add("App: " + nome + ". Pacote: " + comp.split("/")[0] + ".");
        String t = IA.perguntar(c, partes, INSTR_ICONE).trim().replace("\n", " ");
        if (!t.isEmpty()) icones(c).edit().putString(comp, t).apply();
        return t;
    }

    static void esquecerIcones(Context c) { icones(c).edit().clear().apply(); }
    static int quantosIcones(Context c) { return icones(c).getAll().size(); }

    // ---------------------------------------------------------------- Notificações: resumo e respostas

    static final String INSTR_RESUMO = "Você resume notificações do celular para uma pessoa cega, em português do Brasil, para ouvir no leitor de tela. "
            + "Agrupe por app e por pessoa, diga primeiro o que parece importante ou urgente (mensagens de pessoas, banco, entregas, códigos), "
            + "e junte o que é propaganda ou aviso automático numa frase no fim. Frases curtas, sem markdown, sem listas com símbolos. No máximo 8 frases.";

    static String textoDasNotificacoes(Context c, List<StatusBarNotification> l) {
        StringBuilder s = new StringBuilder();
        android.content.pm.PackageManager pm = c.getPackageManager();
        int n = 0;
        for (StatusBarNotification x : l) {
            if (n++ >= 40) break;
            String app;
            try { app = pm.getApplicationLabel(pm.getApplicationInfo(x.getPackageName(), 0)).toString(); } catch (Exception e) { app = x.getPackageName(); }
            String[] tt = ChegouActivity.textos(x);
            String corpo = tt[2].isEmpty() ? tt[1] : tt[2];
            if (corpo.length() > 600) corpo = corpo.substring(0, 600) + "…";
            s.append("- ").append(app).append(tt[0].isEmpty() ? "" : " (" + tt[0] + ")").append(": ").append(corpo.replace('\n', ' ')).append('\n');
        }
        return s.toString();
    }

    static String resumir(Context c, List<StatusBarNotification> l) throws Exception {
        if (l.isEmpty()) return "Nenhuma notificação.";
        List<Object> partes = new ArrayList<>();
        partes.add("Notificações de agora:\n" + textoDasNotificacoes(c, l));
        return IA.perguntar(c, partes, INSTR_RESUMO).trim();
    }

    static final String INSTR_RESPOSTAS = "Você sugere respostas curtas para uma mensagem recebida, em português do Brasil, no tom de quem conversa com a pessoa. "
            + "Responda só com um JSON: {\"respostas\":[\"...\",\"...\",\"...\"]}, três respostas diferentes (uma positiva, uma negativa ou de adiar, uma pergunta ou neutra), "
            + "cada uma com até 15 palavras. Não suponha o gênero de quem responde.";

    static List<String> sugerirRespostas(Context c, String deQuem, String conversa) throws Exception {
        List<Object> partes = new ArrayList<>();
        partes.add("Conversa com " + deQuem + ":\n" + conversa);
        JSONObject o = json(IA.perguntar(c, partes, INSTR_RESPOSTAS));
        List<String> r = new ArrayList<>();
        JSONArray a = o.optJSONArray("respostas");
        if (a != null) for (int k = 0; k < a.length(); k++) if (!a.optString(k).trim().isEmpty()) r.add(a.optString(k).trim());
        return r;
    }

    // ---------------------------------------------------------------- Arquivos: descrição de imagens

    private static SharedPreferences arquivos(Context c) { return c.getSharedPreferences("ia_arquivos_feitos", Context.MODE_PRIVATE); }
    static String descricaoDoArquivo(Context c, java.io.File f) { return arquivos(c).getString(chaveArquivo(f), ""); }
    private static String chaveArquivo(java.io.File f) { return f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified(); }

    static final String INSTR_ARQUIVO = "Descreva esta imagem para uma pessoa cega, em português do Brasil, em UMA frase curta (até 15 palavras), "
            + "começando pelo mais importante. Se for print de tela ou documento, diga de que é e o assunto. Sem markdown.";

    static boolean eImagem(java.io.File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".heic") || n.endsWith(".gif");
    }

    static String descreverArquivo(Context c, java.io.File f) throws Exception {
        Bitmap b = IA.imagem(c, android.net.Uri.fromFile(f), 1024);
        List<Object> partes = new ArrayList<>();
        partes.add(b);
        partes.add("Descreva.");
        String t = IA.perguntar(c, partes, INSTR_ARQUIVO).trim().replace("\n", " ");
        if (!t.isEmpty()) arquivos(c).edit().putString(chaveArquivo(f), t).apply();
        return t;
    }

    /** Nome de arquivo a partir da descrição: curto, sem acentos estranhos nem barras. */
    static String nomePelaDescricao(String desc, String extensao) {
        String n = desc.replaceAll("[\\\\/:*?\"<>|\\n\\r]", " ").replaceAll("\\s+", " ").trim();
        if (n.endsWith(".")) n = n.substring(0, n.length() - 1);
        if (n.length() > 60) { n = n.substring(0, 60); int e = n.lastIndexOf(' '); if (e > 30) n = n.substring(0, e); }
        return n + extensao;
    }

    // ---------------------------------------------------------------- Resumo ao desbloquear

    static final String INSTR_DIA = "Você dá um resumo falado e curto para uma pessoa cega que acabou de desbloquear o celular, em português do Brasil. "
            + "Junte, em no máximo 5 frases, a hora, o tempo, os compromissos e as notificações importantes (pessoas primeiro; propaganda, ignore). "
            + "Sem markdown, sem cumprimentos longos.";

    static String resumoDoDia(Context c) throws Exception {
        StringBuilder s = new StringBuilder();
        s.append("Agora: ").append(android.text.format.DateFormat.format("EEEE, d 'de' MMMM, HH:mm", System.currentTimeMillis())).append('\n');
        try { String t = Widgets.tempoGuardado(c); if (!t.isEmpty()) s.append("Tempo: ").append(t).append('\n'); } catch (Throwable e) { /* nada */ }
        try { String a = Widgets.temAgenda(c) ? Widgets.agenda(c) : ""; if (!a.isEmpty()) s.append("Agenda: ").append(a).append('\n'); } catch (Throwable e) { /* nada */ }
        s.append("Bateria: ").append(Widgets.bateria(c, false)).append('\n');
        List<StatusBarNotification> l = Avisos.lista();
        s.append(l.isEmpty() ? "Sem notificações.\n" : "Notificações:\n" + textoDasNotificacoes(c, l));
        List<Object> partes = new ArrayList<>();
        partes.add(s.toString());
        return IA.perguntar(c, partes, INSTR_DIA).trim();
    }

    // ---------------------------------------------------------------- JSON vindo da IA

    /** Acha o primeiro objeto JSON na resposta (a IA às vezes põe ```json em volta). */
    static JSONObject json(String t) throws Exception {
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) throw new Exception("a IA não mandou o formato esperado");
        return new JSONObject(t.substring(a, b + 1));
    }
}
