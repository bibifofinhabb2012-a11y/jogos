package br.cenafalada.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import org.json.JSONObject;

/** Informações e quadros de um arquivo de vídeo ou áudio (file:// ou content://). */
final class Midia {
    private Midia() {}

    static Uri uri(String s) {
        if (s.startsWith("/")) return Uri.fromFile(new java.io.File(s));
        return Uri.parse(s);
    }

    static MediaMetadataRetriever abrir(Context c, Uri u) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        r.setDataSource(c, u);
        return r;
    }

    /** {duracao (ms), largura, altura (já de pé, como aparece), temVideo, temAudio} */
    static JSONObject info(Context c, Uri u) throws Exception {
        MediaMetadataRetriever r = abrir(c, u);
        try {
            long dur = num(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            int w = (int) num(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = (int) num(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int rot = (int) num(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            if (rot == 90 || rot == 270) { int t = w; w = h; h = t; }
            boolean video = "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
            boolean audio = "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
            return new JSONObject().put("duracao", dur).put("largura", w).put("altura", h)
                    .put("temVideo", video).put("temAudio", audio);
        } finally {
            try { r.release(); } catch (Exception e) { /* nada */ }
        }
    }

    static String nome(Context c, Uri u) {
        if ("file".equals(u.getScheme())) return u.getLastPathSegment();
        try (Cursor k = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (k != null && k.moveToFirst()) return k.getString(0);
        } catch (Exception e) { /* sem nome */ }
        return "arquivo";
    }

    /** Quadro mais próximo do instante pedido, reduzido para no máximo `lado` pixels no lado maior. */
    static Bitmap quadro(MediaMetadataRetriever r, long ms, int lado) {
        Bitmap b;
        if (Build.VERSION.SDK_INT >= 27) {
            b = r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, lado, lado);
        } else {
            b = r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
            if (b != null) b = reduzir(b, lado);
        }
        return b;
    }

    static Bitmap reduzir(Bitmap b, int lado) {
        int w = b.getWidth(), h = b.getHeight(), m = Math.max(w, h);
        if (m <= lado) return b;
        float f = (float) lado / m;
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * f)), Math.max(1, Math.round(h * f)), true);
    }

    static byte[] jpeg(Bitmap b, int qualidade) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, qualidade, o);
        return o.toByteArray();
    }

    private static long num(String s) {
        try { return s == null ? 0 : Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }
}
