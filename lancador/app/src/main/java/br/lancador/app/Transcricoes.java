package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Áudios do WhatsApp transcritos sozinhos (1.5). Quando chega a notificação de uma mensagem de voz, o Lançador
 * procura o arquivo novo na pasta de mensagens de voz do WhatsApp (precisa do Acesso a todos os arquivos, o mesmo
 * dos Arquivos), manda para o Whisper do Groq (ou para o Gemini) e guarda o texto: aparece no alto de O que chegou e
 * em Funções de IA, Áudios transcritos; se a pessoa quiser, o Lançador também fala o texto.
 */
final class Transcricoes {
    private Transcricoes() {}

    static final String LIGADO = "ia_audios", FALAR = "ia_audios_falar";
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Set<String> feitos = new HashSet<>();
    /** Chamado (linha principal) quando chega uma transcrição nova: O que chegou atualiza. */
    static Runnable aoChegar;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("transcricoes", Context.MODE_PRIVATE); }

    static final String[] PASTAS = {
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Voice Notes",
            "WhatsApp/Media/WhatsApp Voice Notes"};

    static boolean eAudio(StatusBarNotification s) {
        String p = s.getPackageName();
        if (!p.equals("com.whatsapp") && !p.equals("com.whatsapp.w4b")) return false;
        String[] tt = ChegouActivity.textos(s);
        String t = (tt[1] + " " + tt[2]).toLowerCase(Locale.ROOT);
        return t.contains("🎤") || t.contains("mensagem de voz") || t.contains("voice message") || t.contains("áudio") || t.contains("audio");
    }

    /** Da notificação: procura o arquivo (o WhatsApp pode demorar a baixar) e transcreve. */
    static void aoNotificar(Context c, StatusBarNotification s) {
        if (!ModoIA.marcado(c, LIGADO) || !eAudio(s) || !ArquivosActivity.temAcessoTotal()) return;
        if (IA.chaveGroq(c).isEmpty() && IA.chaveGemini(c).isEmpty()) return;
        String quem = ChegouActivity.textos(s)[0];
        long quando = s.getPostTime();
        Context app = c.getApplicationContext();
        for (long espera : new long[]{3000, 9000, 25000}) H.postDelayed(() -> procurar(app, quem, quando), espera);
    }

    private static void procurar(Context c, String quem, long quando) {
        new Thread(() -> {
            File raiz = android.os.Environment.getExternalStorageDirectory();
            List<File> novos = new ArrayList<>();
            for (String p : PASTAS) juntar(new File(raiz, p), novos, quando - 120000, 0);
            for (File f : novos) {
                String chave = f.getAbsolutePath();
                synchronized (feitos) {
                    if (feitos.contains(chave) || prefs(c).getBoolean("f:" + chave, false)) continue;
                    feitos.add(chave);
                }
                try {
                    String texto = IA.transcrever(c, android.net.Uri.fromFile(f), "audio/ogg").trim();
                    guardar(c, chave, quem, f.lastModified(), texto);
                    if (ModoIA.marcado(c, FALAR)) Fala.falar(c, "Áudio de " + (quem.isEmpty() ? "WhatsApp" : quem) + ": " + texto);
                    H.post(() -> { if (aoChegar != null) aoChegar.run(); });
                } catch (Exception e) {
                    synchronized (feitos) { feitos.remove(chave); }
                }
            }
        }).start();
    }

    private static void juntar(File d, List<File> l, long depoisDe, int nivel) {
        File[] fs = d.listFiles();
        if (fs == null || nivel > 2) return;
        for (File f : fs) {
            if (f.isDirectory()) { if (f.lastModified() >= depoisDe - 86400000L) juntar(f, l, depoisDe, nivel + 1); }
            else if (f.lastModified() >= depoisDe && f.length() > 500 && (f.getName().endsWith(".opus") || f.getName().endsWith(".ogg") || f.getName().endsWith(".m4a")))
                l.add(f);
        }
    }

    private static synchronized void guardar(Context c, String arquivo, String quem, long quando, String texto) {
        try {
            JSONArray a = new JSONArray(prefs(c).getString("lista", "[]"));
            JSONArray n = new JSONArray();
            n.put(new JSONObject().put("arquivo", arquivo).put("quem", quem).put("quando", quando).put("texto", texto));
            for (int k = 0; k < a.length() && k < 99; k++) n.put(a.get(k));
            prefs(c).edit().putString("lista", n.toString()).putBoolean("f:" + arquivo, true).apply();
        } catch (Exception e) { /* nada */ }
    }

    /** Da mais nova para a mais velha. */
    static List<JSONObject> lista(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString("lista", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getJSONObject(k)); } catch (Exception e) { /* nada */ }
        return l;
    }

    static void apagarTudo(Context c) { prefs(c).edit().clear().apply(); }

    /** Transcreve agora um áudio escolhido da lista dos últimos (os que ainda não foram). */
    static List<File> ultimosAudios(int max) {
        File raiz = android.os.Environment.getExternalStorageDirectory();
        List<File> l = new ArrayList<>();
        for (String p : PASTAS) juntar(new File(raiz, p), l, System.currentTimeMillis() - 7L * 86400000L, 0);
        l.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return l.size() > max ? new ArrayList<>(l.subList(0, max)) : l;
    }

    static String textoDe(Context c, File f) {
        for (JSONObject o : lista(c)) if (o.optString("arquivo").equals(f.getAbsolutePath())) return o.optString("texto");
        return "";
    }

    /**
     * Transcreve, na hora, o áudio recebido mais novo (a partir de 'quando'), para a Secretaria responder a notas de
     * voz dos clientes. Bloqueia (chame fora da linha principal). Devolve o texto, ou "" se não achar/não der.
     * Reaproveita o que já tiver sido transcrito; o WhatsApp pode demorar a baixar o arquivo, então tenta algumas vezes.
     */
    static String transcreverRecente(Context c, long quando) {
        if (!ArquivosActivity.temAcessoTotal()) return "";
        if (IA.chaveGroq(c).isEmpty() && IA.chaveGemini(c).isEmpty()) return "";
        File raiz = android.os.Environment.getExternalStorageDirectory();
        for (int tentativa = 0; tentativa < 4; tentativa++) {
            List<File> novos = new ArrayList<>();
            for (String p : PASTAS) juntar(new File(raiz, p), novos, quando - 120000, 0);
            novos.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            if (!novos.isEmpty()) {
                File f = novos.get(0);
                String ja = textoDe(c, f);
                if (!ja.isEmpty()) return ja;
                try {
                    String texto = IA.transcrever(c, android.net.Uri.fromFile(f), "audio/ogg").trim();
                    guardar(c, f.getAbsolutePath(), "", f.lastModified(), texto);
                    return texto;
                } catch (Exception e) { return ""; }
            }
            try { Thread.sleep(3000); } catch (InterruptedException e) { return ""; }
        }
        return "";
    }

    static void transcreverAgora(Context c, File f, String quem) throws Exception {
        String texto = IA.transcrever(c, android.net.Uri.fromFile(f), "audio/ogg").trim();
        guardar(c, f.getAbsolutePath(), quem, f.lastModified(), texto);
    }
}
