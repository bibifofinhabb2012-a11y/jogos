package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Gradium (a empresa do Phonon): clona uma voz com ~10 s de áudio e devolve o arquivo da voz,
 * que daí em diante roda no celular sem internet. Também baixa as vozes desenhadas no Gradium Studio.
 * A chave da API é da pessoa (criada de graça no Gradium Studio) e fica só no celular.
 */
final class Gradium {
    private Gradium() {}
    private static final String API = "https://api.gradium.ai/api";

    static String chave(Context c) { return c.getSharedPreferences("orfeu", 0).getString("gradium", ""); }

    private static HttpURLConnection abrir(Context c, String caminho, String metodo) throws Exception {
        String k = chave(c);
        if (k.isEmpty()) throw new Exception("falta a chave da Gradium (Chaves)");
        HttpURLConnection h = (HttpURLConnection) new URL(API + caminho).openConnection();
        h.setRequestMethod(metodo);
        h.setConnectTimeout(20000);
        h.setReadTimeout(90000);
        h.setRequestProperty("x-api-key", k);
        return h;
    }

    private static byte[] ler(HttpURLConnection h) throws Exception {
        int cod = h.getResponseCode();
        InputStream in = cod < 400 ? h.getInputStream() : h.getErrorStream();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (in != null) { byte[] b = new byte[1 << 15]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
        if (cod >= 400) {
            String msg = o.toString("UTF-8");
            try { msg = new JSONObject(msg).optString("detail", msg); } catch (Exception e) { /* texto */ }
            if (cod == 401 || cod == 403) throw new Exception("a Gradium recusou a chave: confira em Chaves");
            throw new Exception("Gradium " + cod + ": " + msg);
        }
        return o.toByteArray();
    }

    /** Clona: manda o WAV, espera a voz ficar pronta, baixa o arquivo. Devolve o nome da voz no Phonon. */
    static String clonar(Context c, File wav, String nome, String lingua) throws Exception {
        String limite = "----orfeu" + System.nanoTime();
        HttpURLConnection h = abrir(c, "/voices/", "POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + limite);
        try (OutputStream o = h.getOutputStream()) {
            campo(o, limite, "name", nome);
            campo(o, limite, "language", lingua);
            campo(o, limite, "start_s", "0");
            o.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"audio_file\"; filename=\"amostra.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            o.write(Files.readAllBytes(wav.toPath()));
            o.write(("\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        JSONObject r = new JSONObject(new String(ler(h), StandardCharsets.UTF_8));
        String uid = r.optString("uid", "");
        if (uid.isEmpty()) throw new Exception("a Gradium não clonou: " + r.optString("error", "sem motivo"));
        for (int i = 0; i < 60; i++) {
            JSONObject e = new JSONObject(new String(ler(abrir(c, "/voices/embeddings/" + uid + "/default", "GET")), StandardCharsets.UTF_8));
            if (e.optBoolean("found")) return baixar(c, uid);
            Thread.sleep(2000);
        }
        throw new Exception("a voz ainda não ficou pronta; tente baixar depois pela lista da sua conta");
    }

    /** Baixa o arquivo de uma voz da conta (clonada ou desenhada). */
    static String baixar(Context c, String uid) throws Exception {
        byte[] b = ler(abrir(c, "/voices/embeddings/" + uid + "/default/blob?as_safetensors=1", "GET"));
        String nome = "g_" + uid.replaceAll("[^A-Za-z0-9_-]", "");
        File f = new File(Modelos.vozesPhonon(c), nome + ".safetensors");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); }
        Motores.soltar(); // recarrega o Phonon com a voz nova
        return nome;
    }

    /** As vozes da conta Gradium: [{uid, nome, lingua, descricao}]. */
    static JSONArray lista(Context c) throws Exception {
        JSONArray l = new JSONArray(new String(ler(abrir(c, "/voices/?limit=0", "GET")), StandardCharsets.UTF_8));
        JSONArray r = new JSONArray();
        for (int i = 0; i < l.length(); i++) {
            JSONObject v = l.optJSONObject(i);
            if (v == null) continue;
            r.put(new JSONObject().put("uid", v.optString("uid")).put("nome", v.optString("name"))
                    .put("lingua", v.optString("language", "")).put("descricao", v.optString("description", "")));
        }
        return r;
    }

    private static void campo(OutputStream o, String limite, String nome, String valor) throws Exception {
        o.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + nome + "\"\r\n\r\n" + valor + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
