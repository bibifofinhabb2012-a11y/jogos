package br.cenafalada.app;

import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;

/** Fotos da galeria do celular (MediaStore) para o seletor com descrição, e miniaturas leves. */
final class Galeria {
    private Galeria() {}

    /** Lista as fotos mais recentes. Resposta: window.galeriaListada(json, erro). depoisDoPedido: veio da janela de permissão. */
    static void listar(MainActivity tela, int limite, boolean depoisDoPedido) {
        new Thread(() -> {
            JSONArray lista = new JSONArray();
            String erro = "";
            if (!tela.temGaleria()) {
                erro = depoisDoPedido ? "Sem a permissão de fotos não dá para mostrar a galeria aqui. Use Escolher pelo seletor do Android, ou libere em Configurações do Android, Apps, Linear Video, Permissões." : "Sem permissão para ver as fotos.";
            } else {
                Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                String[] cols = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_ADDED,
                        MediaStore.Images.Media.DATE_MODIFIED, MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT};
                try (Cursor c = tela.getContentResolver().query(base, cols, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                    if (c != null) {
                        while (c.moveToNext() && lista.length() < limite) {
                            long id = c.getLong(0);
                            lista.put(new JSONObject()
                                    .put("uri", ContentUris.withAppendedId(base, id).toString())
                                    .put("nome", c.getString(1) == null ? "foto" : c.getString(1))
                                    .put("quando", c.getLong(2) * 1000L)
                                    .put("mod", c.getLong(3))
                                    .put("largura", c.getInt(4))
                                    .put("altura", c.getInt(5))
                                    .put("imagem", true));
                        }
                    }
                } catch (Exception e) {
                    erro = "Não consegui ler a galeria: " + e.getMessage();
                }
            }
            tela.js("window.galeriaListada && window.galeriaListada(" + JSONObject.quote(lista.toString()) + "," + JSONObject.quote(erro) + ")");
        }).start();
    }

    /** Miniatura já de pé (com a rotação do arquivo), do lado maior pedido; null se não abrir. */
    static Bitmap miniatura(MainActivity tela, String uri, int lado) {
        Uri u = Midia.uri(uri);
        if (Build.VERSION.SDK_INT >= 29) {
            try { return tela.getContentResolver().loadThumbnail(u, new Size(lado, lado), null); } catch (Exception e) { /* tenta o jeito antigo */ }
        }
        try {
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            try (InputStream in = tela.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, op); }
            int amostra = 1;
            while (Math.max(op.outWidth, op.outHeight) / (amostra * 2) >= lado) amostra *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = amostra;
            Bitmap b;
            try (InputStream in = tela.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o2); }
            return b == null ? null : Midia.reduzir(b, lado);
        } catch (Exception e) {
            return null;
        }
    }

    /** data:image/jpeg;base64,... da miniatura, ou "" se não abrir. */
    static String miniaturaUrl(MainActivity tela, String uri, int lado) {
        Bitmap b = miniatura(tela, uri, lado);
        if (b == null) return "";
        return "data:image/jpeg;base64," + Base64.encodeToString(Midia.jpeg(b, 70), Base64.NO_WRAP);
    }
}
