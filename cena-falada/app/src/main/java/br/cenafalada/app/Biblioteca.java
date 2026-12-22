package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fundos de fora: busca no Pixabay e no Pexels (com descrição de cada resultado pela IA),
 * baixa o escolhido para dentro do app e gera imagem pelo Gemini.
 * As chaves vêm da página (ficam só no celular).
 */
final class Biblioteca {
    private Biblioteca() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final int MAX = 12;

    static final String INSTRUCOES_LOTE = "Você descreve imagens para uma pessoa cega que está escolhendo um fundo para o vídeo dela. "
            + "Responda em português do Brasil, sem formatação. Para cada imagem numerada, uma linha começando pelo número e dois-pontos, "
            + "com uma ou duas frases: o lugar, as cores, a luz, o clima, e se tem pessoas ou texto. Não invente.";

    // ---------- Busca ----------

    static void buscar(MainActivity tela, String id, String fonte, String tipo, String termo, String chave,
                       String chaveGemini, String modelo, boolean descrever) {
        fila.execute(() -> {
            try {
                if (chave == null || chave.trim().isEmpty())
                    throw new Exception("Falta a chave do " + ("pexels".equals(fonte) ? "Pexels" : "Pixabay") + ". Coloque em Configurações.");
                progresso(tela, id, "Buscando…");
                JSONArray lista = "pexels".equals(fonte) ? pexels(tipo, termo, chave.trim()) : pixabay(tipo, termo, chave.trim());
                if (lista.length() == 0) { responder(tela, id, lista, "Nada encontrado para \"" + termo + "\". Tente outras palavras."); return; }
                String aviso = "";
                if (descrever && chaveGemini != null && !chaveGemini.trim().isEmpty()) {
                    try { descreverLote(tela, id, lista, chaveGemini, modelo); }
                    catch (Exception e) { aviso = "Achei os fundos, mas a IA não descreveu: " + e.getMessage(); }
                }
                responder(tela, id, lista, aviso);
            } catch (Exception e) {
                responder(tela, id, new JSONArray(), e.getMessage());
            }
        });
    }

    private static JSONArray pixabay(String tipo, String termo, String chave) throws Exception {
        boolean video = "video".equals(tipo);
        String end = "https://pixabay.com/api/" + (video ? "videos/" : "") + "?key=" + enc(chave) + "&q=" + enc(cortar(termo, 100))
                + "&lang=pt&safesearch=true&per_page=" + MAX + (video ? "" : "&image_type=photo");
        JSONObject r = new JSONObject(get(end, null, "Pixabay"));
        JSONArray hits = r.optJSONArray("hits"), out = new JSONArray();
        if (hits == null) return out;
        for (int i = 0; i < hits.length() && out.length() < MAX; i++) {
            JSONObject h = hits.getJSONObject(i);
            JSONObject o = new JSONObject().put("fonte", "Pixabay").put("tipo", tipo).put("autor", h.optString("user"))
                    .put("pagina", h.optString("pageURL")).put("etiquetas", h.optString("tags"));
            if (video) {
                JSONObject vs = h.optJSONObject("videos");
                if (vs == null) continue;
                JSONObject v = melhor(vs, "small", "medium", "tiny");
                if (v == null) continue;
                o.put("arquivo", v.optString("url")).put("largura", v.optInt("width")).put("altura", v.optInt("height"))
                        .put("miniatura", v.optString("thumbnail")).put("duracao", h.optInt("duration"));
            } else {
                o.put("arquivo", h.optString("largeImageURL")).put("largura", h.optInt("imageWidth", h.optInt("webformatWidth")))
                        .put("altura", h.optInt("imageHeight", h.optInt("webformatHeight")))
                        .put("miniatura", h.optString("webformatURL").replace("_640", "_340"));
            }
            out.put(o);
        }
        return out;
    }

    private static JSONObject melhor(JSONObject vs, String... ordem) {
        for (String k : ordem) {
            JSONObject v = vs.optJSONObject(k);
            if (v != null && !v.optString("url").isEmpty() && v.optLong("size", 1) > 0) return v;
        }
        return null;
    }

    private static JSONArray pexels(String tipo, String termo, String chave) throws Exception {
        boolean video = "video".equals(tipo);
        String end = "https://api.pexels.com/v1/" + (video ? "videos/" : "") + "search?query=" + enc(cortar(termo, 100))
                + "&locale=pt-BR&per_page=" + MAX;
        JSONObject r = new JSONObject(get(end, chave, "Pexels"));
        JSONArray itens = r.optJSONArray(video ? "videos" : "photos"), out = new JSONArray();
        if (itens == null) return out;
        for (int i = 0; i < itens.length() && out.length() < MAX; i++) {
            JSONObject h = itens.getJSONObject(i);
            JSONObject o = new JSONObject().put("fonte", "Pexels").put("tipo", tipo).put("pagina", h.optString("url"));
            if (video) {
                JSONObject u = h.optJSONObject("user");
                o.put("autor", u == null ? "" : u.optString("name")).put("duracao", h.optInt("duration")).put("miniatura", h.optString("image"));
                // o arquivo mp4 mais perto de 1280 no lado maior
                JSONArray fs = h.optJSONArray("video_files");
                JSONObject escolhido = null;
                int dist = Integer.MAX_VALUE;
                if (fs != null) for (int k = 0; k < fs.length(); k++) {
                    JSONObject f = fs.getJSONObject(k);
                    if (!"video/mp4".equals(f.optString("file_type"))) continue;
                    int lado = Math.max(f.optInt("width"), f.optInt("height"));
                    if (lado <= 0) continue;
                    int d = Math.abs(lado - 1280);
                    if (d < dist) { dist = d; escolhido = f; }
                }
                if (escolhido == null) continue;
                o.put("arquivo", escolhido.optString("link")).put("largura", escolhido.optInt("width")).put("altura", escolhido.optInt("height"));
            } else {
                JSONObject src = h.optJSONObject("src");
                if (src == null) continue;
                o.put("autor", h.optString("photographer")).put("etiquetas", h.optString("alt"))
                        .put("arquivo", src.optString("large2x", src.optString("large"))).put("miniatura", src.optString("medium"))
                        .put("largura", h.optInt("width")).put("altura", h.optInt("height"));
            }
            out.put(o);
        }
        return out;
    }

    /** Baixa as miniaturas e pede ao Gemini uma linha para cada uma, numa chamada só. */
    private static void descreverLote(MainActivity tela, String id, JSONArray lista, String chave, String modelo) throws Exception {
        progresso(tela, id, "Achei " + lista.length() + ". A IA está olhando cada um…");
        List<Object> partes = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < lista.length(); i++) {
            try {
                byte[] b = bytes(lista.getJSONObject(i).optString("miniatura"), 3_000_000);
                Bitmap bm = BitmapFactory.decodeByteArray(b, 0, b.length);
                if (bm == null) continue;
                indices.add(i);
                partes.add("Imagem " + indices.size() + ":");
                partes.add(Midia.reduzir(bm, 384));
            } catch (Exception e) { /* sem miniatura, fica sem descrição */ }
        }
        if (indices.isEmpty()) return;
        partes.add("Descreva as " + indices.size() + " imagens acima, uma linha para cada, no formato \"número: descrição\".");
        String resp = Descritor.gemini(chave, modelo, partes, INSTRUCOES_LOTE);
        for (String linha : resp.split("\n")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(?:Imagem\\s*)?(\\d+)\\s*[:.)\\-–]\\s*(.+)$").matcher(linha);
            if (!m.find()) continue;
            int n = Integer.parseInt(m.group(1)) - 1;
            if (n >= 0 && n < indices.size()) lista.getJSONObject(indices.get(n)).put("desc", m.group(2).trim());
        }
    }

    // ---------- Baixar ----------

    static void baixar(MainActivity tela, String id, String url, String tipo) {
        fila.execute(() -> {
            try {
                File pasta = new File(tela.getFilesDir(), "fundos");
                if (!pasta.exists() && !pasta.mkdirs()) throw new Exception("Não consegui criar a pasta de fundos. Confira se o celular tem espaço livre e tente de novo.");
                String ext = "video".equals(tipo) ? ".mp4" : ".jpg";
                File f = new File(pasta, "fundo-" + Integer.toHexString(url.hashCode()) + ext);
                if (!f.exists() || f.length() == 0) {
                    File tmp = new File(pasta, f.getName() + ".parte");
                    HttpURLConnection c = abrir(url, null);
                    int cod = c.getResponseCode();
                    if (cod >= 400) throw new Exception("O servidor respondeu com erro " + cod + " ao baixar.");
                    long total = c.getContentLengthLong(), feito = 0, ultimo = 0;
                    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[1 << 16];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            feito += n;
                            if (feito > 200L * 1024 * 1024) throw new Exception("Arquivo grande demais (mais de 200 MB).");
                            if (total > 0 && feito - ultimo > total / 5) { ultimo = feito; progresso(tela, id, "Baixando, " + (feito * 100 / total) + " por cento"); }
                        }
                    }
                    c.disconnect();
                    if (!tmp.renameTo(f)) throw new Exception("Não consegui guardar o arquivo. Pode faltar espaço no celular: libere espaço e tente de novo.");
                }
                baixado(tela, id, f.getAbsolutePath(), "");
            } catch (java.net.UnknownHostException e) {
                baixado(tela, id, "", "Sem internet.");
            } catch (Exception e) {
                baixado(tela, id, "", String.valueOf(e.getMessage()));
            }
        });
    }

    // ---------- Gerar imagem (Gemini, API Interactions) ----------

    static void gerar(MainActivity tela, String id, String pedido, String proporcao, String chave, String modelo) {
        fila.execute(() -> {
            try {
                if (chave == null || chave.trim().isEmpty()) throw new Exception("Falta a chave do Gemini. Coloque em Configurações.");
                progresso(tela, id, "Pedindo a imagem à IA. Pode levar meio minuto…");
                JSONObject corpo = new JSONObject()
                        .put("model", modelo == null || modelo.trim().isEmpty() ? "gemini-nano-banana-2.1" : modelo.trim())
                        .put("input", "Crie uma foto para ser o fundo de um vídeo, sem pessoas na frente e sem texto escrito: " + pedido)
                        .put("response_format", new JSONObject().put("type", "image").put("mime_type", "image/jpeg")
                                .put("aspect_ratio", proporcao == null || proporcao.isEmpty() ? "9:16" : proporcao).put("image_size", "1K"));
                HttpURLConnection c = abrir("https://generativelanguage.googleapis.com/v1beta/interactions", null);
                c.setRequestMethod("POST");
                c.setReadTimeout(240000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setRequestProperty("x-goog-api-key", chave.trim());
                try (OutputStream out = c.getOutputStream()) { out.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); }
                int cod = c.getResponseCode();
                String resp = Descritor.ler(cod >= 400 ? c.getErrorStream() : c.getInputStream());
                c.disconnect();
                if (cod == 429) throw new Exception("O Gemini recusou por limite. Gerar imagem não entra no plano grátis do Gemini: precisa de faturamento ativado na conta do Google AI Studio. " + Descritor.mensagem(resp));
                if (cod == 400 && resp.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida.");
                if (cod == 404) throw new Exception("O modelo de imagem " + modelo + " não foi encontrado. Troque em Configurações.");
                if (cod >= 400) throw new Exception("O Gemini respondeu com erro " + cod + ": " + Descritor.mensagem(resp));
                String b64 = acharImagem(new JSONObject(resp));
                if (b64 == null) throw new Exception("A IA respondeu, mas sem imagem. Tente descrever de outro jeito.");
                byte[] img = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bm = BitmapFactory.decodeByteArray(img, 0, img.length);
                if (bm == null) throw new Exception("A imagem que veio não abriu.");
                File pasta = new File(tela.getFilesDir(), "fundos");
                pasta.mkdirs();
                File f = new File(pasta, "gerado-" + System.currentTimeMillis() + ".jpg");
                try (OutputStream out = new FileOutputStream(f)) { bm.compress(Bitmap.CompressFormat.JPEG, 92, out); }
                baixado(tela, id, f.getAbsolutePath(), "");
            } catch (java.net.UnknownHostException e) {
                baixado(tela, id, "", "Sem internet.");
            } catch (Exception e) {
                baixado(tela, id, "", String.valueOf(e.getMessage()));
            }
        });
    }

    /** Procura a imagem em base64 em qualquer lugar da resposta (output_image, steps[].content[], inline_data). */
    static String acharImagem(Object o) {
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            String tipo = j.optString("type"), mime = j.optString("mime_type", j.optString("mimeType"));
            String data = j.optString("data", "");
            if (data.length() > 1000 && ("image".equals(tipo) || mime.startsWith("image/"))) return data;
            java.util.Iterator<String> ks = j.keys();
            while (ks.hasNext()) {
                String r = acharImagem(j.opt(ks.next()));
                if (r != null) return r;
            }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) {
                String r = acharImagem(a.opt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    // ---------- Rede ----------

    private static HttpURLConnection abrir(String url, String autorizacao) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", "CenaFalada/1.1 (Android)");
        if (autorizacao != null) c.setRequestProperty("Authorization", autorizacao);
        return c;
    }

    private static String get(String url, String autorizacao, String nome) throws Exception {
        HttpURLConnection c = abrir(url, autorizacao);
        int cod;
        try { cod = c.getResponseCode(); } catch (java.net.UnknownHostException e) { throw new Exception("Sem internet."); }
        String r = Descritor.ler(cod >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (cod == 400 || cod == 401 || cod == 403) throw new Exception("O " + nome + " recusou a chave. Confira em Configurações se ela foi colada inteira.");
        if (cod == 429) throw new Exception("O " + nome + " pediu para esperar: muitas buscas seguidas. Tente daqui a pouco.");
        if (cod >= 400) throw new Exception("O " + nome + " respondeu com erro " + cod + ".");
        return r;
    }

    private static byte[] bytes(String url, int max) throws Exception {
        HttpURLConnection c = abrir(url, null);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1 << 15];
            int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) break; }
            return b.toByteArray();
        } finally { c.disconnect(); }
    }

    private static String enc(String s) throws Exception { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }

    private static String cortar(String s, int n) { s = s == null ? "" : s.trim(); return s.length() > n ? s.substring(0, n) : s; }

    // ---------- Respostas para a página ----------

    private static void progresso(MainActivity tela, String id, String texto) {
        tela.js("window.fundoProgresso && window.fundoProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(texto) + ")");
    }

    private static void responder(MainActivity tela, String id, JSONArray lista, String erro) {
        tela.js("window.fundosEncontrados && window.fundosEncontrados(" + JSONObject.quote(id) + "," + JSONObject.quote(lista.toString())
                + "," + JSONObject.quote(erro == null ? "" : erro) + ")");
    }

    private static void baixado(MainActivity tela, String id, String caminho, String erro) {
        tela.js("window.fundoBaixado && window.fundoBaixado(" + JSONObject.quote(id) + "," + JSONObject.quote(caminho)
                + "," + JSONObject.quote(erro == null ? "" : erro) + ")");
    }
}
