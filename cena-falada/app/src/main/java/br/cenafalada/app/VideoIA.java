package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cria um clipe com IA (Gemini Omni Flash, pela API Interactions do Gemini, com a chave da própria pessoa).
 * Pede em segundo plano e pergunta a cada 5 s; se o modelo não aceitar segundo plano, espera a resposta direto.
 * O vídeo vai para gravacoes/ia-*.mp4 e a página recebe window.videoIA(id, json, erro);
 * o andamento chega por window.videoIAProgresso(id, texto).
 */
final class VideoIA {
    static final String API = "https://generativelanguage.googleapis.com/v1beta/interactions";
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static volatile String idAtual = "", interacaoAtual = "", chaveAtual = "";
    private static volatile boolean cancelado;
    /** cabeçalho Api-Revision da documentação de segundo plano; some se o pedido sem segundo plano for preciso */
    private static volatile boolean comRevisao = true;

    private VideoIA() {}

    /**
     * p: {pedido, proporcao ("9:16"|"16:9"), duracao (s), resolucao ("360p"|"720p"|"1080p"), modelo,
     *     comeco: {tipo: "nada"|"clipe"|"foto", uri, ms}}
     */
    static void criar(MainActivity tela, String id, String json, String chave) {
        idAtual = id; cancelado = false; comRevisao = true; chaveAtual = chave == null ? "" : chave.trim();
        fila.execute(() -> {
            String interacao = "";
            try {
                if (chaveAtual.isEmpty()) throw new Exception("Falta a chave do Gemini. Coloque em Configurações.");
                JSONObject p = new JSONObject(json);
                String modelo = p.optString("modelo", "gemini-omni-1.2-flash");
                if (modelo.isEmpty()) modelo = "gemini-omni-1.2-flash";
                int dur = Math.max(3, Math.min(15, p.optInt("duracao", 8)));
                JSONObject formato = new JSONObject().put("type", "video")
                        .put("aspect_ratio", "16:9".equals(p.optString("proporcao")) ? "16:9" : "9:16")
                        .put("resolution", p.optString("resolucao", "720p"))
                        .put("duration", dur + "s");
                String imagem = imagemDeComeco(tela, p.optJSONObject("comeco"));
                Object entrada;
                if (imagem != null) {
                    entrada = new JSONArray()
                            .put(new JSONObject().put("type", "image").put("data", imagem).put("mime_type", "image/jpeg"))
                            .put(new JSONObject().put("type", "text").put("text",
                                    "Use esta imagem como o primeiro quadro do vídeo e continue a cena a partir dela. " + p.getString("pedido")));
                } else entrada = p.getString("pedido");
                JSONObject corpo = new JSONObject().put("model", modelo).put("input", entrada).put("response_format", formato)
                        .put("store", true).put("background", true);
                progresso(tela, id, "Pedido enviado ao Google. Uma cena costuma levar de um a alguns minutos.");

                Resposta r = enviar("POST", API, corpo.toString(), 60000);
                if (r.cod == 400 && !r.corpo.contains("API_KEY_INVALID")) {
                    // o modelo não aceitou segundo plano (a documentação não garante): espera a resposta direto (pode levar minutos)
                    comRevisao = false;
                    corpo.remove("background");
                    progresso(tela, id, "Esperando o vídeo. Deixe o app aberto.");
                    r = enviar("POST", API, corpo.toString(), 15 * 60000);
                }
                erroHttp(r, modelo);
                JSONObject o = new JSONObject(r.corpo);
                interacao = o.optString("id", "");
                interacaoAtual = interacao;
                long inicio = System.currentTimeMillis();
                int ultimoAviso = 0;
                while ("in_progress".equals(o.optString("status")) || "requires_continuation".equals(o.optString("status"))) {
                    if (cancelado) throw new Exception("Cancelado.");
                    if (System.currentTimeMillis() - inicio > 20 * 60000) throw new Exception("O Google demorou mais de 20 minutos e eu desisti de esperar. Pode tentar de novo.");
                    Thread.sleep(5000);
                    int min = (int) ((System.currentTimeMillis() - inicio) / 60000);
                    if (min > ultimoAviso) { ultimoAviso = min; progresso(tela, id, "Ainda fazendo: " + (min == 1 ? "1 minuto." : min + " minutos.")); }
                    Resposta g = enviar("GET", API + "/" + interacao, null, 120000);
                    erroHttp(g, modelo);
                    o = new JSONObject(g.corpo);
                }
                if (cancelado) throw new Exception("Cancelado.");
                String st = o.optString("status");
                if ("failed".equals(st) || "cancelled".equals(st) || "incomplete".equals(st)) {
                    throw new Exception("O Google não terminou o vídeo" + motivo(o) + ".");
                }
                File pasta = new File(tela.getExternalFilesDir(null), "gravacoes");
                if (!pasta.exists() && !pasta.mkdirs()) pasta = tela.getFilesDir();
                File f = new File(pasta, "ia-" + System.currentTimeMillis() + ".mp4");
                if (!guardarVideo(o, f)) {
                    throw new Exception("O Google respondeu sem vídeo. Quase sempre é o filtro de conteúdo dele: pessoas famosas, violência, "
                            + "crianças, marcas ou coisa parecida no pedido. Descreva de outro jeito." + motivo(o));
                }
                JSONObject info = Midia.info(tela, android.net.Uri.fromFile(f));
                info.put("uri", f.getAbsolutePath()).put("nome", f.getName());
                tela.js("window.videoIA && window.videoIA(" + JSONObject.quote(id) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (java.net.UnknownHostException e) {
                fim(tela, id, "Sem internet.");
            } catch (java.net.SocketTimeoutException e) {
                fim(tela, id, "A conexão com o Google caiu por tempo. Tente de novo; se repetir, peça uma cena mais curta ou em 360p.");
            } catch (Exception e) {
                fim(tela, id, String.valueOf(e.getMessage()));
            } finally {
                // não deixa o vídeo guardado no Google mais tempo que o necessário
                if (!interacao.isEmpty()) { try { enviar("DELETE", API + "/" + interacao, null, 20000); } catch (Exception e) { /* some sozinho depois */ } }
                interacaoAtual = "";
            }
        });
    }

    static void cancelar() {
        cancelado = true;
        String i = interacaoAtual;
        if (!i.isEmpty()) new Thread(() -> { try { enviar("POST", API + "/" + i + "/cancel", "{}", 20000); } catch (Exception e) { /* nada */ } }).start();
    }

    // ---------- imagem de partida ----------

    /** Primeiro quadro: o fim de um clipe (para continuar a cena) ou uma foto. JPEG em base64, até 1280 px. */
    private static String imagemDeComeco(MainActivity tela, JSONObject c) throws Exception {
        if (c == null) return null;
        String tipo = c.optString("tipo", "nada");
        Bitmap b = null;
        if ("clipe".equals(tipo)) {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(tela, Midia.uri(c.getString("uri")));
                b = r.getFrameAtTime(Math.max(0, c.optLong("ms") - 80) * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
            } finally { try { r.release(); } catch (Exception e) { /* nada */ } }
            if (b == null) throw new Exception("Não consegui tirar a imagem do fim da cena. O vídeo pode ter sido apagado ou estar corrompido: abra a cena e confira se ela toca.");
        } else if ("foto".equals(tipo)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = tela.getContentResolver().openInputStream(Midia.uri(c.getString("uri")))) { BitmapFactory.decodeStream(in, null, o); }
            int amostra = 1;
            while (Math.max(o.outWidth, o.outHeight) / amostra > 2560) amostra *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = amostra;
            try (InputStream in = tela.getContentResolver().openInputStream(Midia.uri(c.getString("uri")))) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) throw new Exception("A foto escolhida não abriu.");
        } else return null;
        float f = 1280f / Math.max(b.getWidth(), b.getHeight());
        if (f < 1) b = Bitmap.createScaledBitmap(b, Math.max(2, Math.round(b.getWidth() * f)), Math.max(2, Math.round(b.getHeight() * f)), true);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 90, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    // ---------- resposta ----------

    /** Acha o vídeo em steps[].content[] (ou em qualquer canto) e grava: base64 em "data" ou endereço em "uri". */
    private static boolean guardarVideo(JSONObject o, File f) throws Exception {
        JSONObject v = acharVideo(o);
        if (v == null) return false;
        String data = v.optString("data", "");
        if (data.length() > 100) {
            byte[] bytes = Base64.decode(data, Base64.DEFAULT);
            try (OutputStream out = new FileOutputStream(f)) { out.write(bytes); }
            return f.length() > 0;
        }
        String uri = v.optString("uri", "");
        if (uri.startsWith("https://")) {
            HttpURLConnection c = (HttpURLConnection) new URL(uri).openConnection();
            c.setConnectTimeout(20000); c.setReadTimeout(120000);
            c.setInstanceFollowRedirects(true);
            if (uri.startsWith("https://generativelanguage.googleapis.com/")) c.setRequestProperty("x-goog-api-key", chaveAtual);
            int cod = c.getResponseCode();
            if (cod >= 400) throw new Exception("O vídeo ficou pronto, mas não consegui baixar (erro " + cod + ").");
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally { c.disconnect(); }
            return f.length() > 0;
        }
        return false;
    }

    private static JSONObject acharVideo(Object o) {
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            String tipo = j.optString("type"), mime = j.optString("mime_type", j.optString("mimeType"));
            if (("video".equals(tipo) || mime.startsWith("video/")) && (j.has("data") || j.has("uri"))) return j;
            java.util.Iterator<String> ks = j.keys();
            while (ks.hasNext()) { JSONObject r = acharVideo(j.opt(ks.next())); if (r != null) return r; }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) { JSONObject r = acharVideo(a.opt(i)); if (r != null) return r; }
        }
        return null;
    }

    /** Texto do Google sobre o que deu errado (errors[].message), ou o que o modelo escreveu no lugar do vídeo. */
    private static String motivo(JSONObject o) {
        StringBuilder t = new StringBuilder();
        JSONArray es = o.optJSONArray("errors");
        if (es != null) for (int i = 0; i < es.length(); i++) {
            JSONObject e = es.optJSONObject(i);
            if (e != null && !e.optString("message").isEmpty()) t.append(t.length() == 0 ? "" : " ").append(e.optString("message"));
        }
        if (t.length() == 0) {
            JSONArray steps = o.optJSONArray("steps");
            if (steps != null) for (int i = 0; i < steps.length(); i++) {
                JSONObject s = steps.optJSONObject(i);
                if (s == null || !"model_output".equals(s.optString("type"))) continue;
                JSONArray cs = s.optJSONArray("content");
                if (cs != null) for (int k = 0; k < cs.length(); k++) {
                    JSONObject c = cs.optJSONObject(k);
                    if (c != null && "text".equals(c.optString("type"))) t.append(c.optString("text"));
                }
            }
        }
        String s = t.toString().trim();
        if (s.length() > 300) s = s.substring(0, 300) + "…";
        return s.isEmpty() ? "" : " O Google disse: " + s;
    }

    private static void erroHttp(Resposta r, String modelo) throws Exception {
        if (r.cod < 400) return;
        String m = Descritor.mensagem(r.corpo);
        if (r.cod == 400 && r.corpo.contains("API_KEY_INVALID")) throw new Exception("A chave do Gemini não é válida.");
        if (r.cod == 429 || (r.cod == 403 && m.toLowerCase(java.util.Locale.ROOT).contains("billing")))
            throw new Exception("O Google recusou: criar vídeo não entra no plano grátis do Gemini. Precisa ativar o faturamento na conta do Google AI Studio. " + m);
        if (r.cod == 404) throw new Exception("O modelo de vídeo " + modelo + " não foi encontrado. O Google pode ter trocado o nome.");
        if (r.cod == 400 && m.toLowerCase(java.util.Locale.ROOT).contains("safety")) throw new Exception("O filtro de conteúdo do Google bloqueou o pedido. Descreva de outro jeito. " + m);
        throw new Exception("O Google respondeu com erro " + r.cod + ": " + m);
    }

    // ---------- HTTP ----------

    private static final class Resposta { int cod; String corpo; }

    private static Resposta enviar(String metodo, String url, String corpo, int espera) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(espera);
        c.setRequestMethod(metodo);
        c.setRequestProperty("User-Agent", "CenaFalada/2.1 (Android)");
        c.setRequestProperty("x-goog-api-key", chaveAtual);
        if (comRevisao) c.setRequestProperty("Api-Revision", "2026-05-20");
        if (corpo != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = c.getOutputStream()) { out.write(corpo.getBytes(StandardCharsets.UTF_8)); }
        }
        Resposta r = new Resposta();
        r.cod = c.getResponseCode();
        r.corpo = Descritor.ler(r.cod >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        return r;
    }

    private static void progresso(MainActivity tela, String id, String texto) {
        if (!id.equals(idAtual)) return;
        tela.js("window.videoIAProgresso && window.videoIAProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(texto) + ")");
    }

    private static void fim(MainActivity tela, String id, String erro) {
        tela.js("window.videoIA && window.videoIA(" + JSONObject.quote(id) + ",''," + JSONObject.quote(erro) + ")");
    }
}
