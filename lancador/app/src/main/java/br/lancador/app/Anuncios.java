package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Notificações inteligentes (1.5):
 *  - com fone: o Lançador fala as mensagens que chegam (o leitor de tela só fala o que está em foco);
 *  - pessoas importantes: as mensagens delas são faladas sempre, com uma vibração diferente;
 *  - golpe: mensagem com cara de golpe (Pix, link, "sua conta foi bloqueada") passa pela IA, que avisa;
 *  - quem está ligando: fala o nome quando o telefone toca;
 *  - guarda as últimas mensagens (só no celular) para resumir uma conversa ou um grupo depois.
 */
final class Anuncios {
    private Anuncios() {}

    private static final Handler H = new Handler(Looper.getMainLooper());
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("anuncios", Context.MODE_PRIVATE); }
    static boolean comFone(Context c) { return prefs(c).getBoolean("fone", false); }
    static boolean golpe(Context c) { return prefs(c).getBoolean("golpe", false); }
    static boolean chamadaLigada(Context c) { return prefs(c).getBoolean("chamada", false); }
    static boolean soImportantes(Context c) { return prefs(c).getBoolean("so_importantes", false); }

    private static final Pattern SUSPEITO = Pattern.compile(
            "(pix|http|www\\.|\\.com|bit\\.ly|link|senha|c[oó]digo|token|banco|conta|cart[aã]o|pr[eê]mio|ganhou|sorteio|urgente|bloquead|suspens|"
                    + "clique|boleto|r\\$|transfer|empr[eé]stimo|d[ií]vida|regulariz|receita federal|cpf|serasa|entrega|taxa|encomenda|whatsapp novo|n[uú]mero novo)",
            Pattern.CASE_INSENSITIVE);

    static List<String> importantes(Context c) {
        List<String> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString("importantes", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getString(k)); } catch (Exception e) { /* nada */ }
        return l;
    }

    static void salvarImportantes(Context c, List<String> l) {
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        prefs(c).edit().putString("importantes", a.toString()).apply();
    }

    static boolean eImportante(Context c, String titulo) {
        String t = Acoes.simples(titulo);
        if (t.isEmpty()) return false;
        for (String s : importantes(c)) { String x = Acoes.simples(s); if (!x.isEmpty() && t.contains(x)) return true; }
        return false;
    }

    private static String nomeDoApp(Context c, String p) {
        PackageManager pm = c.getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(); } catch (Exception e) { return p; }
    }

    /** Chamado pelo Avisos a cada notificação nova. */
    static void aoNotificar(Context c, StatusBarNotification s) {
        if (!Avisos.conta(s)) return;
        // 1.9: avisos do Atendente (pedido novo, comprovante, WhatsApp desconectado): falados sempre, se ligado
        String doAtendente = AtendenteApp.aviso(s);
        if (doAtendente != null) { if (AtendenteApp.falarAvisos(c)) Fala.falar(c, doAtendente); return; }
        Notification n = s.getNotification();
        if (n.category != null && (n.category.equals(Notification.CATEGORY_PROGRESS) || n.category.equals(Notification.CATEGORY_SERVICE)
                || n.category.equals(Notification.CATEGORY_TRANSPORT) || n.category.equals(Notification.CATEGORY_CALL))) return;
        String[] tt = ChegouActivity.textos(s);
        if (tt[0].isEmpty() && tt[1].isEmpty()) return;
        String app = nomeDoApp(c, s.getPackageName());
        String ultima = tt[1].isEmpty() ? tt[2] : tt[1];
        guardar(c, app, tt[0], ultima);

        boolean vip = eImportante(c, tt[0]);
        if (vip) vibrarImportante(c);
        // 1.6: com o "quer responder?", quem conta é a assistente
        if (!Perguntador.pausado(c) && !Perguntador.vaiCuidar(c, s) && ((comFone(c) && Fala.comFone(c) && (!soImportantes(c) || vip)) || (vip && prefs(c).getBoolean("importantes_sempre", true)))) {
            String f = (vip ? "Importante. " : "") + app + ". " + (tt[0].isEmpty() ? "" : tt[0] + ": ") + (ultima.length() > 220 ? ultima.substring(0, 220) + "…" : ultima);
            Fala.falar(c, f);
        }
        if (!Perguntador.pausado(c) && golpe(c) && !IA.chave(c).isEmpty() && SUSPEITO.matcher(tt[0] + " " + tt[2]).find()) verificarGolpe(c, app, tt[0], tt[2]);
    }

    private static void vibrarImportante(Context c) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createWaveform(new long[]{0, 120, 90, 120, 90, 300}, -1));
        } catch (Exception e) { /* nada */ }
    }

    static final String INSTR_GOLPE = "Você protege uma pessoa cega de golpes, em português do Brasil. Recebe uma mensagem que chegou no celular. "
            + "Responda SÓ com JSON: {\"golpe\":true ou false,\"certeza\":\"alta|media|baixa\",\"motivo\":\"frase curta\"}. "
            + "Golpe comum: pedido de Pix ou dinheiro com urgência, número novo de parente, link para 'regularizar' conta, CPF, entrega, prêmio, "
            + "código de verificação pedido por alguém, falso banco ou falsa central. Mensagens normais de amigos, propaganda comum e avisos reais do banco sem link não são golpe.";

    private static void verificarGolpe(Context c, String app, String de, String texto) {
        new Thread(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add("App: " + app + "\nDe: " + de + "\nMensagem: " + texto);
                JSONObject o = ModoIA.json(IA.perguntar(c, partes, INSTR_GOLPE));
                if (!o.optBoolean("golpe") || "baixa".equals(o.optString("certeza"))) return;
                String aviso = "Cuidado: a mensagem de " + (de.isEmpty() ? app : de) + " parece golpe. " + o.optString("motivo");
                Fala.falar(c, aviso);
                avisar(c, "Cuidado: pode ser golpe", aviso);
            } catch (Exception e) { /* calado */ }
        }).start();
    }

    static void avisar(Context c, String titulo, String texto) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (android.os.Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("avisos_ia") == null)
            nm.createNotificationChannel(new NotificationChannel("avisos_ia", "Avisos da IA (golpes)", NotificationManager.IMPORTANCE_HIGH));
        Notification.Builder b = new Notification.Builder(c, "avisos_ia").setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(titulo).setContentText(texto).setStyle(new Notification.BigTextStyle().bigText(texto)).setAutoCancel(true);
        android.graphics.Bitmap cara = Avatar.paraNotificacao(c, Avatar.ASSUSTADA); // golpe/urgente: cara assustada
        if (cara != null) b.setLargeIcon(cara);
        try { nm.notify((int) (System.currentTimeMillis() & 0xffffff), b.build()); } catch (Exception e) { /* sem permissão */ }
    }

    /** Quem está ligando (o Gatilhos chama quando o telefone toca). */
    static void chamada(Context c, String quem) {
        if (!chamadaLigada(c)) return;
        H.postDelayed(() -> Fala.falar(c, "Ligação de " + quem, true), 1200);
        H.postDelayed(() -> Fala.falar(c, "Ligação de " + quem), 9000);
    }

    // ---------------------------------------------------------------- Histórico das conversas (só no celular)

    private static synchronized void guardar(Context c, String app, String quem, String texto) {
        if (texto == null || texto.isEmpty()) return;
        SharedPreferences p = c.getSharedPreferences("conversas", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString("lista", "[]"));
            // a mesma mensagem chega várias vezes (a notificação é atualizada): não repete
            for (int k = Math.max(0, a.length() - 15); k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                if (o.optString("quem").equals(quem) && o.optString("texto").equals(texto)) return;
            }
            a.put(new JSONObject().put("app", app).put("quem", quem).put("texto", texto).put("quando", System.currentTimeMillis()));
            JSONArray b = new JSONArray();
            for (int k = Math.max(0, a.length() - 400); k < a.length(); k++) b.put(a.get(k));
            p.edit().putString("lista", b.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    static void apagarHistorico(Context c) { c.getSharedPreferences("conversas", Context.MODE_PRIVATE).edit().clear().apply(); }

    static final String INSTR_CONVERSA = "Resuma a conversa para uma pessoa cega, em português do Brasil, em até 5 frases curtas: "
            + "o assunto, o que pediram ou combinaram, e se alguém espera resposta dela. Diga quem falou o quê quando for importante. Não suponha o gênero de quem lê.";

    /** Resume as mensagens que chegaram de uma pessoa ou grupo. Chamar fora da linha principal. */
    static String resumirConversa(Context c, String nome) throws Exception {
        String alvo = Acoes.simples(nome);
        StringBuilder s = new StringBuilder();
        int n = 0;
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("conversas", Context.MODE_PRIVATE).getString("lista", "[]"));
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                if (!alvo.isEmpty() && !Acoes.simples(o.optString("quem")).contains(alvo)) continue;
                s.append(android.text.format.DateFormat.format("dd/MM HH:mm", o.optLong("quando"))).append(' ').append(o.optString("quem")).append(": ").append(o.optString("texto")).append('\n');
                n++;
            }
        } catch (Exception e) { /* nada */ }
        // e o que ainda está nas notificações (conversas mostram as últimas mensagens)
        for (StatusBarNotification x : Avisos.lista()) {
            String[] tt = ChegouActivity.textos(x);
            if (!alvo.isEmpty() && !Acoes.simples(tt[0]).contains(alvo)) continue;
            s.append(tt[0]).append(":\n").append(tt[2]).append('\n');
            n++;
        }
        if (n == 0) return "Não achei mensagens de " + nome + ". Só leio as que chegaram como notificação depois que o acesso às notificações foi ligado.";
        if (!IA.temTexto(c)) return "Falta a chave da IA para resumir.";
        String t = s.length() > 15000 ? s.substring(s.length() - 15000) : s.toString();
        List<Object> partes = new ArrayList<>();
        partes.add("Conversa com " + nome + ":\n" + t);
        return IA.perguntar(c, partes, INSTR_CONVERSA).trim();
    }
}
