package br.tarotacessivel.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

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
 * Lê a carta fotografada sem ajuda: o nome impresso, qual nome da lista do baralho ela é, e quanto girar
 * para ficar em pé. Gemini generateContent, chave da pessoa (fica só no celular).
 * Resposta: window.cartaLida(json, erro), json = {nome, lista, giro, legivel, problema}.
 */
class Gemini {
    static void lerCarta(MainActivity tela, String chave, String modelo, String nomesJson) {
        Baralhos.fila.execute(() -> {
            try {
                File f = tela.sozinha.arquivo();
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b == null) throw new Exception("não achei a foto");
                b = Fotos.reduzir(b, 900);
                ByteArrayOutputStream j = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 82, j);
                JSONArray nomes = nomesJson == null || nomesJson.isEmpty() ? new JSONArray() : new JSONArray(nomesJson);
                StringBuilder lista = new StringBuilder();
                for (int i = 0; i < nomes.length(); i++) lista.append("- ").append(nomes.getString(i)).append('\n');
                String pedido = "Esta é a foto de uma carta de tarô, oráculo ou baralho cigano, tirada por uma pessoa cega, sem ajuda. "
                        + "Responda só com um objeto JSON com estes campos:\n"
                        + "\"nome\": o nome da carta como está impresso nela. Se estiver em outra língua, escreva o nome que se usa no Brasil para essa carta (por exemplo The Fool = O Louco, Ten of Cups = Dez de Copas). Se não houver nome impresso, diga o que a carta mostra em até 4 palavras.\n"
                        + "\"lista\": " + (nomes.length() > 0 ? "o nome exato, copiado da lista abaixo, que corresponde a esta carta; \"\" se nenhum corresponder." : "\"\".") + "\n"
                        + "\"giro\": quantos graus girar a foto no sentido horário para a carta ficar em pé e de cabeça para cima: 0, 90, 180 ou 270.\n"
                        + "\"legivel\": true se a carta aparece inteira e dá para reconhecer; false se não.\n"
                        + "\"problema\": uma frase curta em português se a foto estiver ruim (cortada, tremida, com reflexo, escura), senão \"\".\n"
                        + (nomes.length() > 0 ? "\nLista de cartas do baralho:\n" + lista : "");
                JSONArray partes = new JSONArray()
                        .put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(j.toByteArray(), Base64.NO_WRAP))))
                        .put(new JSONObject().put("text", pedido));
                JSONObject corpo = new JSONObject()
                        .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", partes)))
                        .put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
                String texto = pedir(chave, modelo, corpo);
                String limpo = texto.replace("```json", "").replace("```", "").trim();
                int a = limpo.indexOf('{'), z = limpo.lastIndexOf('}');
                if (a < 0 || z < a) throw new Exception("o Gemini não respondeu no formato combinado");
                JSONObject r = new JSONObject(limpo.substring(a, z + 1));
                tela.js("window.cartaLida && window.cartaLida(" + JSONObject.quote(r.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.cartaLida && window.cartaLida(''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Confere a foto pronta de uma carta: está inteira? Resposta: window.fotoConferida(json, erro), json = {inteira, cortado, problema, descricao}. */
    static void conferirFoto(MainActivity tela, String baralho, String carta, String chave, String modelo) {
        Baralhos.fila.execute(() -> {
            try {
                File d = tela.baralhos.pasta(baralho);
                if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
                Bitmap b = BitmapFactory.decodeFile(new File(d, carta + ".jpg").getAbsolutePath());
                if (b == null) throw new Exception("esta carta não tem foto");
                b = Fotos.reduzir(b, 1200);
                ByteArrayOutputStream j = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 85, j);
                String pedido = "Esta é a foto de uma carta de tarô, oráculo ou baralho cigano, recortada de uma foto maior por um app usado por uma pessoa cega. "
                        + "Confira com atenção as quatro bordas e os quatro cantos da carta. Responda só com um objeto JSON com estes campos:\n"
                        + "\"inteira\": true se a carta inteira aparece, com as quatro bordas e os cantos visíveis; false se alguma parte da carta ficou de fora da foto.\n"
                        + "\"cortado\": se faltar algo, diga em português qual lado ficou de fora e o que se perdeu (por exemplo: \"o canto de baixo à direita e parte do nome\"); senão \"\".\n"
                        + "\"problema\": uma frase curta em português se a foto estiver tremida, escura, com reflexo ou torta; senão \"\".\n"
                        + "\"descricao\": uma frase curta dizendo como a carta aparece na foto (inteira, centralizada, com quanto de mesa em volta).";
                JSONArray partes = new JSONArray()
                        .put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(j.toByteArray(), Base64.NO_WRAP))))
                        .put(new JSONObject().put("text", pedido));
                JSONObject corpo = new JSONObject()
                        .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", partes)))
                        .put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
                String texto = pedir(chave, modelo, corpo);
                String limpo = texto.replace("```json", "").replace("```", "").trim();
                int a = limpo.indexOf('{'), z = limpo.lastIndexOf('}');
                if (a < 0 || z < a) throw new Exception("o Gemini não respondeu no formato combinado");
                JSONObject r = new JSONObject(limpo.substring(a, z + 1));
                tela.js("window.fotoConferida && window.fotoConferida(" + JSONObject.quote(r.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoConferida && window.fotoConferida(''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    static String pedir(String chave, String modelo, JSONObject corpo) throws Exception {
        if (chave == null || chave.trim().isEmpty()) throw new Exception("falta a chave do Gemini (Ajustes)");
        URL u = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + modelo.trim() + ":generateContent");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("x-goog-api-key", chave.trim());
        try (OutputStream out = c.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = c.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("sem internet"); }
        String resp;
        try (InputStream in = cod >= 400 ? c.getErrorStream() : c.getInputStream()) { resp = in == null ? "" : new String(Baralhos.ler(in), StandardCharsets.UTF_8); }
        c.disconnect();
        if (cod == 429) throw new Exception("o Gemini pediu para esperar um pouco (limite do plano grátis). Tente de novo daqui a um minuto");
        if (cod == 400 && resp.contains("API_KEY_INVALID")) throw new Exception("a chave do Gemini não é válida");
        if (cod == 404) throw new Exception("o modelo " + modelo + " não foi encontrado; troque o modelo nos Ajustes");
        if (cod >= 400) throw new Exception("o Gemini respondeu com erro " + cod + ": " + mensagem(resp));
        JSONObject r = new JSONObject(resp);
        JSONArray cand = r.optJSONArray("candidates");
        if (cand == null || cand.length() == 0) throw new Exception("o Gemini não respondeu");
        JSONObject cont = cand.getJSONObject(0).optJSONObject("content");
        JSONArray rp = cont == null ? null : cont.optJSONArray("parts");
        StringBuilder sb = new StringBuilder();
        if (rp != null) for (int i = 0; i < rp.length(); i++) {
            JSONObject p = rp.optJSONObject(i);
            if (p != null && !p.optBoolean("thought") && p.has("text")) sb.append(p.optString("text"));
        }
        if (sb.length() == 0) throw new Exception("o Gemini respondeu vazio");
        return sb.toString();
    }

    static String mensagem(String resp) {
        try { JSONObject e = new JSONObject(resp).optJSONObject("error"); if (e != null) return e.optString("message", resp); } catch (Exception x) { /* não é JSON */ }
        return resp.length() > 300 ? resp.substring(0, 300) : resp;
    }
}
