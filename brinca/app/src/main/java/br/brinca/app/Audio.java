package br.brinca.app;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** Tira só o som de um arquivo de vídeo (sem recodificar), guarda em Música/Brinca e lista os já baixados. */
class Audio {
    static class Baixado {
        String nome; Uri uri; long durMs; long tamanho; File arquivo;
    }

    /** Copia a faixa de áudio para um .m4a. Devolve o tamanho em bytes. */
    static long extrair(File video, File m4a) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mx = null;
        boolean iniciou = false;
        try {
            ex.setDataSource(video.getAbsolutePath());
            int faixa = -1; MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { faixa = i; fmt = f; break; }
            }
            if (faixa < 0) throw new Exception("O arquivo baixado não tem faixa de som.");
            ex.selectTrack(faixa);
            if (m4a.exists()) m4a.delete();
            mx = new MediaMuxer(m4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int destino = mx.addTrack(fmt);
            mx.start(); iniciou = true;
            ByteBuffer buf = ByteBuffer.allocate(1 << 20);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                buf.clear();
                int n = ex.readSampleData(buf, 0);
                if (n < 0) break;
                info.offset = 0; info.size = n;
                info.presentationTimeUs = ex.getSampleTime();
                info.flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                mx.writeSampleData(destino, buf, info);
                ex.advance();
            }
        } finally {
            try { if (mx != null) { if (iniciou) mx.stop(); mx.release(); } } catch (Exception e) { /* nada */ }
            ex.release();
        }
        return m4a.length();
    }

    static String limparNome(String t) {
        String n = t == null ? "" : t.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (n.isEmpty()) n = "audio";
        return n.length() > 80 ? n.substring(0, 80).trim() : n;
    }

    /** Guarda em Música/Brinca. A partir do Android 10 vai para a biblioteca de mídia; antes, para a pasta do app. */
    static Uri salvar(Context c, File m4a, String titulo) throws IOException {
        String nome = limparNome(titulo);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver r = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, nome + ".m4a");
            v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Brinca");
            v.put(MediaStore.Audio.Media.IS_PENDING, 1);
            Uri u = r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("O Android não deixou criar o arquivo em Música.");
            try (InputStream in = new FileInputStream(m4a); OutputStream out = r.openOutputStream(u)) { copiar(in, out); }
            ContentValues pronto = new ContentValues();
            pronto.put(MediaStore.Audio.Media.IS_PENDING, 0);
            r.update(u, pronto, null, null);
            return u;
        }
        File dir = new File(c.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Brinca");
        dir.mkdirs();
        File f = new File(dir, nome + ".m4a");
        for (int i = 2; f.exists(); i++) f = new File(dir, nome + " (" + i + ").m4a");
        try (InputStream in = new FileInputStream(m4a); OutputStream out = new java.io.FileOutputStream(f)) { copiar(in, out); }
        return Uri.fromFile(f);
    }

    private static void copiar(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }

    static List<Baixado> listar(Context c) {
        List<Baixado> r = new ArrayList<>();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                String[] cols = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE};
                try (Cursor q = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                        MediaStore.Audio.Media.RELATIVE_PATH + " LIKE ?", new String[]{Environment.DIRECTORY_MUSIC + "/Brinca/%"},
                        MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
                    while (q != null && q.moveToNext()) {
                        Baixado b = new Baixado();
                        b.uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, q.getLong(0));
                        b.nome = q.getString(1).replaceAll("\\.m4a$", "");
                        b.durMs = q.getLong(2); b.tamanho = q.getLong(3);
                        r.add(b);
                    }
                }
            } else {
                File dir = new File(c.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Brinca");
                File[] fs = dir.listFiles();
                if (fs != null) {
                    java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                    for (File f : fs) { Baixado b = new Baixado(); b.arquivo = f; b.uri = Uri.fromFile(f); b.nome = f.getName().replaceAll("\\.m4a$", ""); b.tamanho = f.length(); r.add(b); }
                }
            }
        } catch (Exception e) { Reg.a("listar baixados: " + e); }
        return r;
    }

    static void apagar(Context c, Baixado b) {
        try {
            if (b.arquivo != null) b.arquivo.delete(); else c.getContentResolver().delete(b.uri, null, null);
        } catch (Exception e) { Reg.a("apagar: " + e); }
    }
}
