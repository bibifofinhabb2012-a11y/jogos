package br.cenafalada.app;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 4.0, fase 3 da busca não oficial: baixa o som (m4a) ou o vídeo de um link do YouTube para o aparelho.
 * O link de download é preso ao IP de quem pediu os detalhes, então os detalhes são pedidos de novo na hora.
 * Vídeo acima de 360p vem sem som: baixa a imagem e o som separados e junta com MediaMuxer, sem recodificar.
 * Andamento: window.youtubeBaixando(id, pct, texto). Fim: window.youtubeBaixou(id, json, erro).
 */
final class BaixarYoutube {
    private BaixarYoutube() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final long PEDACO = 10L * 1024 * 1024;   // o YouTube corta a velocidade em pedidos grandes
    private static volatile String cancelado = null;
    private static volatile String atual = null;

    static final class Cancelou extends Exception { Cancelou() { super("cancelado"); } }

    /** tipo: "audio" ou "video". altura: maior altura aceita (ex.: 720). soWifi: recusa em dados móveis. */
    static void baixar(MainActivity tela, String id, String url, String tipo, int altura, boolean soWifi) {
        fila.execute(() -> {
            atual = id; cancelado = null;
            File tmp = new File(tela.getCacheDir(), "yt");
            try {
                if (soWifi && !temWifi(tela)) throw new Exception("Você está nos dados móveis e o ajuste pede só Wi-Fi. Conecte no Wi-Fi ou mude em Configurações.");
                ServicoExportar.baixando(tela, -1);
                andamento(tela, id, 0, "Pedindo os endereços ao YouTube…");
                JSONObject d = BuscaYoutube.detalhesAgora(url);
                if (d.optBoolean("ao_vivo")) throw new Exception("É uma transmissão ao vivo, não dá para baixar.");
                if (!tmp.exists()) tmp.mkdirs();
                for (File f : tmp.listFiles()) f.delete();
                String titulo = d.optString("titulo", "YouTube");
                String base = limpar(titulo);
                JSONObject audio = melhorAudio(d.optJSONArray("audios"));
                Uri u; String nome; String aviso = "";
                if ("audio".equals(tipo)) {
                    if (audio == null) throw new Exception("Esse vídeo não tem som em m4a para baixar.");
                    File a = new File(tmp, "a.m4a");
                    baixarArquivo(tela, id, audio.getString("url"), a, 0, 100, "Baixando o som");
                    nome = base + ".m4a";
                    // 4.1: o m4a do YouTube vem em DASH (fragmentado, sem duração no cabeçalho). Refaz como MP4 comum.
                    andamento(tela, id, 99, "Arrumando o arquivo de som…");
                    File arrumado = new File(tmp, "r.m4a");
                    try { refazerM4a(a, arrumado); a = arrumado; }
                    catch (Throwable e) { aviso = "Não consegui arrumar o formato do som (" + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()) + "); guardei como veio."; }
                    andamento(tela, id, 100, "Guardando na pasta Música…");
                    u = guardar(tela, a, nome, false);
                } else {
                    JSONObject[] v = escolherVideo(d.optJSONArray("videos"), altura <= 0 ? 720 : altura);
                    File saida = new File(tmp, "v.mp4");
                    if (v[0] != null && audio != null) {
                        // imagem e som separados: a imagem pesa mais, fica com 85% da barra
                        File img = new File(tmp, "i.mp4"), som = new File(tmp, "a.m4a");
                        baixarArquivo(tela, id, v[0].getString("url"), img, 0, 85, "Baixando a imagem em " + v[0].optInt("altura") + "p");
                        baixarArquivo(tela, id, audio.getString("url"), som, 85, 98, "Baixando o som");
                        andamento(tela, id, 98, "Juntando a imagem e o som…");
                        juntar(img, som, saida);
                    } else if (v[1] != null) {
                        baixarArquivo(tela, id, v[1].getString("url"), saida, 0, 98, "Baixando o vídeo em " + v[1].optInt("altura") + "p");
                    } else throw new Exception("Não achei um vídeo em MP4 para baixar.");
                    nome = base + ".mp4";
                    andamento(tela, id, 99, "Guardando na pasta Filmes…");
                    u = guardar(tela, saida, nome, true);
                }
                JSONObject info = Midia.info(tela, u);
                if (!aviso.isEmpty()) info.put("aviso", aviso);
                if (info.optLong("duracao") <= 0 && "audio".equals(tipo)) info.put("aviso", (aviso.isEmpty() ? "" : aviso + " ") + "O Android não achou a duração do arquivo.");
                info.put("uri", u.toString()).put("nome", nome)
                        .put("origem", new JSONObject().put("site", "YouTube").put("url", d.optString("url", url))
                                .put("titulo", titulo).put("canal", d.optString("canal")).put("quando", System.currentTimeMillis()));
                responder(tela, id, info.toString(), "");
            } catch (Cancelou c) {
                responder(tela, id, "", "cancelado");
            } catch (Throwable e) {
                // as frases que eu mesmo escrevi (Exception simples) já estão em português; o resto passa pelo tradutor da busca
                responder(tela, id, "", e.getClass() == Exception.class && e.getMessage() != null ? e.getMessage() : BuscaYoutube.motivo(e));
            } finally {
                if (tmp.exists()) for (File f : tmp.listFiles()) f.delete();
                atual = null;
                ServicoExportar.fimBaixar(tela);
            }
        });
    }

    static void cancelar(String id) { if (id != null && id.equals(atual)) cancelado = id; }

    private static boolean temWifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && !nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        } catch (Exception e) { return true; }
    }

    /** m4a de maior qualidade (toca em todo Android e o Media3 corta sem converter). */
    static JSONObject melhorAudio(JSONArray l) {
        JSONObject m = null;
        if (l == null) return null;
        for (int k = 0; k < l.length(); k++) {
            JSONObject a = l.optJSONObject(k);
            if (a == null || !ehMp4(a)) continue;
            if (m == null || a.optInt("kbps") > m.optInt("kbps")) m = a;
        }
        return m;
    }

    /** [0]: só imagem MP4 (H.264 de preferência) com a maior altura até o limite; [1]: MP4 com som junto (plano B). */
    static JSONObject[] escolherVideo(JSONArray l, int limite) {
        JSONObject so = null, junto = null;
        if (l != null) for (int k = 0; k < l.length(); k++) {
            JSONObject v = l.optJSONObject(k);
            if (v == null || !ehMp4(v)) continue;
            int h = v.optInt("altura");
            if (v.optBoolean("soImagem")) {
                if (h > limite) continue;
                if (so == null || melhorQue(v, so)) so = v;
            } else if (junto == null || h > junto.optInt("altura")) junto = v;
        }
        return new JSONObject[]{so, junto};
    }

    private static boolean melhorQue(JSONObject a, JSONObject b) {
        int ha = a.optInt("altura"), hb = b.optInt("altura");
        if (ha != hb) return ha > hb;
        return ehAvc(a) && !ehAvc(b);   // AV1 não toca em todo aparelho; H.264 sim
    }
    private static boolean ehAvc(JSONObject v) { return v.optString("codec").startsWith("avc"); }
    private static boolean ehMp4(JSONObject o) {
        String s = (o.optString("mime") + " " + o.optString("ext") + " " + o.optString("formato")).toLowerCase(java.util.Locale.ROOT);
        return s.contains("mp4") || s.contains("m4a");
    }

    /** Baixa em pedaços de 10 MB (parâmetro range do YouTube). O andamento vai de pctIni a pctFim. */
    private static void baixarArquivo(MainActivity tela, String id, String url, File destino, int pctIni, int pctFim, String texto) throws Exception {
        long total = clen(url), feito = 0;
        int ultimoPct = -1;
        try (FileOutputStream out = new FileOutputStream(destino)) {
            byte[] buf = new byte[65536];
            int falhas = 0;
            while (total <= 0 || feito < total) {
                long fim = feito + PEDACO - 1;
                if (total > 0) fim = Math.min(fim, total - 1);
                long inicioPedaco = feito, noPedaco = 0;
                HttpURLConnection c = null;
                try {
                    c = abrir(url + (url.contains("?") ? "&" : "?") + "range=" + feito + "-" + fim);
                    int cod = c.getResponseCode();
                    if (cod == 403) throw new Exception("O YouTube recusou o download (403). Tente de novo daqui a pouco; se repetir, o YouTube mudou e precisa de versão nova do app.");
                    if (cod >= 400) throw new Exception("O YouTube respondeu com o erro " + cod + ".");
                    try (InputStream in = c.getInputStream()) {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            if (id.equals(cancelado)) throw new Cancelou();
                            out.write(buf, 0, n);
                            feito += n; noPedaco += n;
                            if (total > 0) {
                                int pct = pctIni + (int) ((pctFim - pctIni) * feito / total);
                                if (pct != ultimoPct) {
                                    ultimoPct = pct;
                                    andamento(tela, id, pct, texto + ": " + mb(feito) + " de " + mb(total) + ".");
                                }
                            }
                        }
                    }
                    falhas = 0;
                } catch (IOException e) {
                    // a internet do celular caiu no meio: volta ao começo deste pedaço e tenta de novo (até 3 vezes)
                    if (++falhas > 3) throw e;
                    if (id.equals(cancelado)) throw new Cancelou();
                    out.getChannel().truncate(inicioPedaco);
                    out.getChannel().position(inicioPedaco);
                    feito = inicioPedaco;
                    andamento(tela, id, Math.max(0, ultimoPct), "A internet falhou, tentando de novo (" + falhas + " de 3)…");
                    Thread.sleep(2000L * falhas);
                    continue;
                } finally { if (c != null) c.disconnect(); }
                if (noPedaco == 0) break;
                if (total <= 0 && noPedaco < PEDACO) break;
            }
        }
        if (total > 0 && feito < total) throw new Exception("O download parou no meio: " + mb(feito) + " de " + mb(total) + ".");
        if (feito == 0) throw new Exception("O YouTube mandou um arquivo vazio.");
    }

    private static HttpURLConnection abrir(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", BuscaYoutube.AGENTE);
        return c;
    }

    /** Tamanho do arquivo, que o YouTube coloca no próprio link (clen=...). 0 se não tiver. */
    static long clen(String url) {
        int i = url.indexOf("clen=");
        if (i < 0) return 0;
        int j = i + 5, k = j;
        while (k < url.length() && Character.isDigit(url.charAt(k))) k++;
        try { return Long.parseLong(url.substring(j, k)); } catch (Exception e) { return 0; }
    }

    private static String mb(long b) { return String.format(java.util.Locale.forLanguageTag("pt-BR"), "%.1f MB", b / 1048576.0); }

    /** Nome de arquivo sem caracteres proibidos e não muito comprido. */
    static String limpar(String t) {
        String s = t.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (s.length() > 80) s = s.substring(0, 80).trim();
        return s.isEmpty() ? "YouTube" : s;
    }

    /** Coloca a imagem de um arquivo e o som do outro num MP4 só, copiando as amostras (sem recodificar). */
    static void juntar(File imagem, File som, File saida) throws Exception {
        MediaExtractor ev = new MediaExtractor(), ea = new MediaExtractor();
        MediaMuxer mux = null;
        try {
            ev.setDataSource(imagem.getAbsolutePath());
            ea.setDataSource(som.getAbsolutePath());
            int tv = faixa(ev, "video/"), ta = faixa(ea, "audio/");
            if (tv < 0) throw new Exception("o arquivo de imagem veio sem vídeo");
            if (ta < 0) throw new Exception("o arquivo de som veio sem áudio");
            ev.selectTrack(tv); ea.selectTrack(ta);
            mux = new MediaMuxer(saida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int mv = mux.addTrack(ev.getTrackFormat(tv)), ma = mux.addTrack(ea.getTrackFormat(ta));
            mux.start();
            copiar(ev, mux, mv);
            copiar(ea, mux, ma);
            mux.stop();
        } finally {
            if (mux != null) try { mux.release(); } catch (Exception e) { /* já fechou */ }
            ev.release(); ea.release();
        }
    }

    /** Copia a trilha de som para um MP4 comum (com duração e busca), sem recodificar. Falha com motivo se não houver som. */
    static void refazerM4a(File entrada, File saida) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mux = null;
        boolean comecou = false, terminou = false;
        try {
            ex.setDataSource(entrada.getAbsolutePath());
            int ta = faixa(ex, "audio/");
            if (ta < 0) throw new Exception("o arquivo veio sem áudio");
            ex.selectTrack(ta);
            mux = new MediaMuxer(saida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int ma = mux.addTrack(ex.getTrackFormat(ta));
            mux.start(); comecou = true;
            // uma amostra de som (AAC/Opus) tem poucos KB; 1 MB sobra. Amostra maior faz readSampleData falhar e vira aviso.
            ByteBuffer buf = ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int n = 0;
            long desloca = Long.MIN_VALUE, ultimo = -1;
            while (true) {
                int tam = ex.readSampleData(buf, 0);
                if (tam < 0) break;
                long t = ex.getSampleTime();
                if (t < 0 && desloca == Long.MIN_VALUE) desloca = -t;      // DASH às vezes começa antes do zero (atraso do codificador)
                if (desloca == Long.MIN_VALUE) desloca = 0;
                t += desloca;
                if (t < 0 || t < ultimo) t = Math.max(0, ultimo);          // o MP4 não aceita tempo voltando
                ultimo = t;
                if (tam > 0) {
                    info.set(0, tam, t, MediaCodec.BUFFER_FLAG_KEY_FRAME);
                    mux.writeSampleData(ma, buf, info);
                    n++;
                }
                ex.advance();
            }
            if (n == 0) throw new Exception("nenhuma amostra de som");
            mux.stop(); terminou = true;
        } finally {
            if (mux != null) {
                // release() de um muxer começado e não parado tenta parar de novo e pode falhar antes de soltar o nativo
                if (comecou && !terminou) try { mux.stop(); } catch (Exception e) { /* sem amostras: o stop recusa */ }
                try { mux.release(); } catch (Exception e) { /* já fechou */ }
            }
            try { ex.release(); } catch (Exception e) { /* já solto */ }
            if (!terminou && saida.exists() && !saida.delete()) saida.deleteOnExit();   // nunca guardar um m4a pela metade
        }
    }

    private static int faixa(MediaExtractor e, String prefixo) {
        for (int k = 0; k < e.getTrackCount(); k++) {
            String m = e.getTrackFormat(k).getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith(prefixo)) return k;
        }
        return -1;
    }

    private static void copiar(MediaExtractor e, MediaMuxer m, int faixa) {
        ByteBuffer buf = ByteBuffer.allocate(4 * 1024 * 1024);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            int n = e.readSampleData(buf, 0);
            if (n < 0) break;
            info.set(0, n, e.getSampleTime(), (e.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            m.writeSampleData(faixa, buf, info);
            e.advance();
        }
    }

    /** Música/Linear Video/YouTube ou Filmes/Linear Video/YouTube. */
    private static Uri guardar(Context c, File f, String nome, boolean video) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, nome);
        v.put(MediaStore.MediaColumns.MIME_TYPE, video ? "video/mp4" : "audio/mp4");
        String raiz = video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_MUSIC;
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, raiz + "/Linear Video/YouTube");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            colecao = video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    : MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File pasta = new File(Environment.getExternalStoragePublicDirectory(raiz), "Linear Video/YouTube");
            if (!pasta.exists()) pasta.mkdirs();
            v.put(MediaStore.MediaColumns.DATA, new File(pasta, nome).getAbsolutePath());
            colecao = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        }
        Uri u = c.getContentResolver().insert(colecao, v);
        if (u == null) throw new Exception("O Android não criou o arquivo na pasta " + (video ? "Filmes." : "Música."));
        try (InputStream in = new FileInputStream(f); OutputStream out = c.getContentResolver().openOutputStream(u)) {
            if (out == null) throw new Exception("O Android não abriu o arquivo para gravar.");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues fim = new ContentValues();
            fim.put(MediaStore.MediaColumns.IS_PENDING, 0);
            c.getContentResolver().update(u, fim, null, null);
        }
        return u;
    }

    private static void andamento(MainActivity tela, String id, int pct, String texto) {
        ServicoExportar.baixando(tela, pct);
        tela.js("window.youtubeBaixando && window.youtubeBaixando(" + JSONObject.quote(id) + "," + pct + "," + JSONObject.quote(texto) + ")");
    }

    private static void responder(MainActivity tela, String id, String json, String erro) {
        tela.js("window.youtubeBaixou && window.youtubeBaixou(" + JSONObject.quote(id) + "," + JSONObject.quote(json) + "," + JSONObject.quote(erro) + ")");
    }
}
