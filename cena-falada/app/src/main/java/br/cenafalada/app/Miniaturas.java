package br.cenafalada.app;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Fotos pequenas ao longo de um trecho do vídeo, para a linha do tempo de quem enxerga. */
final class Miniaturas {
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static volatile String ultimoPedido = "";

    private Miniaturas() {}

    static void pedir(MainActivity tela, String id, String uri, long ini, long fim, int n) {
        ultimoPedido = id;
        fila.execute(() -> {
            if (!id.equals(ultimoPedido)) return; // já pediram outro clipe
            JSONArray lista = new JSONArray();
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(tela, Midia.uri(uri));
                int q = Math.max(1, Math.min(12, n));
                long dur = Math.max(1, fim - ini);
                for (int i = 0; i < q; i++) {
                    if (!id.equals(ultimoPedido)) return;
                    long us = (ini + dur * (2L * i + 1) / (2L * q)) * 1000;
                    Bitmap b = Build.VERSION.SDK_INT >= 27
                            ? r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                            : r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (b == null) { lista.put(""); continue; }
                    if (Build.VERSION.SDK_INT < 27) {
                        float f = 160f / Math.max(b.getWidth(), b.getHeight());
                        if (f < 1) b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * f)), Math.max(1, Math.round(b.getHeight() * f)), true);
                    }
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    b.compress(Bitmap.CompressFormat.JPEG, 70, out);
                    lista.put("data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
                }
            } catch (Exception e) {
                /* vídeo ilegível: a linha do tempo fica sem fotos */
            } finally {
                try { r.release(); } catch (Exception e) { /* nada */ }
            }
            tela.js("window.miniaturas && window.miniaturas(" + JSONObject.quote(id) + "," + lista + ")");
        });
    }
}
