package br.figurinhas.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Movie;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * A figurinha que está sendo feita (cache/rascunho). Três tipos:
 *   parada:    fonte.png (a imagem, sem texto) — o texto e o enquadramento entram ao salvar;
 *   animada:   quadros/0000.png… e a duração de cada um (de um GIF ou de um trecho de vídeo);
 *   importada: pronta.webp, uma figurinha animada que já veio pronta (do WhatsApp ou de outro app): fica como está.
 * Um vídeo escolhido fica em cache/video para escolher um quadro ou um trecho.
 */
final class Rascunho {
    private Rascunho() {}

    static File pasta(Context c) { return new File(c.getCacheDir(), "rascunho"); }
    static File info(Context c) { return new File(pasta(c), "rascunho.json"); }
    static File video(Context c) { return new File(c.getCacheDir(), "video"); }

    static JSONObject ler(Context c) throws Exception {
        File f = info(c);
        if (!f.exists()) throw new Exception("Nenhuma figurinha em andamento.");
        return new JSONObject(new String(WebP.ler(f), "UTF-8"));
    }
    static void gravar(Context c, JSONObject j) throws Exception { escrever(info(c), j.toString().getBytes("UTF-8")); }

    static void limpar(Context c) { apagar(pasta(c)); pasta(c).mkdirs(); }

    static void apagar(File f) {
        if (f.isDirectory()) { File[] l = f.listFiles(); if (l != null) for (File x : l) apagar(x); }
        f.delete();
    }

    static void escrever(File f, byte[] b) throws Exception {
        f.getParentFile().mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { o.write(b); }
    }

    static void png(File f, Bitmap b) throws Exception {
        f.getParentFile().mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    static byte[] lerUri(Context c, Uri u, int max) throws Exception {
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            if (in == null) throw new Exception("não consegui abrir o arquivo");
            return WebP.lerTudo(in, max);
        }
    }

    // ---------------------------------------------------------------- abrir

    /** Abre o que a pessoa escolheu ou compartilhou. Devolve {tipo, video?, segundos?}. */
    static JSONObject abrir(Context c, Uri u, String nome) throws Exception {
        String mime = c.getContentResolver().getType(u);
        if (mime == null) mime = "";
        if (mime.startsWith("video/")) return abrirVideo(c, u);
        byte[] b = lerUri(c, u, 60 * 1024 * 1024);
        return abrirBytes(c, b, nome);
    }

    static JSONObject abrirBytes(Context c, byte[] b, String nome) throws Exception {
        limpar(c);
        JSONObject j = new JSONObject().put("origem", nome == null ? "" : nome);
        if (WebP.ehWebP(b) && WebP.ehAnimado(b)) {
            int[] t = WebP.tamanhoAnimado(b);
            if (t[0] != WebP.LADO || t[1] != WebP.LADO || b.length > WebP.MAX_ANIMADA)
                throw new Exception("esta figurinha animada não está no tamanho que o WhatsApp aceita");
            escrever(new File(pasta(c), "pronta.webp"), b);
            j.put("tipo", "importada");
        } else if (b.length > 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') {
            if (!gif(c, b)) { parada(c, decodificar(b)); j.put("tipo", "parada"); }
            else j.put("tipo", "animada");
        } else {
            parada(c, decodificar(b));
            j.put("tipo", "parada");
        }
        gravar(c, j);
        return j;
    }

    static Bitmap decodificar(byte[] b) throws Exception {
        Bitmap r = null;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                r = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(b)), (dec, info, src) -> {
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    float e = Math.min(1f, 1024f / Math.max(w, h));
                    if (e < 1f) dec.setTargetSize(Math.max(1, Math.round(w * e)), Math.max(1, Math.round(h * e)));
                });
            } catch (Exception e) { r = null; }
        }
        if (r == null) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, o);
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1024) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            r = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        }
        if (r == null) throw new Exception("não reconheci esta imagem");
        return Desenho.reduzir(r, 1024);
    }

    private static void parada(Context c, Bitmap b) throws Exception { png(new File(pasta(c), "fonte.png"), b); }

    /** GIF: quadros de 100 em 100 ms, até 10 s. Devolve false se não for animado. */
    @SuppressWarnings("deprecation")
    private static boolean gif(Context c, byte[] b) throws Exception {
        Movie m = Movie.decodeByteArray(b, 0, b.length);
        if (m == null || m.duration() <= 0 || m.width() <= 0) return false;
        int dur = Math.min(m.duration(), WebP.MAX_MS), passo = 100;
        File q = new File(pasta(c), "quadros");
        JSONArray ms = new JSONArray();
        int n = 0;
        for (int t = 0; t < dur; t += passo) {
            Bitmap f = Bitmap.createBitmap(m.width(), m.height(), Bitmap.Config.ARGB_8888);
            m.setTime(t);
            m.draw(new Canvas(f), 0, 0);
            png(new File(q, String.format(java.util.Locale.ROOT, "%04d.png", n++)), Desenho.reduzir(f, WebP.LADO));
            ms.put(Math.min(passo, dur - t));
        }
        if (n < 2) { Rascunho.apagar(q); return false; }
        escrever(new File(pasta(c), "ms.json"), ms.toString().getBytes("UTF-8"));
        return true;
    }

    // ---------------------------------------------------------------- vídeo

    private static JSONObject abrirVideo(Context c, Uri u) throws Exception {
        File v = video(c);
        try (InputStream in = c.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(v)) {
            if (in == null) throw new Exception("não consegui abrir o vídeo");
            byte[] b = new byte[1 << 16]; int n; long tot = 0;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); tot += n; if (tot > 300L * 1024 * 1024) throw new Exception("vídeo grande demais (mais de 300 MB)"); }
        }
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(v.getAbsolutePath());
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            float seg = d == null ? 0 : Long.parseLong(d) / 1000f;
            return new JSONObject().put("tipo", "video").put("segundos", seg);
        } finally { r.release(); }
    }

    private static Bitmap quadroEm(MediaMetadataRetriever r, long ms, int lado) {
        Bitmap b;
        if (Build.VERSION.SDK_INT >= 27) b = r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, lado, lado);
        else b = r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
        return b == null ? null : Desenho.reduzir(b, lado);
    }

    /** Quadros espalhados pelo vídeo para escolher um: [{ms, imagem (data URL pequena)}]. */
    static JSONArray quadrosDoVideo(Context c, int quantos) throws Exception {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        JSONArray l = new JSONArray();
        try {
            r.setDataSource(video(c).getAbsolutePath());
            long dur = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            for (int i = 0; i < quantos; i++) {
                long t = dur * (2L * i + 1) / (2L * quantos);
                Bitmap b = quadroEm(r, t, 512);
                if (b == null) continue;
                File f = new File(c.getCacheDir(), "vq/" + t + ".png");
                png(f, b);
                l.put(new JSONObject().put("ms", t).put("imagem", dataUrl(Desenho.reduzir(b, 256), "jpeg")));
            }
        } finally { r.release(); }
        return l;
    }

    /** Bitmap de um quadro já tirado (para a IA descrever). */
    static Bitmap quadroGuardado(Context c, long ms) throws Exception {
        File f = new File(c.getCacheDir(), "vq/" + ms + ".png");
        if (f.exists()) return BitmapFactory.decodeFile(f.getAbsolutePath());
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try { r.setDataSource(video(c).getAbsolutePath()); return quadroEm(r, ms, 512); } finally { r.release(); }
    }

    /** Um quadro do vídeo vira figurinha parada. */
    static JSONObject usarQuadro(Context c, long ms) throws Exception {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(video(c).getAbsolutePath());
            Bitmap b = quadroEm(r, ms, 1024);
            if (b == null) throw new Exception("não consegui tirar esse quadro do vídeo");
            limpar(c);
            parada(c, b);
            JSONObject j = new JSONObject().put("tipo", "parada").put("origem", "quadro do vídeo");
            gravar(c, j);
            return j;
        } finally { r.release(); }
    }

    /** Um trecho do vídeo vira figurinha animada (8 quadros por segundo). */
    static JSONObject usarTrecho(Context c, long inicio, long duracao) throws Exception {
        duracao = Math.max(500, Math.min(WebP.MAX_MS, duracao));
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(video(c).getAbsolutePath());
            long dur = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            inicio = Math.max(0, Math.min(inicio, Math.max(0, dur - 300)));
            long fim = Math.min(dur, inicio + duracao);
            limpar(c);
            File q = new File(pasta(c), "quadros");
            JSONArray ms = new JSONArray();
            int n = 0, passo = 125;
            for (long t = inicio; t < fim; t += passo) {
                Bitmap b = quadroEm(r, t, WebP.LADO);
                if (b == null) continue;
                png(new File(q, String.format(java.util.Locale.ROOT, "%04d.png", n++)), b);
                ms.put((int) Math.min(passo, fim - t));
            }
            if (n < 2) throw new Exception("o trecho ficou curto demais");
            escrever(new File(pasta(c), "ms.json"), ms.toString().getBytes("UTF-8"));
            JSONObject j = new JSONObject().put("tipo", "animada").put("origem", "trecho do vídeo");
            gravar(c, j);
            return j;
        } finally { r.release(); }
    }

    // ---------------------------------------------------------------- montar

    static List<Bitmap> quadros(File pasta) {
        List<Bitmap> l = new ArrayList<>();
        File[] fs = new File(pasta, "quadros").listFiles();
        if (fs == null) return l;
        java.util.Arrays.sort(fs);
        for (File f : fs) { Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath()); if (b != null) l.add(b); }
        return l;
    }

    static List<Integer> duracoes(File pasta) throws Exception {
        JSONArray a = new JSONArray(new String(WebP.ler(new File(pasta, "ms.json")), "UTF-8"));
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.getInt(i));
        return l;
    }

    /** A figurinha pronta (WebP) a partir de uma pasta de fonte (rascunho ou a guardada no pacote). */
    static byte[] montar(File pasta, String tipo, String enquadrar, String escrito, String posicao) throws Exception {
        if ("importada".equals(tipo)) return WebP.ler(new File(pasta, "pronta.webp"));
        if ("animada".equals(tipo)) {
            List<Bitmap> qs = quadros(pasta), prontos = new ArrayList<>();
            for (Bitmap b : qs) prontos.add(Desenho.figurinha(b, enquadrar, escrito, posicao));
            return WebP.animada(prontos, duracoes(pasta));
        }
        Bitmap f = BitmapFactory.decodeFile(new File(pasta, "fonte.png").getAbsolutePath());
        if (f == null) throw new Exception("a imagem da figurinha sumiu");
        return WebP.parada(Desenho.figurinha(f, enquadrar, escrito, posicao));
    }

    /** O primeiro quadro, já com o texto (para a prévia e para o ícone do pacote). */
    static Bitmap primeiro(File pasta, String tipo, String enquadrar, String escrito, String posicao) throws Exception {
        if ("importada".equals(tipo)) {
            byte[] w = WebP.ler(new File(pasta, "pronta.webp"));
            Bitmap b = BitmapFactory.decodeByteArray(w, 0, w.length);
            if (b == null && Build.VERSION.SDK_INT >= 28) b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(w)), (d, i, s) -> d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE));
            return b;
        }
        if ("animada".equals(tipo)) {
            File[] fs = new File(pasta, "quadros").listFiles();
            if (fs == null || fs.length == 0) throw new Exception("sem quadros");
            java.util.Arrays.sort(fs);
            return Desenho.figurinha(BitmapFactory.decodeFile(fs[0].getAbsolutePath()), enquadrar, escrito, posicao);
        }
        return Desenho.figurinha(BitmapFactory.decodeFile(new File(pasta, "fonte.png").getAbsolutePath()), enquadrar, escrito, posicao);
    }

    /** Imagens para a IA: a parada inteira; da animada, o começo, o meio e o fim. Sem o texto que a pessoa vai escrever. */
    static List<Bitmap> paraIA(File pasta, String tipo, String enquadrar) throws Exception {
        List<Bitmap> l = new ArrayList<>();
        if ("animada".equals(tipo)) {
            List<Bitmap> qs = quadros(pasta);
            if (qs.isEmpty()) throw new Exception("sem quadros");
            l.add(Desenho.figurinha(qs.get(0), enquadrar, "", ""));
            if (qs.size() > 2) l.add(Desenho.figurinha(qs.get(qs.size() / 2), enquadrar, "", ""));
            if (qs.size() > 1) l.add(Desenho.figurinha(qs.get(qs.size() - 1), enquadrar, "", ""));
        } else l.add(primeiro(pasta, tipo, enquadrar, "", ""));
        return l;
    }

    static String dataUrl(Bitmap b, String tipo) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress("jpeg".equals(tipo) ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 80, o);
        return "data:image/" + tipo + ";base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }

    static String dataUrlWebp(byte[] w) { return "data:image/webp;base64," + Base64.encodeToString(w, Base64.NO_WRAP); }
}
