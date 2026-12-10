package br.lancador.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.service.notification.StatusBarNotification;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Atendimento (1.7): responde os clientes no WhatsApp (e no WhatsApp Business) pela própria notificação, como uma
 * secretária. Responde com mensagens prontas (palavras-chave e menu com números), com a IA (Gemini, Groq ou o modelo
 * local) ou com os dois: as prontas primeiro e a IA no resto. Conhece a ficha do negócio (serviços, valores, Pix, como
 * funciona), oferece só os horários livres da agenda do celular e marca a consulta sozinho ou depois de perguntar.
 * Nunca responde grupos nem os contatos pessoais. Quando a pessoa responde uma conversa por conta própria, aquela
 * conversa fica pausada por algumas horas (a pessoa assumiu).
 */
final class Atendimento {
    private Atendimento() {}

    static final String[] APPS = {"com.whatsapp", "com.whatsapp.w4b"};
    static final String[] QUEM = {"desconhecidos", "todos", "lista"};
    static final String[] NOMES_QUEM = {"Só quem não está nos meus contatos (e os da lista de clientes)",
            "Todo mundo, menos os contatos pessoais", "Só os da lista de clientes"};
    static final String[] MODOS = {"ambos", "prontas", "ia"};
    static final String[] NOMES_MODOS = {"Mensagens prontas e IA (as prontas primeiro, a IA no resto)", "Só mensagens prontas", "Só a IA"};
    static final String[] MARCAR = {"perguntar", "sozinho", "nao"};
    static final String[] NOMES_MARCAR = {"Marca depois que eu confirmar", "Marca sozinho na agenda", "Não marca: só conta os horários livres"};

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<String, Runnable> esperando = new HashMap<>();
    /** A ação de responder mais recente de cada conversa (vale mesmo depois de a notificação sumir, enquanto o app vive). */
    private static final Map<String, Notification.Action> respostas = new HashMap<>();
    private static final Map<String, List<Long>> enviadas = new HashMap<>();
    private static final Set<String> mandeiAgora = new HashSet<>();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("atendimento", Context.MODE_PRIVATE); }
    static boolean ligado(Context c) { return prefs(c).getBoolean("ligado", false); }
    static String quem(Context c) { return prefs(c).getString("quem", "desconhecidos"); }
    static String modo(Context c) { return prefs(c).getString("modo", "ambos"); }
    static String marcar(Context c) { return prefs(c).getString("marcar", "perguntar"); }
    static String s(Context c, String k) { return prefs(c).getString(k, padrao(k)); }

    static String padrao(String k) {
        switch (k) {
            case "assinatura": return "";
            case "negocio": return "Consultas de tarot";
            case "servicos": return "Tiragem de 3 cartas: R$ 30\nConsulta completa (1 hora): R$ 90";
            case "pix": return "";
            case "como": return "As consultas são feitas por aqui mesmo, por mensagem ou chamada de vídeo. O pagamento é adiantado, pelo Pix.";
            case "tom": return "acolhedor, gentil e profissional";
            case "boas_vindas": return "Olá, {nome}! Que bom ter você aqui. Responda com o número do que precisa:\n{menu}\nOu escreva a sua dúvida.";
            case "nao_sei": return "Recebi sua mensagem! Já já te respondo.";
            case "pessoais": return "";
            case "clientes": return "";
            case "dias": return "2,3,4,5,6";
            case "inicio": return "09:00";
            case "fim": return "18:00";
            case "duracao": return "60";
            case "antecedencia": return "2";
            case "dias_frente": return "7";
            case "pausa": return "12";
            default: return "";
        }
    }

    // ---------------------------------------------------------------- Mensagens prontas

    static JSONArray prontas(Context c) {
        try {
            String j = prefs(c).getString("prontas", null);
            if (j != null) return new JSONArray(j);
            JSONArray a = new JSONArray();
            a.put(pronta("Valores e serviços", "valor, valores, preço, preco, quanto, custa, serviço, servicos, tabela", "{servicos}"));
            a.put(pronta("Horários livres", "horário, horario, agenda, agendar, marcar, vaga, disponível, disponivel, quando", "Os horários livres são:\n{horarios}\nQual fica melhor para você?"));
            a.put(pronta("Pix e pagamento", "pix, pagar, pagamento, chave, transferência, transferencia", "O Pix é {pix}. Depois de pagar, mande o comprovante aqui, por favor."));
            a.put(pronta("Como funciona", "como funciona, online, chamada, vídeo, video, presencial, onde", "{como}"));
            return a;
        } catch (Exception e) { return new JSONArray(); }
    }
    static JSONObject pronta(String nome, String palavras, String texto) {
        JSONObject o = new JSONObject();
        try { o.put("nome", nome); o.put("palavras", palavras); o.put("texto", texto); } catch (Exception e) { /* nada */ }
        return o;
    }
    static void salvarProntas(Context c, JSONArray a) { prefs(c).edit().putString("prontas", a.toString()).apply(); }

    static String menu(Context c) {
        JSONArray p = prontas(c);
        StringBuilder m = new StringBuilder();
        for (int k = 0; k < p.length(); k++) m.append(m.length() > 0 ? "\n" : "").append(k + 1).append(" - ").append(p.optJSONObject(k).optString("nome"));
        return m.toString();
    }

    /** Troca {nome}, {servicos}, {pix}, {horarios}, {como}, {menu}, {assinatura} pelo que vale agora. */
    static String preencher(Context c, String t, String contato) {
        if (t.contains("{horarios}")) {
            List<Long> l = livres(c, 6);
            StringBuilder h = new StringBuilder();
            for (long x : l) h.append(h.length() > 0 ? "\n" : "").append("• ").append(quando(x));
            t = t.replace("{horarios}", h.length() > 0 ? h.toString() : "no momento a agenda está cheia, mas já te aviso quando abrir uma vaga");
        }
        String pix = s(c, "pix");
        return t.replace("{nome}", primeiroNome(contato)).replace("{servicos}", s(c, "servicos")).replace("{pix}", pix.isEmpty() ? "(a chave Pix ainda não foi escrita)" : pix)
                .replace("{como}", s(c, "como")).replace("{menu}", menu(c)).replace("{assinatura}", s(c, "assinatura")).trim();
    }

    static String primeiroNome(String contato) {
        String n = contato.replace("~", "").trim();
        if (pareceNumero(n) || n.isEmpty()) return "";
        int i = n.indexOf(' ');
        return i > 0 ? n.substring(0, i) : n;
    }

    static String semAcento(String t) {
        return Normalizer.normalize(t.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** A pronta que serve para a mensagem: o número do menu, ou uma palavra-chave (só em mensagens curtas, se a IA estiver junto). */
    static JSONObject acharPronta(Context c, String msg, boolean soCurtas) {
        JSONArray p = prontas(c);
        String m = semAcento(msg).replaceAll("[^a-z0-9 ]", " ").trim().replaceAll("\\s+", " ");
        if (m.matches("\\d{1,2}")) {
            int k = Integer.parseInt(m) - 1;
            return k >= 0 && k < p.length() ? p.optJSONObject(k) : null;
        }
        if (soCurtas && m.split(" ").length > 7) return null;
        String com = " " + m + " ";
        for (int k = 0; k < p.length(); k++) {
            for (String pal : p.optJSONObject(k).optString("palavras").split(",")) {
                String w = semAcento(pal).replaceAll("[^a-z0-9 ]", " ").trim();
                if (!w.isEmpty() && com.contains(" " + w + " ")) return p.optJSONObject(k);
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- Quem atender

    static boolean pareceNumero(String t) {
        String d = t.replaceAll("[^0-9]", "");
        return d.length() >= 8 && t.replaceAll("[0-9+()\\-\\s.]", "").isEmpty();
    }

    static boolean naLista(Context c, String chave, String contato) {
        String n = semAcento(contato.replace("~", "")).trim();
        String dn = contato.replaceAll("[^0-9]", "");
        for (String l : s(c, chave).split("\n")) {
            String x = semAcento(l).trim();
            if (x.isEmpty()) continue;
            if (x.equals(n)) return true;
            String dx = l.replaceAll("[^0-9]", "");
            if (dx.length() >= 8 && dn.length() >= 8 && (dn.endsWith(dx) || dx.endsWith(dn))) return true;
        }
        return false;
    }

    /** O contato está salvo na agenda de contatos do celular? Sem permissão: só os números soltos contam como desconhecidos. */
    static boolean salvo(Context c, String contato) {
        String n = contato.trim();
        if (n.startsWith("~")) return false;
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return !pareceNumero(n);
        try {
            if (pareceNumero(n)) {
                Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(n));
                try (Cursor cu = c.getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup._ID}, null, null, null)) { return cu != null && cu.moveToFirst(); }
            }
            try (Cursor cu = c.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI, new String[]{ContactsContract.Contacts._ID},
                    ContactsContract.Contacts.DISPLAY_NAME + " = ?", new String[]{n}, null)) { return cu != null && cu.moveToFirst(); }
        } catch (Exception e) { return !pareceNumero(n); }
    }

    static boolean podeAtender(Context c, String contato) {
        if (contato.isEmpty() || naLista(c, "pessoais", contato)) return false;
        if (naLista(c, "clientes", contato)) return true;
        switch (quem(c)) {
            case "todos": return true;
            case "lista": return false;
            default: return !salvo(c, contato);
        }
    }

    // ---------------------------------------------------------------- Pausa (a pessoa assumiu a conversa)

    static String chaveContato(String contato) { return semAcento(contato).replaceAll("[^a-z0-9]", ""); }

    static boolean pausado(Context c, String contato) {
        if (prefs(c).getLong("tudo_pausado", 0) > System.currentTimeMillis()) return true;
        return prefs(c).getLong("pausa_" + chaveContato(contato), 0) > System.currentTimeMillis();
    }

    static void pausar(Context c, String contato, double horas) {
        prefs(c).edit().putLong("pausa_" + chaveContato(contato), System.currentTimeMillis() + Math.round(horas * 3600000))
                .putString("nome_" + chaveContato(contato), contato).apply();
    }

    static void retomar(Context c, String contato) { prefs(c).edit().remove("pausa_" + chaveContato(contato)).apply(); }

    static double horasDePausa(Context c) {
        try { return Math.max(0.5, Double.parseDouble(s(c, "pausa").replace(',', '.'))); } catch (Exception e) { return 12; }
    }

    /** Conversas pausadas agora: nome e até quando. */
    static List<Object[]> pausados(Context c) {
        List<Object[]> l = new ArrayList<>();
        long agora = System.currentTimeMillis();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (!e.getKey().startsWith("pausa_") || !(e.getValue() instanceof Long) || (Long) e.getValue() < agora) continue;
            String k = e.getKey().substring(6);
            l.add(new Object[]{prefs(c).getString("nome_" + k, k), e.getValue()});
        }
        return l;
    }

    /** A conversa com este contato está aberta no WhatsApp agora (a pessoa está atendendo)? */
    private static boolean conversaAberta(String pacote, String contato) {
        Ajudante aj = Ajudante.ativo;
        if (aj == null || !Ajudante.faz(aj, "whatsapp") || !pacote.equals(aj.appDaFrente())) return false;
        try {
            AccessibilityNodeInfo r = aj.raizDoApp();
            if (r == null) return false;
            List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId(pacote + ":id/conversation_contact_name");
            for (AccessibilityNodeInfo n : l) if (n.getText() != null && n.getText().toString().trim().equalsIgnoreCase(contato.trim())) return true;
        } catch (Exception e) { /* nada */ }
        return false;
    }

    private static long ultimaDigitada = 0;

    /** A pessoa está escrevendo numa conversa do WhatsApp (pelo Ajudante): ela assumiu aquela conversa. */
    static void digitando(Ajudante aj, android.view.accessibility.AccessibilityEvent e) {
        if (e.getPackageName() == null || !eDoWhatsApp(e.getPackageName().toString()) || !ligado(aj)) return;
        long agora = System.currentTimeMillis();
        if (agora - ultimaDigitada < 20000) return;
        String pacote = e.getPackageName().toString();
        try {
            AccessibilityNodeInfo r = aj.raizDoApp();
            if (r == null) return;
            for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId(pacote + ":id/conversation_contact_name")) {
                if (n.getText() == null) continue;
                String ct = n.getText().toString().trim();
                if (ct.isEmpty() || !podeAtender(aj, ct) || pausado(aj, ct)) return;
                ultimaDigitada = agora;
                pausar(aj, ct, horasDePausa(aj));
                registrar(aj, ct, "", "Você começou a escrever: pausei esta conversa por " + horas(horasDePausa(aj)) + ".", "pausa");
                return;
            }
        } catch (Exception x) { /* nada */ }
    }

    // ---------------------------------------------------------------- Notificações

    static boolean eDoWhatsApp(String p) { for (String a : APPS) if (a.equals(p)) return true; return false; }

    static boolean eGrupo(StatusBarNotification s) {
        Bundle e = s.getNotification().extras;
        if (e == null) return false;
        return e.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false) || e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null;
    }

    static String contato(StatusBarNotification s) {
        Bundle e = s.getNotification().extras;
        CharSequence t = e == null ? null : e.getCharSequence(Notification.EXTRA_TITLE);
        return t == null ? "" : t.toString().replaceAll("\\s*\\(\\d+ mensage[mn]s?\\)$", "").trim();
    }

    /** O Atendimento cuida desta notificação? (aí o Anuncios e o "quer responder?" ficam quietos). */
    static boolean vaiCuidar(Context c, StatusBarNotification s) {
        if (!ligado(c) || !eDoWhatsApp(s.getPackageName()) || !Avisos.conta(s) || eGrupo(s)) return false;
        if (AtendenteApp.calarAtendimento(c)) return false; // 1.9: o Atendente está atendendo

        if (Perguntador.acaoDeResposta(s) == null) return false;
        String ct = contato(s);
        return podeAtender(c, ct) && !pausado(c, ct);
    }

    /** Chamado pelo Avisos. Devolve true se vai cuidar. Espera 7 s sem mensagens novas (o cliente costuma mandar várias seguidas). */
    static boolean aoNotificar(Context c, StatusBarNotification s) {
        if (!ligado(c) || !eDoWhatsApp(s.getPackageName())) return false;
        if (AtendenteApp.calarAtendimento(c)) return false; // 1.9: o Atendente está atendendo; este fica quieto
        String ct = contato(s);
        // a pessoa respondeu por conta própria (pela notificação ou pelo relógio): ela assumiu a conversa
        if (!eGrupo(s) && podeAtender(c, ct) && respondeuSozinha(c, s, ct)) {
            pausar(c, ct, horasDePausa(c));
            registrar(c, ct, "", "Você respondeu: pausei esta conversa por " + horas(horasDePausa(c)) + ".", "pausa");
            return true;
        }
        if (!vaiCuidar(c, s)) return false;
        Notification.Action ac = Perguntador.acaoDeResposta(s);
        synchronized (respostas) { respostas.put(chaveContato(ct), ac); }
        Context app = c.getApplicationContext();
        String chave = s.getKey();
        synchronized (esperando) {
            Runnable r = esperando.remove(chave);
            if (r != null) H.removeCallbacks(r);
            Runnable novo = () -> { synchronized (esperando) { esperando.remove(chave); } atender(app, chave); };
            esperando.put(chave, novo);
            H.postDelayed(novo, 7000);
        }
        return true;
    }

    private static StatusBarNotification achar(String chave) {
        for (StatusBarNotification s : Avisos.lista()) if (s.getKey().equals(chave)) return s;
        return null;
    }

    /** Mensagens de uma notificação: {quem (vazio = a própria pessoa), texto, hora}. */
    static List<Object[]> mensagens(StatusBarNotification s) {
        List<Object[]> l = new ArrayList<>();
        Bundle e = s.getNotification().extras;
        if (e == null) return l;
        CharSequence eu = e.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME);
        Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms != null) for (Parcelable p : ms) {
            if (!(p instanceof Bundle)) continue;
            Bundle m = (Bundle) p;
            CharSequence txt = m.getCharSequence("text");
            if (txt == null) continue;
            CharSequence quem = m.getCharSequence("sender");
            Bundle pessoa = m.getBundle("sender_person");
            if (quem == null && pessoa != null) quem = pessoa.getCharSequence("name");
            String q = quem == null || (eu != null && eu.toString().contentEquals(quem)) ? "" : quem.toString();
            l.add(new Object[]{q, txt.toString(), m.getLong("time", s.getPostTime())});
        }
        if (l.isEmpty()) {
            CharSequence x = e.getCharSequence(Notification.EXTRA_TEXT);
            if (x != null) l.add(new Object[]{contato(s), x.toString(), s.getNotification().when});
        }
        return l;
    }

    private static boolean respondeuSozinha(Context c, StatusBarNotification s, String ct) {
        long ultimo = prefs(c).getLong("visto_" + chaveContato(ct), 0);
        if (ultimo == 0) return false;
        for (Object[] m : mensagens(s)) {
            if (!((String) m[0]).isEmpty() || (Long) m[2] <= ultimo) continue;
            String t = ((String) m[1]).trim();
            synchronized (mandeiAgora) { if (mandeiAgora.contains(t)) continue; }
            prefs(c).edit().putLong("visto_" + chaveContato(ct), (Long) m[2]).apply();
            return true;
        }
        return false;
    }

    private static void atender(Context c, String chave) {
        StatusBarNotification s = achar(chave);
        if (s == null) return;
        if (AtendenteApp.calarAtendimento(c)) return; // o Atendente ligou nesses segundos
        String ct = contato(s);
        if (pausado(c, ct)) return;
        if (conversaAberta(s.getPackageName(), ct)) {
            pausar(c, ct, horasDePausa(c));
            registrar(c, ct, "", "A conversa estava aberta no WhatsApp: deixei com você e pausei por " + horas(horasDePausa(c)) + ".", "pausa");
            return;
        }
        // só as mensagens novas do cliente
        long ultimo = prefs(c).getLong("visto_" + chaveContato(ct), 0);
        long maior = ultimo;
        StringBuilder novas = new StringBuilder();
        for (Object[] m : mensagens(s)) {
            if (((String) m[0]).isEmpty() || (Long) m[2] <= ultimo) continue;
            novas.append(novas.length() > 0 ? "\n" : "").append((String) m[1]);
            maior = Math.max(maior, (Long) m[2]);
        }
        if (novas.length() == 0) return;
        prefs(c).edit().putLong("visto_" + chaveContato(ct), maior).apply();
        // não deixa virar conversa sem fim (outro robô do outro lado, por exemplo)
        if (!podeMandar(ct)) {
            pausar(c, ct, 1);
            registrar(c, ct, novas.toString(), "Muitas mensagens seguidas: pausei esta conversa por 1 hora.", "pausa");
            avisarPessoa(c, ct, "Muitas mensagens seguidas de " + ct + ". Pausei o atendimento dessa conversa por 1 hora.", null);
            return;
        }
        String msg = novas.toString();
        new Thread(() -> {
            try { responder(c, s.getPackageName(), ct, msg); } catch (Exception e) { /* calado */ }
        }).start();
    }

    private static boolean podeMandar(String ct) {
        long agora = System.currentTimeMillis();
        synchronized (enviadas) {
            List<Long> l = enviadas.get(ct);
            if (l == null) enviadas.put(ct, l = new ArrayList<>());
            l.removeIf(t -> agora - t > 10 * 60000L);
            return l.size() < 6;
        }
    }

    // ---------------------------------------------------------------- Responder

    private static void responder(Context c, String pacote, String ct, String msg) throws Exception {
        String modo = modo(c);
        boolean temIa = IA.temTexto(c) && !modo.equals("prontas");
        long ultimaConversa = prefs(c).getLong("conversou_" + chaveContato(ct), 0);
        boolean primeira = System.currentTimeMillis() - ultimaConversa > 12 * 3600000L;
        guardarConversa(c, ct, "cliente", msg);
        String texto = null, tipo = "pronta";
        JSONObject pr = !modo.equals("ia") ? acharPronta(c, msg, temIa) : msg.trim().matches("\\d{1,2}") ? acharPronta(c, msg, false) : null;
        if (pr != null) texto = preencher(c, pr.optString("texto"), ct);
        else if (primeira && !modo.equals("ia") && (!temIa || msg.trim().split("\\s+").length <= 4)) { texto = preencher(c, s(c, "boas_vindas"), ct); tipo = "boas-vindas"; }
        else if (temIa) {
            try {
                JSONObject o = perguntarIa(c, ct, msg);
                tipo = "IA";
                if (!o.optBoolean("responder", true)) texto = "";
                else texto = o.optString("texto").trim();
                String avisar = o.optString("avisar").trim();
                JSONObject mc = o.optJSONObject("marcar");
                if (mc != null && !marcar(c).equals("nao")) {
                    long ini = lerHora(mc.optString("inicio"));
                    if (ini > 0 && livre(c, ini)) pedirHorario(c, ct, ini, mc.optString("servico"));
                }
                if (!avisar.isEmpty()) avisarPessoa(c, ct, ct + ": " + avisar, null);
            } catch (Exception e) {
                // sem internet e sem IA local: a resposta de quando não sabe
                texto = preencher(c, s(c, "nao_sei"), ct);
                tipo = "não sei";
            }
        } else {
            texto = primeira ? preencher(c, s(c, "boas_vindas"), ct) : preencher(c, s(c, "nao_sei"), ct);
            tipo = primeira ? "boas-vindas" : "não sei";
            if (!primeira) {
                // só manda o "já te respondo" uma vez a cada 12 horas; e avisa a pessoa
                if (System.currentTimeMillis() - prefs(c).getLong("naosei_" + chaveContato(ct), 0) < 12 * 3600000L) texto = "";
                else prefs(c).edit().putLong("naosei_" + chaveContato(ct), System.currentTimeMillis()).apply();
                avisarPessoa(c, ct, ct + " escreveu e as prontas não respondem: " + resumo(msg), null);
            }
        }
        if (texto == null || texto.isEmpty()) { registrar(c, ct, msg, "(não respondi)", tipo); return; }
        // um tempinho de quem está digitando
        try { Thread.sleep(Math.min(6000, 1500 + texto.length() * 25L)); } catch (InterruptedException e) { return; }
        if (pausado(c, ct)) return;
        boolean ok = mandar(c, ct, texto);
        if (ok) {
            guardarConversa(c, ct, "eu", texto);
            prefs(c).edit().putLong("conversou_" + chaveContato(ct), System.currentTimeMillis()).apply();
            synchronized (enviadas) { List<Long> l = enviadas.get(ct); if (l != null) l.add(System.currentTimeMillis()); }
        }
        registrar(c, ct, msg, ok ? texto : "Não consegui mandar: " + texto, tipo);
        if (prefs(c).getBoolean("contar", false) && ok) H.post(() -> Fala.falar(c, "Atendimento respondeu " + ct + "."));
    }

    static String resumo(String t) { t = t.replace('\n', ' ').trim(); return t.length() > 140 ? t.substring(0, 140) + "…" : t; }

    static String instrucao(Context c) {
        StringBuilder i = new StringBuilder();
        String ass = s(c, "assinatura");
        i.append("Você é a assistente de atendimento de ").append(ass.isEmpty() ? "um profissional" : ass).append(" (").append(s(c, "negocio"))
                .append(") e responde os clientes pelo WhatsApp, em nome dele, no lugar de uma secretária. ");
        i.append("Tom: ").append(s(c, "tom")).append(". Escreva como no WhatsApp: curto, simples, em português do Brasil, no máximo um emoji. ");
        i.append("Não suponha o gênero do cliente. Nunca invente preço, horário, serviço, promessa ou informação que não esteja abaixo. ");
        i.append("Não faça leituras, previsões nem consultas: quem atende é a pessoa; você só informa, tira dúvidas, passa o Pix e marca horários. ");
        i.append("Se perguntarem se está falando com uma pessoa ou com um robô, diga a verdade: é a assistente automática, e a pessoa lê depois. ");
        i.append("Se o cliente pedir para falar com a pessoa, reclamar, mandar comprovante, pedir algo fora do comum ou você não souber, responda com gentileza "
                + "que vai passar o recado e preencha avisar.\n\n");
        i.append("SERVIÇOS E VALORES:\n").append(s(c, "servicos")).append("\n\n");
        String pix = s(c, "pix");
        i.append("PIX: ").append(pix.isEmpty() ? "(não informado: diga que já manda a chave e preencha avisar)" : pix).append("\n\n");
        i.append("COMO FUNCIONA:\n").append(s(c, "como")).append("\n\n");
        JSONArray p = prontas(c);
        if (p.length() > 0) {
            i.append("RESPOSTAS QUE A PESSOA JÁ ESCREVEU (use as informações delas):\n");
            for (int k = 0; k < p.length(); k++) i.append("- ").append(p.optJSONObject(k).optString("nome")).append(": ").append(p.optJSONObject(k).optString("texto")).append('\n');
            i.append('\n');
        }
        SimpleDateFormat f = new SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", new Locale("pt", "BR"));
        i.append("AGORA: ").append(f.format(new Date())).append("\n");
        if (marcar(c).equals("nao")) i.append("Você NÃO marca horários: só conta os livres e diz que a pessoa confirma.\n");
        List<Long> l = livres(c, 12);
        i.append("HORÁRIOS LIVRES (ofereça só estes; cada consulta dura ").append(s(c, "duracao")).append(" minutos):\n");
        if (l.isEmpty()) i.append("(nenhum livre nos próximos dias: diga que avisa quando abrir vaga)\n");
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT);
        for (long x : l) i.append("- ").append(iso.format(new Date(x))).append(" (").append(quando(x)).append(")\n");
        i.append("\nResponda SÓ com JSON: {\"responder\":true,\"texto\":\"a mensagem para o cliente\",\"marcar\":null,\"avisar\":\"\"}. ");
        if (!marcar(c).equals("nao")) {
            i.append("marcar: quando o cliente escolher e confirmar um dos horários livres, {\"inicio\":\"AAAA-MM-DDTHH:MM\",\"servico\":\"...\"}; senão null. ");
            if (marcar(c).equals("perguntar")) i.append("Ao marcar, diga ao cliente que vai confirmar o horário e já retorna (a pessoa confirma). ");
            else i.append("Ao marcar, confirme o dia e a hora para o cliente e lembre do Pix, se houver. ");
        }
        i.append("avisar: recado curto para a pessoa quando ela precisa ver (vazio se não precisa). responder: false só se a mensagem não pede resposta (um ok, um obrigado depois de tudo resolvido).");
        return i.toString();
    }

    private static JSONObject perguntarIa(Context c, String ct, String msg) throws Exception {
        List<Object> partes = new ArrayList<>();
        partes.add("Cliente: " + ct + "\nConversa até agora (a última é a nova):\n" + conversa(c, ct) + "\n\nMensagem nova do cliente:\n" + msg);
        return ModoIA.json(IA.perguntar(c, partes, instrucao(c)));
    }

    /** Só para testar na tela do Atendimento: a resposta que sairia, sem mandar nada. */
    static String testar(Context c, String msg) {
        try {
            boolean temIa = IA.temTexto(c) && !modo(c).equals("prontas");
            JSONObject pr = modo(c).equals("ia") ? null : acharPronta(c, msg, temIa);
            if (pr != null) return "Mensagem pronta " + pr.optString("nome") + ":\n" + preencher(c, pr.optString("texto"), "Cliente Teste");
            if (!temIa) return "Nenhuma pronta serve. Na primeira mensagem do dia sai as boas-vindas:\n" + preencher(c, s(c, "boas_vindas"), "Cliente Teste")
                    + "\n\nDepois, sai: " + preencher(c, s(c, "nao_sei"), "Cliente Teste") + " (e eu aviso você).";
            List<Object> partes = new ArrayList<>();
            partes.add("Cliente: Cliente Teste\nMensagem nova do cliente:\n" + msg);
            JSONObject o = ModoIA.json(IA.perguntar(c, partes, instrucao(c)));
            StringBuilder r = new StringBuilder("Resposta da IA:\n").append(o.optBoolean("responder", true) ? o.optString("texto") : "(não responderia)");
            JSONObject mc = o.optJSONObject("marcar");
            if (mc != null) { long t = lerHora(mc.optString("inicio")); r.append("\n\nMarcaria: ").append(t > 0 ? quando(t) : mc.optString("inicio")).append(", ").append(mc.optString("servico")); }
            if (!o.optString("avisar").isEmpty()) r.append("\n\nAvisaria você: ").append(o.optString("avisar"));
            return r.toString();
        } catch (Exception e) { return "Não deu: " + e.getMessage(); }
    }

    // ---------------------------------------------------------------- Mandar (pela notificação)

    static boolean mandar(Context c, String ct, String texto) {
        Notification.Action ac;
        synchronized (respostas) { ac = respostas.get(chaveContato(ct)); }
        if (ac == null) return false;
        RemoteInput[] ri = ac.getRemoteInputs();
        if (ri == null) return false;
        Intent i = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        Bundle r = new Bundle();
        for (RemoteInput q : ri) r.putCharSequence(q.getResultKey(), texto);
        RemoteInput.addResultsToIntent(ri, i, r);
        synchronized (mandeiAgora) { mandeiAgora.add(texto.trim()); if (mandeiAgora.size() > 200) mandeiAgora.clear(); }
        try { ac.actionIntent.send(c, 0, i); return true; } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Conversas e registro

    private static void guardarConversa(Context c, String ct, String quem, String texto) {
        SharedPreferences p = c.getSharedPreferences("atendimento_conversas", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString(chaveContato(ct), "[]"));
            JSONObject o = new JSONObject();
            o.put("q", quem); o.put("t", texto); o.put("h", System.currentTimeMillis());
            a.put(o);
            while (a.length() > 30) a.remove(0);
            p.edit().putString(chaveContato(ct), a.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    static String conversa(Context c, String ct) {
        SharedPreferences p = c.getSharedPreferences("atendimento_conversas", Context.MODE_PRIVATE);
        StringBuilder s = new StringBuilder();
        try {
            JSONArray a = new JSONArray(p.getString(chaveContato(ct), "[]"));
            long corte = System.currentTimeMillis() - 7L * 24 * 3600000;
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                if (o.optLong("h") < corte) continue;
                s.append(o.optString("q").equals("eu") ? "Você: " : "Cliente: ").append(o.optString("t")).append('\n');
            }
        } catch (Exception e) { /* nada */ }
        return s.length() == 0 ? "(primeira conversa)" : s.toString();
    }

    static void registrar(Context c, String ct, String recebeu, String respondeu, String tipo) {
        SharedPreferences p = c.getSharedPreferences("atendimento_log", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString("l", "[]"));
            JSONObject o = new JSONObject();
            o.put("h", System.currentTimeMillis()); o.put("c", ct); o.put("r", recebeu); o.put("e", respondeu); o.put("t", tipo);
            a.put(o);
            while (a.length() > 100) a.remove(0);
            p.edit().putString("l", a.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    static JSONArray registro(Context c) {
        try { return new JSONArray(c.getSharedPreferences("atendimento_log", Context.MODE_PRIVATE).getString("l", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static void limparRegistro(Context c) { c.getSharedPreferences("atendimento_log", Context.MODE_PRIVATE).edit().clear().apply(); }

    // ---------------------------------------------------------------- Agenda

    static String quando(long t) {
        Calendar a = Calendar.getInstance(), x = Calendar.getInstance();
        x.setTimeInMillis(t);
        int dif = (int) Math.round((meiaNoite(t) - meiaNoite(a.getTimeInMillis())) / 86400000.0);
        String dia = dif == 0 ? "hoje" : dif == 1 ? "amanhã" : new SimpleDateFormat("EEEE", new Locale("pt", "BR")).format(new Date(t));
        String hora = x.get(Calendar.MINUTE) == 0 ? x.get(Calendar.HOUR_OF_DAY) + "h" : new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(t));
        return dia + ", " + new SimpleDateFormat("dd/MM", Locale.ROOT).format(new Date(t)) + ", às " + hora;
    }

    private static long meiaNoite(long t) {
        Calendar x = Calendar.getInstance();
        x.setTimeInMillis(t);
        x.set(Calendar.HOUR_OF_DAY, 0); x.set(Calendar.MINUTE, 0); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0);
        return x.getTimeInMillis();
    }

    static long lerHora(String t) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT);
            f.setTimeZone(TimeZone.getDefault());
            return f.parse(t.length() > 16 ? t.substring(0, 16) : t).getTime();
        } catch (Exception e) { return 0; }
    }

    private static int minutos(String hhmm) {
        try { String[] p = hhmm.trim().split("[:h]"); return Integer.parseInt(p[0]) * 60 + (p.length > 1 && !p[1].isEmpty() ? Integer.parseInt(p[1]) : 0); }
        catch (Exception e) { return -1; }
    }

    static int duracao(Context c) { try { return Math.max(10, Integer.parseInt(s(c, "duracao").trim())); } catch (Exception e) { return 60; } }

    /** Horários ocupados (início, fim) na agenda do celular e nos pedidos ainda sem resposta. */
    private static List<long[]> ocupados(Context c, long de, long ate) {
        List<long[]> l = new ArrayList<>();
        if (c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(b, de);
            ContentUris.appendId(b, ate);
            try (Cursor cu = c.getContentResolver().query(b.build(),
                    new String[]{CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.AVAILABILITY},
                    null, null, null)) {
                while (cu != null && cu.moveToNext()) {
                    if (cu.getInt(2) == 1 || cu.getInt(3) == CalendarContract.Events.AVAILABILITY_FREE) continue;
                    l.add(new long[]{cu.getLong(0), cu.getLong(1)});
                }
            } catch (Exception e) { /* sem agenda */ }
        }
        JSONArray p = pendentes(c);
        for (int k = 0; k < p.length(); k++) { long t = p.optJSONObject(k).optLong("inicio"); l.add(new long[]{t, t + duracao(c) * 60000L}); }
        return l;
    }

    /** Os próximos horários livres, no máximo n. */
    static List<Long> livres(Context c, int n) {
        List<Long> l = new ArrayList<>();
        int ini = minutos(s(c, "inicio")), fim = minutos(s(c, "fim")), dur = duracao(c);
        if (ini < 0 || fim <= ini) return l;
        Set<String> dias = new HashSet<>();
        for (String d : s(c, "dias").split(",")) dias.add(d.trim());
        int frente;
        try { frente = Math.max(1, Integer.parseInt(s(c, "dias_frente").trim())); } catch (Exception e) { frente = 7; }
        double antes;
        try { antes = Double.parseDouble(s(c, "antecedencia").replace(',', '.')); } catch (Exception e) { antes = 2; }
        long agora = System.currentTimeMillis(), minimo = agora + Math.round(antes * 3600000);
        long hoje = meiaNoite(agora);
        List<long[]> oc = ocupados(c, hoje, hoje + (frente + 1) * 86400000L);
        Calendar x = Calendar.getInstance();
        for (int d = 0; d <= frente && l.size() < n; d++) {
            x.setTimeInMillis(hoje);
            x.add(Calendar.DAY_OF_MONTH, d);
            if (!dias.contains(String.valueOf(x.get(Calendar.DAY_OF_WEEK)))) continue;
            long dia = x.getTimeInMillis();
            for (int m = ini; m + dur <= fim && l.size() < n; m += dur) {
                x.setTimeInMillis(dia);
                x.set(Calendar.HOUR_OF_DAY, m / 60); x.set(Calendar.MINUTE, m % 60);
                long t = x.getTimeInMillis(), tf = t + dur * 60000L;
                if (t < minimo) continue;
                boolean bate = false;
                for (long[] o : oc) if (t < o[1] && tf > o[0]) { bate = true; break; }
                if (!bate) l.add(t);
            }
        }
        return l;
    }

    static boolean livre(Context c, long t) {
        for (long x : livres(c, 200)) if (Math.abs(x - t) < 60000) return true;
        return false;
    }

    static JSONArray pendentes(Context c) {
        try { return new JSONArray(prefs(c).getString("pendentes", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** O cliente escolheu um horário: marca sozinho ou pergunta à pessoa. */
    private static void pedirHorario(Context c, String ct, long ini, String servico) {
        if (marcar(c).equals("sozinho")) {
            boolean ok = gravarNaAgenda(c, ct, ini, servico);
            avisarPessoa(c, ct, (ok ? "Marquei " : "Não consegui gravar na agenda: ") + ct + ", " + quando(ini) + (servico.isEmpty() ? "" : ", " + servico) + ".", null);
            registrar(c, ct, "", (ok ? "Marcado: " : "Falhou ao marcar: ") + quando(ini), "agenda");
            return;
        }
        try {
            JSONArray p = pendentes(c);
            JSONObject o = new JSONObject();
            int id = (int) (System.currentTimeMillis() % 100000000);
            o.put("id", id); o.put("contato", ct); o.put("inicio", ini); o.put("servico", servico);
            p.put(o);
            prefs(c).edit().putString("pendentes", p.toString()).apply();
            avisarPessoa(c, ct, ct + " quer marcar " + quando(ini) + (servico.isEmpty() ? "" : ", " + servico) + ". Confirmo?", o);
        } catch (Exception e) { /* nada */ }
    }

    static long calendario(Context c) {
        long escolhido = prefs(c).getLong("calendario", -1);
        if (escolhido >= 0) return escolhido;
        List<Object[]> l = calendarios(c);
        return l.isEmpty() ? -1 : (Long) l.get(0)[0];
    }

    /** Agendas onde dá para escrever: {id, nome}. A principal primeiro. */
    static List<Object[]> calendarios(Context c) {
        List<Object[]> l = new ArrayList<>();
        if (c.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return l;
        try (Cursor cu = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                new String[]{CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.IS_PRIMARY, CalendarContract.Calendars.ACCOUNT_NAME},
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= " + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR + " AND " + CalendarContract.Calendars.VISIBLE + " = 1",
                null, null)) {
            while (cu != null && cu.moveToNext()) {
                Object[] o = new Object[]{cu.getLong(0), cu.getString(1) + (cu.getString(3) != null && !cu.getString(3).equals(cu.getString(1)) ? " (" + cu.getString(3) + ")" : "")};
                if (cu.getInt(2) == 1) l.add(0, o); else l.add(o);
            }
        } catch (Exception e) { /* nada */ }
        return l;
    }

    static boolean gravarNaAgenda(Context c, String ct, long ini, String servico) {
        if (c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) return false;
        long cal = calendario(c);
        if (cal < 0) return false;
        try {
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, cal);
            v.put(CalendarContract.Events.DTSTART, ini);
            v.put(CalendarContract.Events.DTEND, ini + duracao(c) * 60000L);
            v.put(CalendarContract.Events.TITLE, "Consulta: " + ct + (servico.isEmpty() ? "" : " (" + servico + ")"));
            v.put(CalendarContract.Events.DESCRIPTION, "Marcada pelo Atendimento do Lançador.");
            v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
            v.put(CalendarContract.Events.HAS_ALARM, 1);
            Uri u = c.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
            if (u == null) return false;
            ContentValues lem = new ContentValues();
            lem.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(u));
            lem.put(CalendarContract.Reminders.MINUTES, 30);
            lem.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
            c.getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, lem);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Responde um pedido de horário (pela notificação ou pela tela do Atendimento). */
    static String decidir(Context c, int id, boolean sim) {
        JSONArray p = pendentes(c), resto = new JSONArray();
        JSONObject achado = null;
        for (int k = 0; k < p.length(); k++) { JSONObject o = p.optJSONObject(k); if (o.optInt("id") == id) achado = o; else resto.put(o); }
        prefs(c).edit().putString("pendentes", resto.toString()).apply();
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id);
        if (achado == null) return "Esse pedido já foi respondido.";
        String ct = achado.optString("contato");
        long ini = achado.optLong("inicio");
        String r;
        if (sim) {
            boolean ok = gravarNaAgenda(c, ct, ini, achado.optString("servico"));
            String msg = "Confirmado: " + quando(ini) + ". " + (s(c, "pix").isEmpty() ? "Até lá!" : "Para garantir o horário, o Pix é " + s(c, "pix") + ". Até lá!");
            boolean foi = mandar(c, ct, msg);
            if (foi) guardarConversa(c, ct, "eu", msg);
            r = (ok ? "Marcado na agenda" : "Não consegui gravar na agenda") + (foi ? " e mandei a confirmação." : ". Não consegui mandar a confirmação: mande pelo WhatsApp.");
        } else {
            List<Long> l = livres(c, 4);
            StringBuilder h = new StringBuilder();
            for (long x : l) h.append("\n• ").append(quando(x));
            String msg = "Esse horário não vai dar, me desculpe." + (h.length() > 0 ? " Tenho estes livres:" + h + "\nQual fica melhor?" : " Assim que abrir uma vaga, eu te aviso.");
            boolean foi = mandar(c, ct, msg);
            if (foi) guardarConversa(c, ct, "eu", msg);
            r = foi ? "Recusei e mandei outros horários." : "Recusado. Não consegui mandar a mensagem: responda pelo WhatsApp.";
        }
        registrar(c, ct, "", r, "agenda");
        return r;
    }

    // ---------------------------------------------------------------- Avisos para a pessoa

    static void avisarPessoa(Context c, String ct, String texto, JSONObject pedido) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel("atendimento") == null)
            nm.createNotificationChannel(new NotificationChannel("atendimento", "Atendimento dos clientes", NotificationManager.IMPORTANCE_HIGH));
        int id = pedido != null ? pedido.optInt("id") : ("at" + ct).hashCode();
        Intent abrir = new Intent(c, AtendimentoActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification.Builder b = new Notification.Builder(c, "atendimento").setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle("Atendimento").setContentText(texto).setStyle(new Notification.BigTextStyle().bigText(texto)).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, id, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        if (pedido != null) {
            b.addAction(acao(c, "Confirmar", "sim", id, ct, 1));
            b.addAction(acao(c, "Recusar", "nao", id, ct, 2));
        }
        b.addAction(acao(c, "Assumir a conversa", "assumir", id, ct, 3));
        try { nm.notify(id, b.build()); } catch (Exception e) { /* sem permissão de notificação */ }
    }

    private static Notification.Action acao(Context c, String nome, String o, int id, String ct, int n) {
        Intent q = new Intent(c, Acao.class).setAction(o + ":" + id).putExtra("id", id).putExtra("contato", ct).putExtra("o", o);
        return new Notification.Action.Builder(null, nome, PendingIntent.getBroadcast(c, id * 4 + n, q, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build();
    }

    static String horas(double h) {
        if (h < 1) return Math.round(h * 60) + " minutos";
        long r = Math.round(h);
        return r == 1 ? "1 hora" : r + " horas";
    }

    /** Botões da notificação do Atendimento. */
    public static class Acao extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            String o = i.getStringExtra("o"), ct = i.getStringExtra("contato");
            int id = i.getIntExtra("id", 0);
            if ("assumir".equals(o)) {
                pausar(c, ct, horasDePausa(c));
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(id);
                Fala.falar(c, "Certo, a conversa com " + ct + " fica com você por " + horas(horasDePausa(c)) + ".");
                return;
            }
            PendingResult pr = goAsync();
            new Thread(() -> {
                String r = decidir(c, id, "sim".equals(o));
                H.post(() -> Fala.falar(c, r));
                pr.finish();
            }).start();
        }
    }
}
