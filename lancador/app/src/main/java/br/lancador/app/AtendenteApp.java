package br.lancador.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Ligação com o Atendente (br.atendente.app), o app separado que atende os clientes no WhatsApp (1.9).
 *
 * - Ligar: o Lançador abre a tela do Atendente (ação br.atendente.app.LIGAR_LANCADOR) com startActivityForResult;
 *   o Atendente confere que quem pede é este pacote, pergunta à pessoa e devolve um código (extra "codigo"),
 *   guardado em prefs "atendente". O Atendente pode desfazer em Mais opções; aí a API responde 401 e o Lançador
 *   avisa para ligar de novo.
 * - Perguntar e mandar: http://127.0.0.1:38150/api/lancador/... com "Authorization: Bearer código"
 *   (estado, hoje, pedidos, pedido {acao, id, valor}, enviar {lista}). Sempre fora da linha principal.
 * - Ligar e desligar o atendimento: abre a tela invisível do Atendente (ação br.atendente.app.COMANDO) com o
 *   código, porque o Android só deixa ligar o serviço dele com o app na frente.
 * - Avisos: o Atendente põe "Pedido novo, 12" nas notificações; o Anuncios fala (interruptor "falar").
 * - Atendimento do Lançador quieto: quando o Atendente está de pé (/saude responde), o Atendimento não responde
 *   (interruptor "quieto", padrão ligado), para os dois não responderem o mesmo cliente.
 */
final class AtendenteApp {
    private AtendenteApp() {}

    static final String PACOTE = "br.atendente.app";
    static final String ENDERECO = "http://127.0.0.1:38150/api/lancador";
    static final int PEDIDO_LIGAR = 4701;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("atendente", Context.MODE_PRIVATE); }
    static String codigo(Context c) { return prefs(c).getString("codigo", ""); }
    static boolean ligado(Context c) { return !codigo(c).isEmpty() && instalado(c); }
    static boolean falarAvisos(Context c) { return prefs(c).getBoolean("falar", true); }
    static boolean quieto(Context c) { return prefs(c).getBoolean("quieto", true); }

    // 2.23: quem responde os clientes pelo Atendente — "robo" (o menu do Atendente, como sempre), "agata" (o Atendente
    // fica quieto e a assistente responde cada mensagem) ou "recado" (o Atendente fica quieto e a assistente deixa um
    // recado). O modo é guardado aqui e no bot (POST /modo), para os dois combinarem. Quem responde de fato é o
    // Lançador (Secretaria), pela notificação do WhatsApp — por isso funciona na mesma conta.
    static final String[] MODOS = {"robo", "agata", "recado"};
    static String modoAtende(Context c) { return prefs(c).getString("modo", "robo"); }
    static boolean respondendoSozinha(Context c) { String m = modoAtende(c); return (m.equals("agata") || m.equals("recado")) && ligado(c); }
    static boolean confirmar(Context c) { return prefs(c).getBoolean("confirmar", true); }
    static void confirmar(Context c, boolean v) { prefs(c).edit().putBoolean("confirmar", v).apply(); }
    static boolean responderAudio(Context c) { return prefs(c).getBoolean("responder_audio", true); }
    static void responderAudio(Context c, boolean v) { prefs(c).edit().putBoolean("responder_audio", v).apply(); }
    static String recado(Context c) {
        String r = prefs(c).getString("recado", "").trim();
        if (!r.isEmpty()) return r;
        return "Oi! Aqui é " + Persona.nome(c) + ". No momento não posso responder, mas recebi a sua mensagem e logo retorno. Obrigada!";
    }
    static void recado(Context c, String r) { prefs(c).edit().putString("recado", r == null ? "" : r.trim()).apply(); }

    // 2.24: lapidação do atendimento da assistente.
    // Só responder quem está salvo na agenda (pula números crus): mais seguro, evita responder desconhecido/spam.
    static boolean soSalvos(Context c) { return prefs(c).getBoolean("so_salvos", true); }
    static void soSalvos(Context c, boolean v) { prefs(c).edit().putBoolean("so_salvos", v).apply(); }
    // Responder a notas de voz do cliente (transcreve e responde): precisa do acesso aos arquivos e de chave de IA.
    static boolean responderAudios(Context c) { return prefs(c).getBoolean("responder_audios", true); }
    static void responderAudios(Context c, boolean v) { prefs(c).edit().putBoolean("responder_audios", v).apply(); }
    // Horário de atendimento: fora dele, a assistente deixa o recado em vez de responder. Desligado = atende sempre.
    static boolean horario(Context c) { return prefs(c).getBoolean("horario", false); }
    static void horario(Context c, boolean v) { prefs(c).edit().putBoolean("horario", v).apply(); }
    static int horaDe(Context c) { return prefs(c).getInt("hora_de", 8); }
    static int horaAte(Context c) { return prefs(c).getInt("hora_ate", 20); }
    static void horas(Context c, int de, int ate) { prefs(c).edit().putInt("hora_de", de).putInt("hora_ate", ate).apply(); }
    /** Está dentro do horário de atendimento agora? (sempre true se o horário está desligado). */
    static boolean dentroDoHorario(Context c) {
        if (!horario(c)) return true;
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int de = horaDe(c), ate = horaAte(c);
        return de == ate ? true : de < ate ? (h >= de && h < ate) : (h >= de || h < ate); // vira a meia-noite
    }
    // Teto de respostas por hora (trava de segurança contra disparo em excesso).
    static int teto(Context c) { return prefs(c).getInt("teto", 40); }
    static void teto(Context c, int v) { prefs(c).edit().putInt("teto", Math.max(1, v)).apply(); }
    /** Registra uma resposta e devolve se ainda está dentro do teto desta hora. */
    static synchronized boolean podeResponderAgora(Context c) {
        long hora = System.currentTimeMillis() / 3600000L;
        SharedPreferences p = prefs(c);
        long atual = p.getLong("teto_hora", 0);
        int n = (atual == hora) ? p.getInt("teto_n", 0) : 0;
        if (n >= teto(c)) return false;
        p.edit().putLong("teto_hora", hora).putInt("teto_n", n + 1).apply();
        return true;
    }
    // Registro do que a assistente respondeu (as últimas 40 linhas), para a pessoa revisar.
    static synchronized void registrar(Context c, String linha) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(prefs(c).getString("registro", "[]"));
            org.json.JSONArray n = new org.json.JSONArray();
            n.put(linha);
            for (int k = 0; k < a.length() && k < 39; k++) n.put(a.get(k));
            prefs(c).edit().putString("registro", n.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }
    static java.util.List<String> registro(Context c) {
        java.util.List<String> l = new java.util.ArrayList<>();
        try { org.json.JSONArray a = new org.json.JSONArray(prefs(c).getString("registro", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getString(k)); } catch (Exception e) { /* nada */ }
        return l;
    }
    static void limparRegistro(Context c) { prefs(c).edit().remove("registro").apply(); }

    /** Troca o modo: guarda aqui e avisa o bot (POST /modo), para o Atendente ficar quieto no modo da assistente. */
    static void definirModo(Context c, String modo) {
        prefs(c).edit().putString("modo", modo).apply();
        final Context app = c.getApplicationContext();
        new Thread(() -> { try { api(app, "/modo", new JSONObject().put("modo", modo)); } catch (Exception e) { /* reenvia na próxima vez que abrir a tela */ } }).start();
    }

    /** Resumo do perfil do Atendente (menu, respostas prontas, preços) para a assistente montar a resposta; "" se não der. */
    static String perfilResumo(Context c) {
        try { return api(c, "/perfil", null).optString("resumo", ""); } catch (Exception e) { return ""; }
    }

    static boolean instalado(Context c) {
        try { c.getPackageManager().getPackageInfo(PACOTE, 0); return true; } catch (Exception e) { return false; }
    }

    static void abrir(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(PACOTE);
        if (i == null) return;
        Acoes.abrir(c, i);
    }

    /** Pede a ligação (a resposta chega em onActivityResult com PEDIDO_LIGAR). */
    static boolean pedirLigacao(Activity a) {
        try {
            a.startActivityForResult(new Intent("br.atendente.app.LIGAR_LANCADOR").setPackage(PACOTE), PEDIDO_LIGAR);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Resposta da tela do Atendente. Devolve a frase para falar. */
    static String recebeuLigacao(Context c, int resultado, Intent dados) {
        String texto = dados != null ? dados.getStringExtra("texto") : null;
        String cod = dados != null ? dados.getStringExtra("codigo") : null;
        if (resultado == Activity.RESULT_OK && cod != null && cod.length() >= 32) {
            prefs(c).edit().putString("codigo", cod).apply();
            return "Ligado. Agora eu falo os avisos do Atendente e você pode pedir: pedidos de hoje, pagou o pedido 12, mande a carta do dia.";
        }
        return texto != null ? texto : "Não liguei.";
    }

    static void esquecer(Context c) { prefs(c).edit().remove("codigo").apply(); }

    /** Liga ou desliga o atendimento (ou só diz o estado). */
    static void comando(Context c, String fazer) {
        Intent i = new Intent("br.atendente.app.COMANDO").setPackage(PACOTE).putExtra("codigo", codigo(c)).putExtra("fazer", fazer);
        Acoes.abrir(c, i);
    }

    // ---------------------------------------------------------------- API (fora da linha principal)

    /** GET ou POST na API do Atendente. Devolve o json; erros viram exceção com uma frase para falar. */
    static JSONObject api(Context c, String caminho, JSONObject corpo) throws Exception {
        if (!instalado(c)) throw new Exception("O Atendente não está instalado. Baixe em Configurações, Mais apps.");
        if (codigo(c).isEmpty() && !caminho.equals("/saude")) throw new Exception("O Lançador ainda não está ligado ao Atendente. Ligue em Configurações, Mais apps, Atendente.");
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(ENDERECO + caminho).openConnection();
            h.setConnectTimeout(caminho.equals("/saude") ? 700 : 3000);
            h.setReadTimeout(caminho.equals("/saude") ? 1500 : 20000);
            h.setUseCaches(false);
            if (!codigo(c).isEmpty()) h.setRequestProperty("Authorization", "Bearer " + codigo(c));
            if (corpo != null) {
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] b = corpo.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream o = h.getOutputStream()) { o.write(b); }
            }
            int r = h.getResponseCode();
            InputStream in = r < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (in != null) try (InputStream i = in) {
                byte[] b = new byte[8192];
                int n;
                while ((n = i.read(b)) > 0 && out.size() < 200_000) out.write(b, 0, n);
            }
            JSONObject j;
            try { j = new JSONObject(out.toString("UTF-8")); } catch (Exception e) { j = new JSONObject().put("ok", false).put("texto", "O Atendente respondeu " + r + "."); }
            if (r == 401) esquecer(c); // o Atendente desfez a ligação
            if (r == 401 || r == 404 && j.optString("texto").isEmpty()) throw new Exception(j.optString("texto", "O Atendente recusou."));
            return j;
        } catch (java.net.ConnectException | java.net.SocketTimeoutException e) {
            throw new Exception("O atendimento do Atendente está desligado. Peça: ligue o atendimento.");
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /**
     * O atendimento do Atendente está ligado? Pela notificação fixa dele ("Atendimento ligado"), que o Avisos vê:
     * na hora, sem internet nem espera (o Atendimento pergunta na linha principal, a cada notificação).
     */
    static boolean rodando(Context c) {
        for (android.service.notification.StatusBarNotification s : Avisos.lista()) {
            if (!PACOTE.equals(s.getPackageName())) continue;
            int f = s.getNotification().flags;
            if ((f & (android.app.Notification.FLAG_ONGOING_EVENT | android.app.Notification.FLAG_FOREGROUND_SERVICE)) != 0) return true;
        }
        return false;
    }

    /** O Atendimento do Lançador deve ficar quieto agora? */
    static boolean calarAtendimento(Context c) { return quieto(c) && rodando(c); }

    /** Notificação de aviso do Atendente (pedido novo, comprovante...): a frase para falar, ou null. */
    static String aviso(android.service.notification.StatusBarNotification s) {
        if (!PACOTE.equals(s.getPackageName())) return null;
        android.app.Notification n = s.getNotification();
        if ((n.flags & android.app.Notification.FLAG_ONGOING_EVENT) != 0) return null;
        android.os.Bundle e = n.extras;
        if (e == null) return null;
        CharSequence t = e.getCharSequence(android.app.Notification.EXTRA_TITLE);
        CharSequence x = e.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT);
        if (x == null) x = e.getCharSequence(android.app.Notification.EXTRA_TEXT);
        String texto = x == null ? "" : x.toString();
        if (texto.isEmpty()) return t == null ? null : "Atendente: " + t + ".";
        return "Atendente: " + (texto.length() > 300 ? texto.substring(0, 300) + "…" : texto);
    }

    /** Ação "atendente" de Falar com a assistente. Devolve a frase para falar. */
    static String fazer(Context c, JSONObject x) throws Exception {
        String f = x.optString("fazer", "estado");
        int pedido = x.optInt("pedido", 0);
        switch (f) {
            case "abrir": abrir(c); return "Abrindo o Atendente.";
            case "ligar": case "desligar":
                if (codigo(c).isEmpty()) throw new Exception("O Lançador ainda não está ligado ao Atendente. Ligue em Configurações, Mais apps, Atendente.");
                comando(c, f);
                return f.equals("ligar") ? "Pedi ao Atendente para ligar o atendimento." : "Pedi ao Atendente para desligar o atendimento.";
            case "hoje": return api(c, "/hoje", null).optString("texto");
            case "pedidos": return api(c, "/pedidos", null).optString("texto");
            case "situacao": case "recados": case "gravar_audios": case "passa": return Situacoes.fazer(c, f, x);
            case "enviar": {
                String lista = x.optString("lista", "");
                if (!ConfirmarActivity.perguntar(c, "Atendente", "Mandar agora " + (lista.isEmpty() ? "a lista de envios" : lista) + " para todos os inscritos?")) return "Não mandei.";
                return api(c, "/enviar", new JSONObject().put("lista", lista)).optString("texto");
            }
            case "pagou": case "assumir": case "liberar": case "cancelar": case "valor": {
                if (pedido <= 0) throw new Exception("Qual o número do pedido?");
                // o que manda mensagem ao cliente ou não tem volta: pergunta antes, com o nome (um número mal ouvido não confirma o pedido errado)
                if (!f.equals("assumir")) {
                    String quem = api(c, "/pedido/" + pedido, null).optString("texto");
                    String q = f.equals("pagou") ? "Confirmar o pagamento? " + quem + " O cliente recebe o aviso."
                            : f.equals("valor") ? "Mandar o valor final de " + valorFalado(x.optDouble("valor", 0)) + "? " + quem
                            : f.equals("cancelar") ? "Cancelar? " + quem
                            : "Devolver ao robô? " + quem + " O cliente recebe a mensagem de encerramento.";
                    if (!ConfirmarActivity.perguntar(c, "Atendente", q)) return "Não mudei nada.";
                }
                JSONObject corpo = new JSONObject().put("acao", f).put("id", pedido);
                if (f.equals("valor")) corpo.put("valor", x.optDouble("valor", 0));
                return api(c, "/pedido", corpo).optString("texto");
            }
            default: return api(c, "/estado", null).optString("texto");
        }
    }

    /** Manda ao Atendente as chaves e os modelos de IA do Lançador (o painel dele passa a usar a mesma IA). */
    static String mandarIA(Context c) throws Exception {
        String g = IA.chaveGemini(c), q = IA.chaveGroq(c);
        if (g.isEmpty() && q.isEmpty()) throw new Exception("O Lançador ainda não tem chave de IA. Ponha em Configurações, IA e assistente, Serviços e chaves.");
        JSONObject corpo = new JSONObject().put("modeloGemini", IA.modelo(c)).put("modeloGroq", IA.modeloGroq(c));
        if (!g.isEmpty()) corpo.put("gemini", g);
        if (!q.isEmpty()) corpo.put("groq", q);
        return api(c, "/ia", corpo).optString("texto", "Pronto.");
    }

    /**
     * Manda ao Atendente um áudio (OGG/Opus, a voz da Ágata) para ele enviar como mensagem de voz no WhatsApp,
     * para a conversa de quem tem esse nome. O Atendente acha a conversa pelo nome (conversas recentes e clientes).
     * Devolve o texto que a Ágata deve falar (quem recebeu, ou por que não deu). Bloqueia; chame fora da linha principal.
     */
    static String mandarAudio(Context c, String nome, String dica, File audio) throws Exception {
        if (!instalado(c)) throw new Exception("O Atendente não está instalado. Baixe em Configurações, Mais apps.");
        if (codigo(c).isEmpty()) throw new Exception("O Lançador ainda não está ligado ao Atendente. Ligue em Configurações, Mais apps, Atendente.");
        if (audio == null || !audio.exists() || audio.length() < 100) throw new Exception("O áudio ficou vazio.");
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(ENDERECO + "/audio").openConnection();
            h.setConnectTimeout(3000);
            h.setReadTimeout(20000);
            h.setUseCaches(false);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(audio.length());
            h.setRequestProperty("Authorization", "Bearer " + codigo(c));
            h.setRequestProperty("Content-Type", "audio/wav");
            // o nome pode ter acento e espaço; vai em base64 para caber num cabeçalho HTTP
            h.setRequestProperty("X-Nome", android.util.Base64.encodeToString(
                    (nome == null ? "" : nome).getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP));
            h.setRequestProperty("X-Dica", android.util.Base64.encodeToString(
                    (dica == null ? "" : dica).getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP));
            try (OutputStream o = h.getOutputStream(); InputStream fi = new java.io.FileInputStream(audio)) {
                byte[] b = new byte[8192];
                int n;
                while ((n = fi.read(b)) > 0) o.write(b, 0, n);
            }
            int r = h.getResponseCode();
            InputStream in = r < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (in != null) try (InputStream i = in) {
                byte[] b = new byte[8192];
                int n;
                while ((n = i.read(b)) > 0 && out.size() < 200_000) out.write(b, 0, n);
            }
            JSONObject j;
            try { j = new JSONObject(out.toString("UTF-8")); } catch (Exception e) { j = new JSONObject().put("ok", false).put("texto", "O Atendente respondeu " + r + "."); }
            if (r == 401) { esquecer(c); throw new Exception("O Atendente desfez a ligação. Ligue de novo em Configurações, Mais apps, Atendente."); }
            if (!j.optBoolean("ok")) throw new Exception(j.optString("texto", "O Atendente não conseguiu mandar o áudio."));
            return j.optString("texto", "Mandei o áudio.");
        } catch (java.net.ConnectException | java.net.SocketTimeoutException e) {
            throw new Exception("O atendimento do Atendente está desligado. Peça: ligue o atendimento.");
        } finally {
            if (h != null) h.disconnect();
        }
    }

    private static String valorFalado(double v) {
        if (v <= 0) return "valor nenhum";
        long reais = (long) Math.floor(v);
        long cent = Math.round((v - reais) * 100);
        return (reais == 1 ? "1 real" : reais + " reais") + (cent > 0 ? " e " + cent + " centavos" : "");
    }
}
