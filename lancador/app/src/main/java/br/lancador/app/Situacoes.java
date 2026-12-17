package br.lancador.app;

import android.app.Notification;
import android.content.Context;
import android.media.AudioManager;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Situações do Atendente (quem responde por você quando não pode ou não quer). Quem responde as pessoas é o Atendente
 * (bot, situacoes.js); o Lançador só: (1) escolhe a situação (Modos, voz), (2) avisa quando você entra e sai de uma
 * chamada do WhatsApp ou do Não perturbe, (3) grava com a voz da Ágata o áudio de cada situação (uma vez por texto) e
 * (4) lê os recados. Tudo fora da linha principal; se o Atendente estiver desligado, o caminho antigo (Ausente) segue valendo.
 */
final class Situacoes {
    private Situacoes() {}

    private static final String[] ZAP = {"com.whatsapp", "com.whatsapp.w4b"};
    private static volatile boolean chamadaAvisada;
    private static volatile boolean vigiando;
    private static volatile boolean npAvisado;

    /** Id da situação do Lançador → id no Atendente. */
    static String idNoAtendente(String id) { return "atendimento".equals(id) ? "automatico" : id; }

    private static boolean pronto(Context c) { return AtendenteApp.instalado(c) && !AtendenteApp.codigo(c).isEmpty(); }

    // ---------------------------------------------------------------- escolher a situação

    /**
     * Depois de Modos.aplicar: avisa o Atendente. Se ele confirma e o WhatsApp dele está conectado, o Ausente do
     * Lançador desliga (para não responder duas vezes). Devolve a frase a falar, ou null se não deu (caminho antigo vale).
     */
    static String escolher(Context c, String idBot, int horas) {
        try {
            if (!pronto(c)) return null;
            JSONObject j = AtendenteApp.api(c, "/situacao", new JSONObject().put("id", idBot).put("horas", horas));
            if (!j.optBoolean("ok", true)) return null;
            if (j.optBoolean("conectado")) {
                if (Ausente.ligado(c)) Ausente.ligar(c, false);
                sincronizar(c, j);
            }
            return j.optString("texto", null);
        } catch (Exception e) {
            return null;
        }
    }

    /** Manda ao Atendente o nome da Ágata e grava os áudios que faltam. */
    static void sincronizar(Context c, JSONObject estado) {
        try {
            AtendenteApp.api(c, "/situacao/configurar", new JSONObject().put("assistente", Persona.nome(c)));
            JSONArray faltam = estado.optJSONArray("precisam_audio");
            JSONArray lista = estado.optJSONArray("situacoes");
            if (faltam == null || lista == null) return;
            for (int k = 0; k < faltam.length(); k++) {
                String id = faltam.optString(k);
                String texto = "";
                for (int i = 0; i < lista.length(); i++) {
                    JSONObject s = lista.optJSONObject(i);
                    if (s != null && id.equals(s.optString("id"))) texto = s.optString("texto");
                }
                if (texto.isEmpty()) continue;
                File wav = new File(c.getCacheDir(), "situacao-" + id + ".wav");
                try {
                    if (AudioOpus.gerarAudio(c, texto, wav)) enviarAudio(c, id, texto, wav);
                } catch (Exception e) { /* sem voz agora: a resposta sai em texto até conseguir */ }
                finally { wav.delete(); }
            }
        } catch (Exception e) { /* nada */ }
    }

    /** Grava (de novo) o áudio de uma situação ou de todas. Devolve a frase a falar. Bloqueia. */
    static String gravarAudios(Context c) throws Exception {
        JSONObject e = AtendenteApp.api(c, "/situacao", null);
        JSONArray lista = e.optJSONArray("situacoes");
        JSONArray faltam = new JSONArray();
        if (lista != null) for (int i = 0; i < lista.length(); i++) {
            JSONObject s = lista.optJSONObject(i);
            if (s != null && "responder".equals(s.optString("acao")) && !s.optString("texto").isEmpty()) faltam.put(s.optString("id"));
        }
        e.put("precisam_audio", faltam);
        sincronizar(c, e);
        JSONObject depois = AtendenteApp.api(c, "/situacao", null);
        int ainda = depois.optJSONArray("precisam_audio") == null ? 0 : depois.optJSONArray("precisam_audio").length();
        return ainda == 0 ? "Gravei os áudios de todas as situações." : "Gravei os áudios, mas " + ainda + (ainda == 1 ? " ficou" : " ficaram") + " sem voz. Elas respondem em texto até dar certo.";
    }

    private static void enviarAudio(Context c, String id, String texto, File wav) throws Exception {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(AtendenteApp.ENDERECO + "/situacao/audio").openConnection();
            h.setConnectTimeout(3000);
            h.setReadTimeout(20000);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(wav.length());
            h.setRequestProperty("Authorization", "Bearer " + AtendenteApp.codigo(c));
            h.setRequestProperty("Content-Type", "audio/wav");
            h.setRequestProperty("X-Situacao", id);
            h.setRequestProperty("X-Texto", android.util.Base64.encodeToString(texto.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP));
            try (OutputStream o = h.getOutputStream(); InputStream fi = new java.io.FileInputStream(wav)) {
                byte[] b = new byte[8192];
                int n;
                while ((n = fi.read(b)) > 0) o.write(b, 0, n);
            }
            int r = h.getResponseCode();
            InputStream in = r < 400 ? h.getInputStream() : h.getErrorStream();
            if (in != null) try (InputStream i = in) { ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[2048]; while (i.read(b) > 0 && out.size() < 20000) out.write(b, 0, 1); }
        } finally {
            if (h != null) h.disconnect();
        }
    }

    // ---------------------------------------------------------------- chamada do WhatsApp e Não perturbe

    /** Há uma chamada do WhatsApp em andamento? Notificação de chamada do WhatsApp + o áudio do celular em modo de chamada. */
    static boolean emChamada(Context c) {
        boolean nota = false;
        for (StatusBarNotification s : Avisos.lista()) {
            String p = s.getPackageName();
            if (!ZAP[0].equals(p) && !ZAP[1].equals(p)) continue;
            Notification n = s.getNotification();
            if (Notification.CATEGORY_CALL.equals(n.category)) { nota = true; break; }
        }
        if (!nota) return false;
        try {
            int m = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getMode();
            return m == AudioManager.MODE_IN_COMMUNICATION || m == AudioManager.MODE_IN_CALL;
        } catch (Throwable e) { return false; }
    }

    /** Chamado quando uma notificação aparece ou some: confere a chamada fora da linha principal. */
    static void aoMudar(Context c) {
        if (!pronto(c) || vigiando) return;
        final Context app = c.getApplicationContext();
        vigiando = true;
        new Thread(() -> {
            try {
                // o modo do áudio muda um instante depois da notificação
                try { Thread.sleep(1500); } catch (InterruptedException e) { /* nada */ }
                long ultimo = 0;
                int vazias = 0;
                while (true) {
                    boolean agora = emChamada(app);
                    long t = System.currentTimeMillis();
                    if (agora) {
                        vazias = 0;
                        // reafirma a cada 30 s: o Atendente vence a chamada se o Lançador sumir (90 s)
                        if (!chamadaAvisada || t - ultimo >= 30_000) {
                            if (avisar(app, "chamada", true)) { chamadaAvisada = true; ultimo = t; }
                        }
                    } else {
                        if (chamadaAvisada) {
                            if (++vazias >= 2) { avisar(app, "chamada", false); chamadaAvisada = false; break; }
                        } else break;
                    }
                    try { Thread.sleep(agora ? 5_000 : 3_000); } catch (InterruptedException e) { break; }
                }
            } finally { vigiando = false; }
        }, "situacao-chamada").start();
    }

    /** Mudou o filtro de interrupções do celular (Não perturbe). */
    static void naoPerturbe(Context c, boolean ligado) {
        if (!pronto(c) || npAvisado == ligado) return;
        final Context app = c.getApplicationContext();
        new Thread(() -> { if (avisar(app, "nao_perturbe", ligado)) npAvisado = ligado; }, "situacao-np").start();
    }

    private static boolean avisar(Context c, String tipo, boolean ativa) {
        try {
            AtendenteApp.api(c, "/situacao/gatilho", new JSONObject().put("tipo", tipo).put("ativa", ativa));
            return true;
        } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- voz

    /** Ações de voz: situacao, recados, gravar_audios, passa. Devolve a frase a falar. */
    static String fazer(Context c, String f, JSONObject x) throws Exception {
        switch (f) {
            case "situacao": {
                String id = x.optString("id", "").trim().toLowerCase(java.util.Locale.ROOT);
                if (id.isEmpty()) return AtendenteApp.api(c, "/situacao", null).optString("texto");
                int horas = x.optInt("horas", 0);
                for (String[] m : Modos.LISTA) if (m[0].equals(id)) return Modos.aplicar(c, id, horas);
                JSONObject j = AtendenteApp.api(c, "/situacao", new JSONObject().put("id", id).put("horas", horas));
                if (j.optBoolean("conectado")) { if (Ausente.ligado(c)) Ausente.ligar(c, false); sincronizar(c, j); }
                return j.optString("texto", "Pronto.");
            }
            case "recados": return AtendenteApp.api(c, "/situacao/recados?marcar=1", null).optString("texto", "Nenhum recado novo.");
            case "gravar_audios": return gravarAudios(c);
            case "passa": {
                String nome = x.optString("nome", "").trim();
                if (nome.isEmpty()) throw new Exception("De quem?");
                return AtendenteApp.api(c, "/situacao/passa", new JSONObject().put("nome", nome).put("passa", x.optBoolean("passa", true))).optString("texto", "Pronto.");
            }
            default: return AtendenteApp.api(c, "/situacao", null).optString("texto");
        }
    }
}
