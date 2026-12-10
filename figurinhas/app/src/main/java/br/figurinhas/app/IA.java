package br.figurinhas.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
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

/**
 * A IA que descreve as figurinhas: Gemini (Google) ou Groq, com a chave da pessoa (as duas têm uso grátis).
 * A chave fica só neste celular.
 */
final class IA {
    private IA() {}

    static final String[] GEMINI = {"gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash"};
    static final String[] GROQ = {"meta-llama/llama-4-scout-17b-16e-instruct", "meta-llama/llama-4-maverick-17b-128e-instruct"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ia", Context.MODE_PRIVATE); }
    static boolean eGroq(Context c) { return "groq".equals(prefs(c).getString("provedor", "gemini")); }
    static String chave(Context c) { return prefs(c).getString(eGroq(c) ? "chave_groq" : "chave", "").trim(); }
    static String servico(Context c) { return eGroq(c) ? "Groq" : "Gemini"; }

    /** Guarda a chave colada; reconhece o serviço pelo começo dela. */
    static void guardar(Context c, String chave) {
        chave = chave.trim();
        SharedPreferences.Editor e = prefs(c).edit();
        if (chave.startsWith("gsk_")) e.putString("provedor", "groq");
        else if (chave.startsWith("AIza")) e.putString("provedor", "gemini");
        e.apply();
        prefs(c).edit().putString(eGroq(c) ? "chave_groq" : "chave", chave).apply();
    }

    static final class Passageiro extends Exception { final int cod; Passageiro(int c, String m) { super(m); cod = c; } }

    /** Pergunta com imagens. Chamar fora da linha principal. */
    static String perguntar(Context c, List<Bitmap> imagens, String pedido, String instrucoes) throws Exception {
        String chave = chave(c);
        if (chave.isEmpty()) throw new Exception("Falta a chave da IA. Toque em Ajustes, Chave da IA.");
        Exception ultimo = null;
        String[] modelos = eGroq(c) ? GROQ : GEMINI;
        for (String m : modelos) {
            for (int t = 0; t < 2; t++) {
                try { return eGroq(c) ? groq(chave, m, imagens, pedido, instrucoes) : gemini(chave, m, imagens, pedido, instrucoes); }
                catch (Passageiro e) {
                    ultimo = e;
                    if (e.cod == 404 || e.cod == 400) break;
                    Thread.sleep(t == 0 ? 1500 : 3000);
                }
            }
        }
        if (ultimo instanceof Passageiro && ((Passageiro) ultimo).cod == 429) throw new Exception("A IA pediu para esperar (limite do plano grátis). Tente daqui a um minuto.");
        throw new Exception("A IA não respondeu" + (ultimo != null ? ": " + ultimo.getMessage() : "") + ". Tente de novo.");
    }

    private static String jpeg(Bitmap b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        Bitmap fundo = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(fundo);
        cv.drawColor(0xFFFFFFFF); // figurinha transparente: fundo branco para a IA ver bem
        cv.drawBitmap(b, 0, 0, null);
        fundo.compress(Bitmap.CompressFormat.JPEG, 85, o);
        fundo.recycle();
        return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }

    private static String gemini(String chave, String modelo, List<Bitmap> imagens, String pedido, String instr) throws Exception {
        JSONArray ps = new JSONArray();
        for (Bitmap b : imagens) ps.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", jpeg(b))));
        ps.put(new JSONObject().put("text", pedido));
        JSONObject corpo = new JSONObject()
                .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instr))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", ps)));
        HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + modelo + ":generateContent").openConnection();
        h.setRequestProperty("x-goog-api-key", chave);
        String resp = enviar(h, corpo);
        JSONArray cand = new JSONObject(resp).optJSONArray("candidates");
        if (cand == null || cand.length() == 0) throw new Exception("a IA não quis descrever esta imagem");
        JSONObject cont = cand.getJSONObject(0).optJSONObject("content");
        JSONArray rp = cont == null ? null : cont.optJSONArray("parts");
        StringBuilder sb = new StringBuilder();
        if (rp != null) for (int i = 0; i < rp.length(); i++) {
            JSONObject p = rp.optJSONObject(i);
            if (p != null && !p.optBoolean("thought") && p.has("text")) sb.append(p.optString("text"));
        }
        if (sb.length() == 0) throw new Passageiro(503, "resposta vazia");
        return sb.toString().trim();
    }

    private static String groq(String chave, String modelo, List<Bitmap> imagens, String pedido, String instr) throws Exception {
        JSONArray cont = new JSONArray();
        for (Bitmap b : imagens) cont.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + jpeg(b))));
        cont.put(new JSONObject().put("type", "text").put("text", pedido));
        JSONObject corpo = new JSONObject().put("model", modelo).put("temperature", 0.4).put("messages", new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", instr))
                .put(new JSONObject().put("role", "user").put("content", cont)));
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.groq.com/openai/v1/chat/completions").openConnection();
        h.setRequestProperty("Authorization", "Bearer " + chave);
        String resp = enviar(h, corpo);
        JSONArray esc = new JSONObject(resp).optJSONArray("choices");
        JSONObject m = esc == null || esc.length() == 0 ? null : esc.getJSONObject(0).optJSONObject("message");
        String t = m == null ? "" : m.optString("content", "").replaceAll("(?s)<think>.*?</think>", "").trim();
        if (t.isEmpty()) throw new Passageiro(503, "resposta vazia");
        return t;
    }

    private static String enviar(HttpURLConnection h, JSONObject corpo) throws Exception {
        h.setRequestMethod("POST");
        h.setConnectTimeout(20000);
        h.setReadTimeout(120000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        try (OutputStream o = h.getOutputStream()) { o.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = h.getResponseCode(); } catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 401 || (cod == 400 && resp.contains("API_KEY_INVALID"))) throw new Exception("A chave da IA não foi aceita. Confira se colou a chave inteira.");
        if (cod == 403) throw new Exception("A IA recusou a chave (erro 403).");
        if (cod == 429 || cod == 404 || cod == 400 || cod >= 500) throw new Passageiro(cod, "erro " + cod);
        if (cod >= 400) throw new Exception("A IA respondeu com erro " + cod + ".");
        return resp;
    }

    private static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    // ---------------------------------------------------------------- descrever figurinhas

    static final String INSTR = "Você descreve figurinhas de WhatsApp para pessoas cegas, em português do Brasil. "
            + "Responda SÓ com um JSON: {\"descricao\":\"...\",\"texto_na_imagem\":\"...\",\"emojis\":[\"...\"]}. "
            + "descricao: uma frase curta e viva, no presente, dizendo quem ou o que aparece, a expressão e o que está fazendo, "
            + "como 'O diabo sorrindo maliciosamente com uma caneca de chope na mão'. Não comece com 'Figurinha', 'Imagem', 'Foto' nem 'Uma imagem de'. "
            + "Não leia o texto escrito na imagem dentro da descricao. Não suponha o gênero de pessoas quando não der para ver. "
            + "texto_na_imagem: o texto exato escrito na imagem, ou vazio. emojis: de 1 a 3 emojis que combinam com o sentimento.";

    /** Descreve: devolve {descricao, texto_na_imagem, emojis}. limite = tamanho máximo da descrição. */
    static JSONObject descrever(Context c, List<Bitmap> imagens, int limite, String jaEscrito) throws Exception {
        String pedido = (imagens.size() > 1 ? "Estes são quadros de uma figurinha animada, em ordem. Descreva a cena e o movimento. " : "Descreva esta figurinha. ")
                + "A descricao deve ter no máximo " + limite + " caracteres"
                + (jaEscrito == null || jaEscrito.isEmpty() ? "." : ", e depois dela ainda vai entrar o texto: Escrito: " + jaEscrito + ". Deixe espaço para isso.");
        return json(perguntar(c, imagens, pedido, INSTR));
    }

    /** Uma frase curta sobre um quadro de vídeo, para escolher o quadro. */
    static String quadro(Context c, Bitmap b) throws Exception {
        List<Bitmap> l = new ArrayList<>();
        l.add(b);
        return perguntar(c, l, "Descreva este quadro de vídeo em até 15 palavras: quem aparece, a expressão e o que está fazendo. Responda só a frase.",
                "Você descreve imagens para pessoas cegas, em português do Brasil, curto e direto. Não suponha o gênero quando não der para ver.")
                .replace("\n", " ").trim();
    }

    /** Encurta um texto de acessibilidade que passou do limite. */
    static String encurtar(Context c, String texto, int limite) throws Exception {
        return perguntar(c, new ArrayList<>(), "Encurte esta descrição de figurinha para no máximo " + limite + " caracteres, sem perder o essencial. "
                + "Mantenha a parte 'Escrito:' com o texto exato, se houver. Responda só a descrição nova.\n\n" + texto,
                "Você escreve descrições curtas de imagens para pessoas cegas, em português do Brasil.").replace("\n", " ").trim();
    }

    static JSONObject json(String t) throws Exception {
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return new JSONObject().put("descricao", t.replace("\n", " ").trim()).put("texto_na_imagem", "").put("emojis", new JSONArray());
        return new JSONObject(t.substring(a, b + 1));
    }
}
