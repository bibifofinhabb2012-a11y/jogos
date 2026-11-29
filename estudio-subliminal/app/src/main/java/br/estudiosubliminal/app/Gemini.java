package br.estudiosubliminal.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Voz neural do Gemini (API Interactions do Google). A chave de API é de quem usa:
 * fica só no celular e vai direto para o Google, em nenhum outro lugar.
 * Responde à página por window.vozPronta(id, wavBase64) ou window.vozErro(id, motivo).
 * Quando o Google pede para esperar (limite do plano grátis), o motivo começa com "LIMITE:segundos:".
 */
public class Gemini {
    private static final String ENDERECO = "https://generativelanguage.googleapis.com/v1beta/interactions";

    static void sintetizar(MainActivity tela, String id, String chave, String modelo, String voz, String estilo, String texto) {
        new Thread(() -> {
            String idJs = JSONObject.quote(id);
            try {
                byte[] wav = pedir(chave, modelo, voz, estilo, texto);
                String b64 = Base64.encodeToString(wav, Base64.NO_WRAP);
                tela.js("window.vozPronta && window.vozPronta(" + idJs + ",'" + b64 + "')");
            } catch (Exception e) {
                tela.js("window.vozErro && window.vozErro(" + idJs + "," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        }, "gemini").start();
    }

    private static byte[] pedir(String chave, String modelo, String voz, String estilo, String texto) throws Exception {
        JSONObject parteTexto = new JSONObject().put("type", "text").put("text", texto);
        if (estilo != null && !estilo.isEmpty()) {
            parteTexto.put("annotations", new JSONArray().put(new JSONObject().put("type", "speech_metadata").put("style", estilo)));
        }
        JSONObject corpo = new JSONObject()
                .put("model", modelo)
                .put("input", new JSONArray().put(new JSONObject().put("type", "user_input").put("content", new JSONArray().put(parteTexto))))
                .put("response_format", new JSONObject().put("type", "audio").put("mime_type", "audio/wav"))
                .put("generation_config", new JSONObject().put("speech_config", new JSONArray().put(new JSONObject().put("voice", voz))));

        HttpURLConnection c = (HttpURLConnection) new URL(ENDERECO).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("x-goog-api-key", chave);
        try (OutputStream out = c.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }

        int codigo;
        try { codigo = c.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet: o Gemini precisa de conexão para gerar a voz."); }
        String resposta = ler(codigo >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();

        if (codigo == 429) throw new Exception("LIMITE:" + esperaSugerida(resposta) + ":" + mensagem(resposta));
        if (codigo == 400 && resposta.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida. Confira se colou a chave inteira.");
        if (codigo == 401 || codigo == 403) throw new Exception("O Google recusou a chave (" + codigo + "): " + mensagem(resposta));
        if (codigo >= 400) throw new Exception("O Gemini respondeu com erro " + codigo + ": " + mensagem(resposta));

        byte[] audio = acharAudio(new JSONObject(resposta));
        if (audio == null) throw new Exception("O Gemini respondeu, mas sem áudio. Tente de novo ou troque o estilo.");
        // se vier PCM puro, embrulha num WAV de 24 kHz, mono, 16 bits
        if (audio.length < 4 || audio[0] != 'R' || audio[1] != 'I' || audio[2] != 'F' || audio[3] != 'F') audio = embrulharWav(audio, 24000);
        return audio;
    }

    /** Procura o áudio na resposta: steps[].content[] do tipo audio (o último), ou o formato antigo candidates[].content.parts[].inlineData. */
    private static byte[] acharAudio(JSONObject r) {
        String dados = null;
        JSONArray passos = r.optJSONArray("steps");
        if (passos != null) {
            for (int i = 0; i < passos.length(); i++) {
                JSONArray cont = passos.optJSONObject(i) == null ? null : passos.optJSONObject(i).optJSONArray("content");
                if (cont == null) continue;
                for (int k = 0; k < cont.length(); k++) {
                    JSONObject o = cont.optJSONObject(k);
                    if (o != null && "audio".equals(o.optString("type")) && o.has("data")) dados = o.optString("data");
                }
            }
        }
        if (dados == null) {
            JSONObject saida = r.optJSONObject("output_audio");
            if (saida != null) dados = saida.optString("data", null);
        }
        if (dados == null) {
            JSONArray cand = r.optJSONArray("candidates");
            if (cand != null && cand.length() > 0) {
                JSONObject cont = cand.optJSONObject(0).optJSONObject("content");
                JSONArray partes = cont == null ? null : cont.optJSONArray("parts");
                if (partes != null) for (int k = 0; k < partes.length(); k++) {
                    JSONObject in = partes.optJSONObject(k).optJSONObject("inlineData");
                    if (in != null) dados = in.optString("data");
                }
            }
        }
        if (dados == null || dados.isEmpty()) return null;
        return Base64.decode(dados, Base64.DEFAULT);
    }

    private static byte[] embrulharWav(byte[] pcm, int taxa) {
        ByteBuffer h = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + pcm.length).put("WAVE".getBytes(StandardCharsets.US_ASCII));
        h.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(taxa).putInt(taxa * 2).putShort((short) 2).putShort((short) 16);
        h.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(pcm.length).put(pcm);
        return h.array();
    }

    private static String mensagem(String resposta) {
        try {
            JSONObject e = new JSONObject(resposta).optJSONObject("error");
            if (e != null) return e.optString("message", resposta);
        } catch (Exception ignorado) { /* não é JSON */ }
        return resposta.length() > 300 ? resposta.substring(0, 300) : resposta;
    }

    /** O Google costuma dizer quanto esperar (retryDelay "37s"); sem isso, 30 segundos. */
    private static int esperaSugerida(String resposta) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"retryDelay\"\\s*:\\s*\"(\\d+)").matcher(resposta);
        return m.find() ? Math.max(1, Integer.parseInt(m.group(1))) : 30;
    }

    private static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
