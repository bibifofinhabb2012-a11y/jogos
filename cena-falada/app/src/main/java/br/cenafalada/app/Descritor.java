package br.cenafalada.app;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Descreve imagens: um momento do vídeo, o clipe inteiro (linha do tempo) ou o que a câmera vê agora.
 * Modo "rapido": sem internet (Analise). Modo "ia": Gemini, com a chave de quem usa, que fica só no celular.
 * Resposta: window.descricao(id, texto, erro).
 */
final class Descritor {
    private Descritor() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();

    static final String INSTRUCOES = "Você descreve vídeo para uma pessoa cega que está editando este vídeo no celular com leitor de tela. "
            + "Responda em português do Brasil, frases curtas e diretas, sem introdução e sem formatação (sem asteriscos, sem listas com símbolos). "
            + "Diga o que importa para editar: quem aparece e o que faz, expressão do rosto, ambiente, texto escrito na imagem, "
            + "e problemas de imagem (tela preta, escuro, estourado, tremido, desfocado, pessoa cortada pela borda, câmera apontando para o chão, dedo na lente). "
            + "Não invente: se não der para ver algo, diga que não dá.";

    static void momento(MainActivity tela, String id, String uri, long ms, String modo, String chave, String modelo) {
        fila.execute(() -> {
            MediaMetadataRetriever r = null;
            try {
                r = Midia.abrir(tela, Midia.uri(uri));
                Bitmap b = Midia.quadro(r, ms, 1024);
                if (b == null) throw new Exception("Não consegui tirar a imagem deste ponto do vídeo. O arquivo pode ter sido apagado ou estar corrompido: tente outro ponto ou abra a cena para conferir se ela toca.");
                String texto;
                if ("ia".equals(modo)) {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Descreva esta imagem, um quadro de vídeo, em até 4 frases.");
                    partes.add(Midia.reduzir(b, 1024));
                    texto = gemini(chave, modelo, partes);
                } else {
                    texto = Analise.fatos(b).frase();
                }
                responder(tela, id, texto, "");
            } catch (Exception e) {
                responder(tela, id, "", e.getMessage());
            } finally {
                if (r != null) try { r.release(); } catch (Exception ignorado) { /* nada */ }
            }
        });
    }

    /** Uma foto (fundo escolhido, baixado ou gerado). */
    static void imagem(MainActivity tela, String id, String caminho, String modo, String chave, String modelo) {
        fila.execute(() -> {
            try {
                Bitmap b;
                try (InputStream in = tela.getContentResolver().openInputStream(Midia.uri(caminho))) {
                    b = android.graphics.BitmapFactory.decodeStream(in);
                }
                if (b == null) throw new Exception("Não consegui abrir a imagem. Ela pode ter sido apagada ou movida da galeria: escolha a foto de novo.");
                b = Midia.reduzir(b, 1024);
                String texto;
                if ("ia".equals(modo)) {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Esta imagem vai ser o fundo de um vídeo, atrás da pessoa. Descreva em até 4 frases: o lugar, as cores, a luz e o clima.");
                    partes.add(b);
                    texto = gemini(chave, modelo, partes);
                } else texto = Analise.fatos(b).frase();
                responder(tela, id, texto, "");
            } catch (Exception e) {
                responder(tela, id, "", e.getMessage());
            }
        });
    }

    /** Descreve uma foto tirada ou editada, pensando em quem não vê o resultado: o que aparece, enquadramento, foco e luz. */
    static void foto(MainActivity tela, String id, String caminho, String edicao, String modo, String chave, String modelo) {
        fila.execute(() -> {
            try {
                Bitmap b = Foto.paraDescrever(tela, caminho, edicao);
                String texto;
                if ("ia".equals(modo)) {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Esta foto foi tirada por uma pessoa cega, que vai decidir se guarda, edita ou tira de novo. "
                            + "Em até 5 frases curtas, em português do Brasil, diga: o que e quem aparece, onde cada coisa está na foto, "
                            + "se tem gente cortada ou de olhos fechados, se está tremida ou fora de foco, se a luz está boa e se o enquadramento está torto. "
                            + "Seja direta, sem elogios.");
                    partes.add(b);
                    texto = gemini(chave, modelo, partes);
                } else texto = Analise.fatos(b).frase();
                responder(tela, id, texto, "");
            } catch (Exception e) {
                responder(tela, id, "", e.getMessage());
            }
        });
    }

    static void camera(MainActivity tela, String id, String modo, String chave, String modelo) {
        fila.execute(() -> {
            try {
                Bitmap b = tela.gravador.ultimoQuadro;
                if (b == null) throw new Exception("A câmera ainda não mandou imagem. " + tela.gravador.diagnostico());
                String texto;
                if ("ia".equals(modo)) {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Esta é a imagem que a câmera do celular está vendo agora, antes ou durante uma gravação. "
                            + "Descreva em até 4 frases o que aparece e diga como melhorar o enquadramento, se precisar "
                            + "(por exemplo: mover o celular para a esquerda, afastar, levantar, mais luz).");
                    partes.add(b);
                    texto = gemini(chave, modelo, partes);
                } else {
                    texto = Analise.fatos(b).frase();
                }
                responder(tela, id, texto, "");
            } catch (Exception e) {
                responder(tela, id, "", e.getMessage());
            }
        });
    }

    /** Linha do tempo do trecho [ini, fim] do vídeo (ms da fonte), com os tempos contados do começo do clipe. */
    static void clipe(MainActivity tela, String id, String uri, long ini, long fim, String modo, String chave, String modelo) {
        fila.execute(() -> {
            MediaMetadataRetriever r = null;
            try {
                r = Midia.abrir(tela, Midia.uri(uri));
                long dur = Math.max(1, fim - ini);
                String texto;
                if ("ia".equals(modo)) {
                    // até 24 quadros, no mínimo 1,5 s entre eles
                    int n = (int) Math.max(2, Math.min(24, dur / 1500));
                    List<Object> partes = new ArrayList<>();
                    partes.add("Estes são " + n + " quadros de uma cena de vídeo de " + Analise.tempo(dur)
                            + ", em ordem, cada um com o seu tempo. Faça uma linha do tempo da cena: para cada trecho, o tempo de início "
                            + "(minutos:segundos) e o que acontece. Junte quadros parecidos num trecho só. Aponte trechos ruins que valeria cortar "
                            + "(tela preta, câmera no chão, tremido, desfocado, ninguém na imagem quando devia ter). No fim, uma frase com o resumo da cena.");
                    for (int i = 0; i < n; i++) {
                        long t = ini + dur * i / n + (i == 0 ? 100 : 0);
                        Bitmap b = Midia.quadro(r, t, 512);
                        if (b == null) continue;
                        partes.add("Quadro em " + Analise.tempo(t - ini) + ":");
                        partes.add(b);
                        progresso(tela, id, "Juntando imagens: " + (i + 1) + " de " + n + ".");
                    }
                    progresso(tela, id, "Mandando para a IA…");
                    texto = gemini(chave, modelo, partes);
                } else {
                    texto = linhaRapida(tela, id, r, ini, dur);
                }
                responder(tela, id, texto, "");
            } catch (Exception e) {
                responder(tela, id, "", e.getMessage());
            } finally {
                if (r != null) try { r.release(); } catch (Exception ignorado) { /* nada */ }
            }
        });
    }

    /** Sem internet: um quadro a cada 2 s (no máximo 60), juntando trechos iguais. */
    private static String linhaRapida(MainActivity tela, String id, MediaMetadataRetriever r, long ini, long dur) {
        int n = (int) Math.max(1, Math.min(60, dur / 2000));
        StringBuilder sb = new StringBuilder();
        String chaveAnterior = null;
        for (int i = 0; i < n; i++) {
            long t = ini + dur * i / n + (i == 0 ? 100 : 0);
            Bitmap b = Midia.quadro(r, t, 640);
            if (b == null) continue;
            Analise.Fatos f = Analise.fatos(b);
            String ch = f.chave();
            if (!ch.equals(chaveAnterior)) {
                sb.append(Analise.tempo(t - ini)).append(": ").append(f.frase()).append('\n');
                chaveAnterior = ch;
            }
            if (i % 5 == 4) progresso(tela, id, "Olhando a cena: " + (i + 1) + " de " + n + " imagens.");
        }
        if (sb.length() == 0) return "Não consegui tirar imagens desta cena. O vídeo pode ter sido apagado ou estar corrompido: abra a cena e confira se ela toca.";
        return sb.toString().trim();
    }

    private static void progresso(MainActivity tela, String id, String texto) {
        tela.js("window.descricaoProgresso && window.descricaoProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(texto) + ")");
    }

    private static void responder(MainActivity tela, String id, String texto, String erro) {
        tela.js("window.descricao && window.descricao(" + JSONObject.quote(id) + "," + JSONObject.quote(texto == null ? "" : texto)
                + "," + JSONObject.quote(erro == null ? "" : erro) + ")");
    }

    // ---------- Seletor de fotos: um lote de fotos da galeria numa chamada só ----------

    static final String INSTRUCOES_LOTE = "Você descreve fotos para uma pessoa cega que está escolhendo quais colocar num vídeo. "
            + "Responda em português do Brasil, sem formatação. Para cada foto, em no máximo duas frases curtas e até 35 palavras: "
            + "quem ou o que aparece, onde, e texto legível se houver. Se a foto tiver problema que atrapalha (escura, tremida, desfocada, "
            + "pessoa cortada, dedo na lente, captura de tela, documento), comece a descrição com 'Atenção:' e diga o problema. "
            + "Não invente: se não der para ver, diga. Responda só um JSON: uma lista de objetos {\"n\": número da foto, \"desc\": texto}.";

    /**
     * Descreve até 8 fotos de uma vez. urisJson: lista JSON de endereços. Modo "ia": uma chamada do Gemini com todas as miniaturas (384 px);
     * modo "rapido": cada uma pela análise local. Resposta: window.descricaoLote(id, json [{uri, desc}], erro).
     */
    static void lote(MainActivity tela, String id, String urisJson, String modo, String chave, String modelo) {
        fila.execute(() -> {
            JSONArray saida = new JSONArray();
            try {
                JSONArray uris = new JSONArray(urisJson);
                List<Bitmap> imgs = new ArrayList<>();
                List<String> boas = new ArrayList<>();
                for (int i = 0; i < uris.length(); i++) {
                    Bitmap b = Galeria.miniatura(tela, uris.getString(i), "ia".equals(modo) ? 384 : 512);
                    if (b == null) { saida.put(new JSONObject().put("uri", uris.getString(i)).put("desc", "").put("falhou", true)); continue; }
                    imgs.add(b); boas.add(uris.getString(i));
                }
                if ("ia".equals(modo) && !imgs.isEmpty()) {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Descreva as " + imgs.size() + " fotos a seguir, na ordem.");
                    for (int i = 0; i < imgs.size(); i++) { partes.add("Foto " + (i + 1) + ":"); partes.add(imgs.get(i)); }
                    String texto = gemini(chave, modelo, partes, INSTRUCOES_LOTE, new JSONObject().put("responseMimeType", "application/json"));
                    texto = texto.replaceAll("^```(json)?", "").replaceAll("```$", "").trim();
                    JSONArray r = new JSONArray(texto);
                    String[] descs = new String[imgs.size()];
                    for (int i = 0; i < r.length(); i++) {
                        JSONObject o = r.optJSONObject(i);
                        if (o == null) continue;
                        int n = o.optInt("n", i + 1) - 1;
                        if (n >= 0 && n < descs.length) descs[n] = o.optString("desc", "").replaceAll("\\s+", " ").trim();
                    }
                    for (int i = 0; i < boas.size(); i++) {
                        JSONObject o = new JSONObject().put("uri", boas.get(i)).put("desc", descs[i] == null ? "" : descs[i]);
                        if (descs[i] == null || descs[i].isEmpty()) o.put("falhou", true);
                        saida.put(o);
                    }
                } else {
                    for (int i = 0; i < imgs.size(); i++) saida.put(new JSONObject().put("uri", boas.get(i)).put("desc", Analise.fatos(imgs.get(i)).frase()).put("local", true));
                }
                tela.js("window.descricaoLote && window.descricaoLote(" + JSONObject.quote(id) + "," + JSONObject.quote(saida.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.descricaoLote && window.descricaoLote(" + JSONObject.quote(id) + "," + JSONObject.quote(saida.toString()) + "," + JSONObject.quote(e.getMessage() == null ? "Erro ao descrever." : e.getMessage()) + ")");
            }
        });
    }

    // ---------- Gemini (generateContent) ----------

    /** partes: String (texto) ou Bitmap (vai como JPEG). */
    static String gemini(String chave, String modelo, List<Object> partes) throws Exception {
        return gemini(chave, modelo, partes, INSTRUCOES);
    }

    static String gemini(String chave, String modelo, List<Object> partes, String instrucoes) throws Exception {
        return gemini(chave, modelo, partes, instrucoes, null);
    }

    /** config: generationConfig do Gemini (por exemplo, resposta em JSON), ou null. */
    static String gemini(String chave, String modelo, List<Object> partes, String instrucoes, JSONObject config) throws Exception {
        if (chave == null || chave.trim().isEmpty()) throw new Exception("Falta a chave do Gemini. Coloque em Configurações, ou use a descrição rápida, sem internet.");
        JSONArray ps = new JSONArray();
        for (Object o : partes) {
            if (o instanceof Bitmap) {
                String b64 = Base64.encodeToString(Midia.jpeg((Bitmap) o, 75), Base64.NO_WRAP);
                ps.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", b64)));
            } else ps.put(new JSONObject().put("text", String.valueOf(o)));
        }
        JSONObject corpo = new JSONObject()
                .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", instrucoes))))
                .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", ps)));
        if (config != null) corpo.put("generationConfig", config);
        String end = "https://generativelanguage.googleapis.com/v1beta/models/" + modelo.trim() + ":generateContent";
        HttpURLConnection c = (HttpURLConnection) new URL(end).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(180000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("x-goog-api-key", chave.trim());
        try (OutputStream out = c.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
        int cod;
        try { cod = c.getResponseCode(); }
        catch (java.net.UnknownHostException e) { throw new Exception("Sem internet. A descrição rápida funciona sem internet."); }
        String resp = ler(cod >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (cod == 429) throw new Exception("O Gemini pediu para esperar (limite do plano grátis). Tente daqui a um minuto. " + mensagem(resp));
        if (cod == 400 && resp.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida. Confira se colou a chave inteira.");
        if (cod == 404) throw new Exception("O modelo " + modelo + " não foi encontrado. Troque o modelo em Configurações.");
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
        String t = config != null ? sb.toString().trim() : sb.toString().replace("*", "").trim();
        if (t.isEmpty()) throw new Exception("O Gemini respondeu vazio. Tente de novo.");
        return t;
    }

    static String mensagem(String resposta) {
        try {
            JSONObject e = new JSONObject(resposta).optJSONObject("error");
            if (e != null) return e.optString("message", resposta);
        } catch (Exception ignorado) { /* não é JSON */ }
        return resposta.length() > 300 ? resposta.substring(0, 300) : resposta;
    }

    static String ler(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
