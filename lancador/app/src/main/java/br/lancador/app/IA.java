package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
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
import java.util.List;

/**
 * IA do lançador: Gemini da Google, com a chave da própria pessoa (fica só no celular, nas preferências "ia").
 * Mesma chamada do Linear Video (generateContent, imagem em JPEG base64). Nada de IA da Xiaomi: o HyperAI não
 * tem porta aberta para outros apps.
 */
class IA {
    static final String[] MODELOS = {"gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"};
    static final String[] NOMES_MODELOS = {"Gemini 4 Hydrogen (padrão, grátis)", "Gemini 3.5 Flash-Lite (grátis, mais simples)", "Gemini 3.8 Flash (grátis até o fim de 2026)"};

    static final String DESCREVER = "Você descreve imagens para uma pessoa cega, em português do Brasil. Comece pelo mais importante, em uma frase. "
            + "Depois diga, em frases curtas: quem ou o que aparece, onde está cada coisa (esquerda, direita, em cima, embaixo, perto, longe), cores, expressões, "
            + "e todo texto escrito, palavra por palavra. Se for uma tela de celular ou computador, diga qual app parece ser, o que está na tela e quais botões "
            + "e campos existem, de cima para baixo. Não use markdown, asteriscos nem listas com símbolos. Não suponha o gênero de ninguém: se não der para saber, "
            + "use 'a pessoa'.";
    static final String LER_TEXTO = "Transcreva todo o texto da imagem, em ordem de leitura, sem resumir e sem comentar. Se houver tabelas, leia linha por linha. "
            + "Se não houver texto, diga apenas: Não achei texto nesta imagem. Sem markdown.";
    static final String PERGUNTAR = "Você é um assistente para uma pessoa cega que usa leitor de tela, em português do Brasil. Responda direto, "
            + "em frases curtas, sem markdown, sem asteriscos e sem tabelas. Não suponha o gênero de quem pergunta.";
    static final String PAPEL = "Descreva este papel de parede para uma pessoa cega, em português do Brasil, em até 4 frases: o que mostra, as cores "
            + "e o clima da imagem (calma, alegre, escura...). Sem markdown.";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ia", Context.MODE_PRIVATE); }
    static String chave(Context c) { return prefs(c).getString("chave", "").trim(); }
    static String modelo(Context c) { return prefs(c).getString("modelo", MODELOS[0]); }

    /** Lê uma imagem de content:// já reduzida (o lado maior até max px), girada certo. */
    static Bitmap imagem(Context c, Uri u, int max) throws Exception {
        try {
            ImageDecoder.Source s = ImageDecoder.createSource(c.getContentResolver(), u);
            return ImageDecoder.decodeBitmap(s, (dec, info, src) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float esc = Math.min(1f, max / (float) Math.max(w, h));
                dec.setTargetSize(Math.max(1, Math.round(w * esc)), Math.max(1, Math.round(h * esc)));
                dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Exception e) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
            int k = 1;
            while (Math.max(o.outWidth, o.outHeight) / k > max * 2) k *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = k;
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) throw new Exception("não consegui abrir esta imagem.");
            return b;
        }
    }

    static Bitmap reduzir(Bitmap b, int max) {
        int w = b.getWidth(), h = b.getHeight();
        float esc = Math.min(1f, max / (float) Math.max(w, h));
        if (esc >= 1f) return b;
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * esc)), Math.max(1, Math.round(h * esc)), true);
    }

    /** Erro que vale tentar de novo, ou com outro modelo (Gemini sobrecarregado, fora do ar, limite do modelo). */
    static class Passageiro extends Exception { final int cod; Passageiro(int cod, String m) { super(m); this.cod = cod; } }

    /**
     * partes: String (texto) ou Bitmap (vai como JPEG). Chamar fora da linha principal.
     * Erro 503 (o Gemini sobrecarregado, comum no plano grátis), 500, 504 e 429: espera e tenta de novo;
     * se o modelo escolhido continuar sem responder, tenta os outros modelos da lista (cada um tem fila e limite próprios).
     */
    static String gemini(Context c, List<Object> partes, String instrucoes) throws Exception {
        String chave = chave(c), modelo = modelo(c);
        if (chave.isEmpty()) throw new Exception("Falta a chave do Gemini. No lançador: botão IA, Inserir a chave do Gemini.");
        JSONObject corpo = corpo(partes, instrucoes);
        java.util.List<String> fila = new java.util.ArrayList<>();
        fila.add(modelo.trim());
        for (String m : MODELOS) if (!fila.contains(m)) fila.add(m);
        Passageiro ultimo = null;
        for (int k = 0; k < fila.size(); k++) {
            for (int t = 0; t < (k == 0 ? 3 : 2); t++) {
                try { return pedir(chave, fila.get(k), corpo); }
                catch (Passageiro e) {
                    ultimo = e;
                    if (e.cod == 404 || e.cod == 429) break; // este modelo não serve agora: vai para o próximo
                    Thread.sleep(t == 0 ? 1500 : 4000);
                }
            }
        }
        if (ultimo != null && ultimo.cod == 429) throw new Exception("O Gemini pediu para esperar (limite do plano grátis, em todos os modelos). Tente daqui a um minuto.");
        if (ultimo != null && ultimo.cod == 404) throw new Exception("Nenhum modelo do Gemini foi encontrado. Confira o modelo em IA, Chave e modelo do Gemini.");
        throw new Exception("O Gemini está sobrecarregado agora (erro " + (ultimo == null ? 503 : ultimo.cod) + ", do lado da Google, não da sua chave). "
                + "Tentei de novo e com os outros modelos. Espere alguns minutos e tente outra vez.");
    }

    private static JSONObject corpo(List<Object> partes, String instrucoes) throws Exception {
        JSONArray ps = new JSONArray();
        for (Object o : partes) {
            if (o instanceof Bitmap) {
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                ((Bitmap) o).compress(Bitmap.CompressFormat.JPEG, 80, jpg);
                ps.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))));
            } else ps.put(new JSONObject().put("text", String.valueOf(o)));
        }
        return new JSONObject()
                .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instrucoes))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", ps)));
    }

    private static String pedir(String chave, String modelo, JSONObject corpo) throws Exception {
        String end = "https://generativelanguage.googleapis.com/v1beta/models/" + modelo.trim() + ":generateContent";
        HttpURLConnection h = (HttpURLConnection) new URL(end).openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(20000);
        h.setReadTimeout(120000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        h.setRequestProperty("x-goog-api-key", chave);
        try (OutputStream out = h.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = h.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String resp = ler(cod >= 400 ? h.getErrorStream() : h.getInputStream());
        h.disconnect();
        if (cod == 429 || cod == 404 || cod == 500 || cod == 502 || cod == 503 || cod == 504) throw new Passageiro(cod, mensagem(resp));
        if (cod == 400 && resp.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida. Confira se colou a chave inteira.");
        if (cod == 403) throw new Exception("O Gemini recusou a chave (erro 403): " + mensagem(resp));
        if (cod >= 400) throw new Exception("O Gemini respondeu com erro " + cod + ": " + mensagem(resp));
        JSONObject r = new JSONObject(resp);
        JSONArray cand = r.optJSONArray("candidates");
        if (cand == null || cand.length() == 0) {
            JSONObject fb = r.optJSONObject("promptFeedback");
            throw new Exception("O Gemini não respondeu" + (fb != null ? " (" + fb.optString("blockReason") + ")" : "") + ".");
        }
        JSONObject cont = cand.getJSONObject(0).optJSONObject("content");
        JSONArray rp = cont == null ? null : cont.optJSONArray("parts");
        StringBuilder sb = new StringBuilder();
        if (rp != null) for (int i = 0; i < rp.length(); i++) {
            JSONObject p = rp.optJSONObject(i);
            if (p != null && !p.optBoolean("thought") && p.has("text")) sb.append(p.optString("text"));
        }
        String t = sb.toString().replace("*", "").replace("#", "").trim();
        if (t.isEmpty()) throw new Exception("O Gemini respondeu vazio. Tente de novo.");
        return t;
    }

    private static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    private static String mensagem(String resposta) {
        try {
            JSONObject e = new JSONObject(resposta).optJSONObject("error");
            if (e != null) return e.optString("message", resposta);
        } catch (Exception ignorado) { /* não é JSON */ }
        return resposta.length() > 300 ? resposta.substring(0, 300) : resposta;
    }
}
