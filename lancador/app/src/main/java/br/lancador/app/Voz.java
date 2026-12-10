package br.lancador.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * A voz da assistente (1.6). Fala o que a assistente diz (respostas, "quer responder?", rotinas) com a voz escolhida:
 * leitor de tela / voz do Android (Fala), Gemini (vozes naturais, com a chave do Gemini) ou ElevenLabs (vozes prontas
 * ou uma voz clonada, com chave própria). Sem internet ou com erro, cai na voz do Android, para nunca ficar calada.
 * Leituras rápidas (câmera, bússola) continuam na Fala, que não espera a internet.
 */
final class Voz {
    private Voz() {}

    private static final LinkedBlockingQueue<Object[]> fila = new LinkedBlockingQueue<>();
    private static Thread fio;
    private static volatile AudioTrack tocando;
    private static volatile long geracao = 0;
    private static volatile boolean ocupada = false;

    /** 2.2: ainda falando (fila, síntese, som tocando ou a voz do Android)? */
    static boolean falando() { return !fila.isEmpty() || ocupada || tocando != null || Fala.falando(); }

    /** Fala com a voz da assistente. interromper: corta o que estava falando. */
    static void dizer(Context c, String t) { dizer(c, t, false); }

    static synchronized void dizer(Context c, String t, boolean interromper) {
        if (t == null || t.trim().isEmpty()) return;
        String v = Persona.voz(c);
        if (v.equals("leitor") || v.equals("sistema")) { Fala.falar(c, t, interromper); return; }
        if (interromper) calar();
        fila.add(new Object[]{c.getApplicationContext(), t.trim(), geracao});
        if (fio == null || !fio.isAlive()) {
            fio = new Thread(Voz::laco, "voz");
            fio.start();
        }
    }

    static synchronized void calar() {
        geracao++;
        fila.clear();
        AudioTrack a = tocando;
        if (a != null) try { a.pause(); a.flush(); } catch (Exception e) { /* nada */ }
        Fala.calar();
    }

    private static void laco() {
        while (true) {
            Object[] x;
            try { x = fila.poll(30, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { return; }
            if (x == null) return;
            Context c = (Context) x[0];
            String t = (String) x[1];
            long g = (long) x[2];
            if (g != geracao) continue;
            ocupada = true;
            try {
                byte[] pcm = sintetizar(c, t);
                if (g != geracao) continue;
                if (Persona.somAntes(c)) tocar(c, sino(), g);
                tocar(c, pcm, g);
            } catch (Exception e) {
                if (g == geracao) Fala.falar(c, t);
            } finally { ocupada = false; }
        }
    }

    /** PCM 16 bits, 24 kHz, mono. */
    static byte[] sintetizar(Context c, String t) throws Exception {
        String v = Persona.voz(c);
        if (v.equals("eleven")) return eleven(c, t);
        return gemini(c, t);
    }

    // ---------------------------------------------------------------- Tocar

    /**
     * 1.8 e 1.9: limpa o começo e o fim do áudio. A voz do Gemini às vezes termina com um chiado ou um arranhado
     * (ruído com muitas passagens por zero e pouca energia, depois da última fala); e o som que acaba ou começa de
     * repente estala. Corta o que vem depois da última fala de verdade, sobe o volume nos primeiros 10 ms, desce suave
     * nos últimos 80 ms e termina com 500 ms de silêncio (cobre a demora do som no fone Bluetooth).
     */
    static byte[] limparFim(byte[] pcm) {
        int n = pcm.length / 2;
        if (n < 2400) return pcm;
        short[] a = new short[n];
        for (int k = 0; k < n; k++) a[k] = (short) ((pcm[2 * k] & 0xff) | (pcm[2 * k + 1] << 8));
        // tira o desvio do zero (DC): com ele, até o silêncio do fim dá um degrau
        long somaDc = 0;
        for (short v : a) somaDc += v;
        int dc = (int) (somaDc / n);
        int jan = 480; // 20 ms a 24 kHz
        int nj = n / jan;
        double[] rms = new double[nj];
        double[] zcr = new double[nj];
        double maior = 0;
        for (int j = 0; j < nj; j++) {
            double soma = 0;
            int cruza = 0;
            for (int k = j * jan; k < (j + 1) * jan; k++) {
                double v = a[k] - dc;
                soma += v * v;
                if (k > j * jan && ((a[k] - dc) >= 0) != ((a[k - 1] - dc) >= 0)) cruza++;
            }
            rms[j] = Math.sqrt(soma / jan);
            zcr[j] = cruza / (double) jan;
            maior = Math.max(maior, rms[j]);
        }
        // fala: energia acima de 6% da maior e não ser ruído (ruído: cruza o zero o tempo todo e é fraco)
        double limite = maior * 0.06;
        boolean[] fala = new boolean[nj];
        for (int j = 0; j < nj; j++) fala[j] = rms[j] > limite && !(zcr[j] > 0.35 && rms[j] < maior * 0.15);
        // a última fala de verdade: duas janelas seguidas (um estalo sozinho não conta)
        int ultima = nj - 1;
        for (int j = nj - 1; j > 0; j--) { if (fala[j] && fala[j - 1]) { ultima = j; break; } }
        int fim = Math.min(n, (ultima + 1) * jan + 2400); // mais 100 ms de respiro (o fim da última sílaba)
        int fade = Math.min(1920, fim);                    // 80 ms descendo
        int sobe = Math.min(240, fim / 4);                 // 10 ms subindo
        int silencio = 12000;                              // 500 ms
        byte[] r = new byte[(fim + silencio) * 2];
        for (int k = 0; k < fim; k++) {
            double v = a[k] - dc;
            int d = fim - k;
            if (d < fade) { double x = d / (double) fade; v *= x * x; }
            if (k < sobe) v *= k / (double) sobe;
            int s = (int) Math.max(-32768, Math.min(32767, Math.round(v)));
            r[2 * k] = (byte) s;
            r[2 * k + 1] = (byte) (s >> 8);
        }
        return r;
    }

    private static void tocar(Context c, byte[] pcm, long g) {
        if (pcm == null || pcm.length < 2) return;
        if ((pcm.length & 1) == 1) pcm = java.util.Arrays.copyOf(pcm, pcm.length - 1);
        pcm = limparFim(pcm);
        AudioTrack a = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        tocando = a;
        boolean inteiro = false;
        try {
            // 1.9: escreve um pouco antes de tocar, para o som não começar faltando dados (falta de dados estala)
            int pos = a.write(pcm, 0, Math.min(pcm.length, 9600), AudioTrack.WRITE_NON_BLOCKING);
            if (pos < 0) pos = 0;
            a.play();
            while (pos < pcm.length && g == geracao) {
                int n = a.write(pcm, pos, Math.min(4096, pcm.length - pos));
                if (n <= 0) break;
                pos += n;
            }
            if (g == geracao && pos >= pcm.length) {
                // 1.9: no fim natural, stop() deixa tocar o que falta (o silêncio do fim) em vez de cortar com flush
                a.stop();
                inteiro = true;
                long fim = System.currentTimeMillis() + (pcm.length / 48) + 600;
                while (g == geracao && System.currentTimeMillis() < fim && a.getPlaybackHeadPosition() < pcm.length / 2) Thread.sleep(30);
                if (g == geracao) Thread.sleep(150);
            }
        } catch (Exception e) { /* nada */ }
        finally {
            // interrompida: já está no silêncio? não; corta (o pause desce o volume antes de parar)
            if (!inteiro || g != geracao) try { a.pause(); a.flush(); a.stop(); } catch (Exception e) { /* nada */ }
            a.release();
            if (tocando == a) tocando = null;
        }
    }

    /** Um sininho curto e suave, antes da assistente falar (o som próprio dela). */
    static byte[] sino() {
        int taxa = 24000, n = taxa * 22 / 100;
        byte[] b = new byte[n * 2];
        for (int k = 0; k < n; k++) {
            double t = k / (double) taxa;
            double f = k < n / 2 ? 880 : 1318.5;
            double env = Math.exp(-((k % (n / 2)) / (double) (n / 2)) * 4) * Math.min(1, (k % (n / 2)) / 60.0);
            short s = (short) (Math.sin(2 * Math.PI * f * t) * 5000 * env);
            b[2 * k] = (byte) s; b[2 * k + 1] = (byte) (s >> 8);
        }
        return b;
    }

    // ---------------------------------------------------------------- Gemini

    private static final String[] TTS_CONHECIDOS = {"gemini-2.5-flash-preview-tts", "gemini-2.5-pro-preview-tts"};

    /** Os modelos do Gemini que esta chave enxerga, com os métodos de cada um (guardado por um dia). */
    static List<String[]> modelosGemini(Context c) throws Exception {
        android.content.SharedPreferences p = Persona.prefs(c);
        String guardado = p.getString("modelos", "");
        if (!guardado.isEmpty() && System.currentTimeMillis() - p.getLong("modelos_quando", 0) < 86400000L) return lerModelos(guardado);
        String chave = IA.chaveGemini(c);
        if (chave.isEmpty()) throw new Exception("falta a chave do Gemini.");
        JSONArray todos = new JSONArray();
        String pagina = "";
        for (int k = 0; k < 5; k++) {
            HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200" + (pagina.isEmpty() ? "" : "&pageToken=" + pagina)).openConnection();
            h.setRequestProperty("x-goog-api-key", chave);
            h.setConnectTimeout(15000);
            h.setReadTimeout(30000);
            int cod = h.getResponseCode();
            String r = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
            if (cod >= 400) throw new Exception("erro " + cod + " ao listar os modelos.");
            JSONObject o = new JSONObject(r);
            JSONArray ms = o.optJSONArray("models");
            if (ms != null) for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.getJSONObject(i);
                todos.put(new JSONObject().put("n", m.optString("name").replace("models/", "")).put("m", m.optJSONArray("supportedGenerationMethods") == null ? "" : m.optJSONArray("supportedGenerationMethods").toString()));
            }
            pagina = o.optString("nextPageToken");
            if (pagina.isEmpty()) break;
        }
        p.edit().putString("modelos", todos.toString()).putLong("modelos_quando", System.currentTimeMillis()).apply();
        return lerModelos(todos.toString());
    }

    private static List<String[]> lerModelos(String s) throws Exception {
        List<String[]> l = new ArrayList<>();
        JSONArray a = new JSONArray(s);
        for (int k = 0; k < a.length(); k++) l.add(new String[]{a.getJSONObject(k).optString("n"), a.getJSONObject(k).optString("m")});
        return l;
    }

    /** O modelo de voz do Gemini: o escolhido, senão o mais novo com "tts" no nome. */
    static String modeloTts(Context c) {
        String m = Persona.prefs(c).getString("modelo_tts", "");
        if (!m.isEmpty()) return m;
        try {
            String melhor = "";
            for (String[] x : modelosGemini(c)) if (x[0].contains("tts") && x[0].contains("flash") && x[0].compareTo(melhor) > 0) melhor = x[0];
            if (melhor.isEmpty()) for (String[] x : modelosGemini(c)) if (x[0].contains("tts") && x[0].compareTo(melhor) > 0) melhor = x[0];
            if (!melhor.isEmpty()) return melhor;
        } catch (Exception e) { /* usa o conhecido */ }
        return TTS_CONHECIDOS[0];
    }

    private static String estilo(Context c) {
        switch (Persona.jeito(c)) {
            case "divertido": return "Fale de um jeito alegre e bem-humorado, em português do Brasil: ";
            case "direto": return "Fale de um jeito claro e natural, em português do Brasil: ";
            case "calmo": return "Fale de um jeito calmo e sereno, em português do Brasil: ";
            default: return "Fale de um jeito caloroso e próximo, em português do Brasil: ";
        }
    }

    static byte[] gemini(Context c, String t) throws Exception {
        String chave = IA.chaveGemini(c);
        if (chave.isEmpty()) throw new Exception("falta a chave do Gemini.");
        JSONObject corpo = new JSONObject()
                .put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", estilo(c) + t)))))
                .put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"))
                        .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", Persona.vozGemini(c))))));
        Exception ultimo = null;
        List<String> modelos = new ArrayList<>();
        modelos.add(modeloTts(c));
        for (String m : TTS_CONHECIDOS) if (!modelos.contains(m)) modelos.add(m);
        for (String m : modelos) {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent").openConnection();
                h.setRequestMethod("POST");
                h.setConnectTimeout(15000);
                h.setReadTimeout(60000);
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                h.setRequestProperty("x-goog-api-key", chave);
                try (OutputStream o = h.getOutputStream()) { o.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
                int cod = h.getResponseCode();
                String r = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
                if (cod >= 400) { ultimo = new Exception("a voz do Gemini respondeu erro " + cod); continue; }
                JSONArray parts = new JSONObject(r).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                ByteArrayOutputStream pcm = new ByteArrayOutputStream();
                for (int k = 0; k < parts.length(); k++) {
                    JSONObject d = parts.getJSONObject(k).optJSONObject("inlineData");
                    if (d != null) pcm.write(Base64.decode(d.optString("data"), Base64.DEFAULT));
                }
                if (pcm.size() > 0) return pcm.toByteArray();
                ultimo = new Exception("a voz do Gemini veio vazia");
            } catch (java.io.IOException e) { ultimo = e; }
        }
        throw ultimo == null ? new Exception("sem voz") : ultimo;
    }

    // ---------------------------------------------------------------- ElevenLabs

    static String chaveEleven(Context c) { return Persona.prefs(c).getString("eleven_chave", "").trim(); }

    static byte[] eleven(Context c, String t) throws Exception {
        String chave = chaveEleven(c), voz = Persona.prefs(c).getString("eleven_voz", "");
        if (chave.isEmpty() || voz.isEmpty()) throw new Exception("falta a chave ou a voz do ElevenLabs.");
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.elevenlabs.io/v1/text-to-speech/" + voz + "?output_format=pcm_24000").openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(15000);
        h.setReadTimeout(60000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        h.setRequestProperty("xi-api-key", chave);
        JSONObject corpo = new JSONObject().put("text", t).put("model_id", Persona.prefs(c).getString("eleven_modelo", "eleven_multilingual_v2"));
        try (OutputStream o = h.getOutputStream()) { o.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod = h.getResponseCode();
        if (cod >= 400) {
            String r = ler(h.getErrorStream());
            throw new Exception("o ElevenLabs respondeu erro " + cod + (cod == 401 ? " (chave)" : cod == 402 || r.contains("quota") ? " (créditos acabaram)" : ""));
        }
        InputStream in = h.getInputStream();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        return o.toByteArray();
    }

    /** As vozes da conta do ElevenLabs: {id, nome, tipo}. */
    static List<String[]> vozesEleven(Context c) throws Exception {
        String chave = chaveEleven(c);
        if (chave.isEmpty()) throw new Exception("falta a chave do ElevenLabs.");
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.elevenlabs.io/v1/voices").openConnection();
        h.setRequestProperty("xi-api-key", chave);
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        int cod = h.getResponseCode();
        String r = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        if (cod >= 400) throw new Exception("o ElevenLabs respondeu erro " + cod + (cod == 401 ? ": confira a chave" : ""));
        JSONArray a = new JSONObject(r).optJSONArray("voices");
        List<String[]> l = new ArrayList<>();
        if (a != null) for (int k = 0; k < a.length(); k++) {
            JSONObject v = a.getJSONObject(k);
            l.add(new String[]{v.optString("voice_id"), v.optString("name"), v.optString("category")});
        }
        return l;
    }

    /** Clona uma voz (clonagem instantânea do ElevenLabs) com gravações da pessoa que deu permissão. Devolve o id. */
    static String clonarEleven(Context c, String nome, List<Uri> arquivos) throws Exception {
        String chave = chaveEleven(c);
        if (chave.isEmpty()) throw new Exception("falta a chave do ElevenLabs.");
        String limite = "----lancador" + System.nanoTime();
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.elevenlabs.io/v1/voices/add").openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(20000);
        h.setReadTimeout(180000);
        h.setDoOutput(true);
        h.setRequestProperty("xi-api-key", chave);
        h.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + limite);
        try (OutputStream o = h.getOutputStream()) {
            campo(o, limite, "name", nome);
            campo(o, limite, "remove_background_noise", "true");
            int k = 0;
            for (Uri u : arquivos) {
                String mime = c.getContentResolver().getType(u);
                o.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\"amostra" + (k++) + "\"\r\nContent-Type: "
                        + (mime == null ? "audio/mpeg" : mime) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                try (InputStream in = c.getContentResolver().openInputStream(u)) {
                    if (in == null) continue;
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                o.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            o.write(("--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        int cod = h.getResponseCode();
        String r = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        if (cod >= 400) {
            String m = r;
            try { JSONObject d = new JSONObject(r).optJSONObject("detail"); if (d != null) m = d.optString("message", r); } catch (Exception e) { /* nada */ }
            throw new Exception("o ElevenLabs não clonou (erro " + cod + "): " + (m.length() > 200 ? m.substring(0, 200) : m));
        }
        return new JSONObject(r).optString("voice_id");
    }

    private static void campo(OutputStream o, String limite, String nome, String valor) throws Exception {
        o.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + nome + "\"\r\n\r\n" + valor + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }
}
