package br.cenafalada.app;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Base64;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Fotos: abrir já de pé (EXIF), aplicar a edição (girar, espelhar, cortar no formato com o rosto no centro,
 * zoom, cor, brilho, contraste, nitidez, textos), prévia pequena para a página e cópia editada na galeria.
 * A edição nunca muda o arquivo original.
 */
final class Foto {
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static FaceDetector rostos;

    private Foto() {}

    // ---------- abrir ----------

    static int[] tamanho(Context ctx, String caminho) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = ctx.getContentResolver().openInputStream(Midia.uri(caminho))) { BitmapFactory.decodeStream(in, null, o); }
        int giro = giroExif(ctx, caminho);
        return giro == 90 || giro == 270 ? new int[]{o.outHeight, o.outWidth} : new int[]{o.outWidth, o.outHeight};
    }

    private static int giroExif(Context ctx, String caminho) {
        try (InputStream in = ctx.getContentResolver().openInputStream(Midia.uri(caminho))) {
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90: case ExifInterface.ORIENTATION_TRANSPOSE: return 90;
                case ExifInterface.ORIENTATION_ROTATE_180: case ExifInterface.ORIENTATION_FLIP_VERTICAL: return 180;
                case ExifInterface.ORIENTATION_ROTATE_270: case ExifInterface.ORIENTATION_TRANSVERSE: return 270;
                default: return 0;
            }
        } catch (Exception e) { return 0; }
    }

    private static boolean espelhoExif(Context ctx, String caminho) {
        try (InputStream in = ctx.getContentResolver().openInputStream(Midia.uri(caminho))) {
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            return o == ExifInterface.ORIENTATION_FLIP_HORIZONTAL || o == ExifInterface.ORIENTATION_FLIP_VERTICAL
                    || o == ExifInterface.ORIENTATION_TRANSPOSE || o == ExifInterface.ORIENTATION_TRANSVERSE;
        } catch (Exception e) { return false; }
    }

    /** A foto de pé, com o lado maior até maxLado. */
    static Bitmap abrir(Context ctx, String caminho, int maxLado) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = ctx.getContentResolver().openInputStream(Midia.uri(caminho))) { BitmapFactory.decodeStream(in, null, o); }
        int amostra = 1;
        while (Math.max(o.outWidth, o.outHeight) / (amostra * 2) >= maxLado) amostra *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = amostra;
        Bitmap b;
        try (InputStream in = ctx.getContentResolver().openInputStream(Midia.uri(caminho))) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new Exception("Não consegui abrir a foto. Ela pode ter sido apagada ou movida da galeria: escolha a foto de novo.");
        Matrix m = new Matrix();
        if (espelhoExif(ctx, caminho)) m.postScale(-1, 1);
        int giro = giroExif(ctx, caminho);
        if (giro != 0) m.postRotate(giro);
        float f = (float) maxLado / Math.max(b.getWidth(), b.getHeight());
        if (f < 1) m.postScale(f, f);
        if (!m.isIdentity()) b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        return b;
    }

    // ---------- editar ----------

    /**
     * e: {girar (0|90|180|270), espelhar, corte (original|quadrado|vertical|horizontal|retrato), zoom (100..300),
     *     filtro, brilho (-100..100), contraste (-100..100), nitidez (0..100), textos:[{texto, posicao, tamanho}]}
     */
    static Bitmap aplicar(Context ctx, Bitmap b, JSONObject e) throws Exception {
        if (e == null) e = new JSONObject();
        Matrix m = new Matrix();
        if (e.optBoolean("espelhar")) m.postScale(-1, 1);
        int giro = ((e.optInt("girar", 0) % 360) + 360) % 360;
        if (giro != 0) m.postRotate(giro);
        if (!m.isIdentity()) b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        b = cortar(b, e.optString("corte", "original"), e.optInt("zoom", 100) / 100f);
        b = cor(b, e);
        int nit = e.optInt("nitidez", 0);
        if (nit > 0) b = nitidez(b, nit / 100f);
        // estilo de câmera ou filme (grão, cantos escuros, moldura, data): depois da cor, antes dos textos
        String estilo = e.optString("camera", "");
        if (Filme.existe(estilo)) b = Filme.aplicar(b, estilo, e.has("dataFoto") ? e.optBoolean("dataFoto") : null);
        JSONArray textos = e.optJSONArray("textos");
        if (textos != null && textos.length() > 0) {
            b = b.isMutable() ? b : b.copy(Bitmap.Config.ARGB_8888, true);
            Canvas c = new Canvas(b);
            for (int i = 0; i < textos.length(); i++) texto(c, b.getWidth(), b.getHeight(), textos.getJSONObject(i));
        }
        return b;
    }

    /** Corta na proporção pedida, com o rosto maior no centro (ou o centro da foto, se não houver rosto). */
    private static Bitmap cortar(Bitmap b, String corte, float zoom) {
        int w = b.getWidth(), h = b.getHeight();
        float prop;
        switch (corte) {
            case "quadrado": prop = 1f; break;
            case "vertical": prop = 9f / 16f; break;
            case "retrato": prop = 4f / 5f; break;
            case "horizontal": prop = 16f / 9f; break;
            default: prop = (float) w / h; break;
        }
        float cw = w, ch = w / prop;
        if (ch > h) { ch = h; cw = h * prop; }
        zoom = Math.max(1f, Math.min(3f, zoom));
        cw /= zoom; ch /= zoom;
        if (Math.abs(cw - w) < 2 && Math.abs(ch - h) < 2) return b;
        float cx = w / 2f, cy = h / 2f;
        Rect r = maiorRosto(b);
        if (r != null) { cx = r.exactCenterX(); cy = r.exactCenterY() + r.height() * 0.15f; }
        float x = Math.max(0, Math.min(w - cw, cx - cw / 2)), y = Math.max(0, Math.min(h - ch, cy - ch / 2));
        return Bitmap.createBitmap(b, Math.round(x), Math.round(y), Math.max(1, Math.round(cw)), Math.max(1, Math.round(ch)));
    }

    private static Rect maiorRosto(Bitmap b) {
        try {
            if (rostos == null) rostos = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(0.08f).build());
            float f = Math.min(1f, 800f / Math.max(b.getWidth(), b.getHeight()));
            Bitmap p = f < 1 ? Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * f), Math.round(b.getHeight() * f), true) : b;
            List<Face> fs = Tasks.await(rostos.process(InputImage.fromBitmap(p, 0)), 4, TimeUnit.SECONDS);
            Rect melhor = null;
            for (Face fc : fs) { Rect r = fc.getBoundingBox(); if (melhor == null || r.width() * r.height() > melhor.width() * melhor.height()) melhor = r; }
            if (melhor == null) return null;
            return new Rect(Math.round(melhor.left / f), Math.round(melhor.top / f), Math.round(melhor.right / f), Math.round(melhor.bottom / f));
        } catch (Exception e) { return null; }
    }

    /** Filtro, brilho e contraste numa matriz de cor só (os mesmos nomes dos filtros de vídeo). */
    static Bitmap cor(Bitmap b, JSONObject e) {
        ColorMatrix cm = new ColorMatrix();
        switch (e.optString("filtro", "nenhum")) {
            case "pb": cm.setSaturation(0); break;
            case "sepia": cm.set(new float[]{0.393f, 0.769f, 0.189f, 0, 0, 0.349f, 0.686f, 0.168f, 0, 0, 0.272f, 0.534f, 0.131f, 0, 0, 0, 0, 0, 1, 0}); break;
            case "quente": cm.setScale(1.12f, 1.03f, 0.85f, 1f); break;
            case "frio": cm.setScale(0.88f, 1f, 1.15f, 1f); break;
            case "vivo": cm.setSaturation(1.4f); break;
            case "suave": cm.setSaturation(0.6f); break;
            case "noite": cm.setScale(0.6f, 0.72f, 1.02f, 1f); break;
            default: break;
        }
        float br = e.optInt("brilho", 0) / 100f * 255f * 0.5f;
        float ct = 1f + e.optInt("contraste", 0) / 100f;
        if (br != 0 || ct != 1f) {
            float t = (1f - ct) * 128f + br;
            cm.postConcat(new ColorMatrix(new float[]{ct, 0, 0, 0, t, 0, ct, 0, 0, t, 0, 0, ct, 0, t, 0, 0, 0, 1, 0}));
        }
        if (isIdentidade(cm)) return b;
        Bitmap s = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        new Canvas(s).drawBitmap(b, 0, 0, p);
        return s;
    }

    private static boolean isIdentidade(ColorMatrix cm) {
        float[] a = cm.getArray(), id = new ColorMatrix().getArray();
        for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - id[i]) > 1e-4) return false;
        return true;
    }

    /** Nitidez: realça bordas (a foto menos a versão borrada). */
    private static Bitmap nitidez(Bitmap b, float forca) {
        int w = b.getWidth(), h = b.getHeight();
        Bitmap borrada = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, Math.max(1, w / 3), Math.max(1, h / 3), true), w, h, true);
        int[] o = new int[w * h], d = new int[w * h];
        b.getPixels(o, 0, w, 0, 0, w, h);
        borrada.getPixels(d, 0, w, 0, 0, w, h);
        float k = forca * 1.2f;
        for (int i = 0; i < o.length; i++) {
            int a = o[i], q = d[i];
            int r = lim(((a >> 16) & 255) + Math.round(k * (((a >> 16) & 255) - ((q >> 16) & 255))));
            int g = lim(((a >> 8) & 255) + Math.round(k * (((a >> 8) & 255) - ((q >> 8) & 255))));
            int bl = lim((a & 255) + Math.round(k * ((a & 255) - (q & 255))));
            o[i] = (a & 0xff000000) | (r << 16) | (g << 8) | bl;
        }
        Bitmap s = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        s.setPixels(o, 0, w, 0, 0, w, h);
        return s;
    }

    private static int lim(int v) { return v < 0 ? 0 : Math.min(255, v); }

    /** Texto branco com contorno e fundo escuro, como no vídeo. */
    private static void texto(Canvas c, int w, int h, JSONObject t) {
        String s = t.optString("texto", "");
        if (s.isEmpty()) return;
        String tam = t.optString("tamanho", "medio");
        float fonte = Math.min(w, h) * ("grande".equals(tam) ? 0.085f : "pequeno".equals(tam) ? 0.045f : 0.062f);
        fonte = Math.max(16, fonte);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(fonte); tp.setColor(Color.WHITE); tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        int larguraMax = (int) (w * 0.9f);
        StaticLayout lay = layout(s, tp, larguraMax);
        int lw = 0;
        for (int i = 0; i < lay.getLineCount(); i++) lw = Math.max(lw, (int) Math.ceil(lay.getLineWidth(i)));
        lw = Math.max(1, lw);
        lay = layout(s, tp, lw);
        int pad = (int) (fonte * 0.35f), bw = lw + 2 * pad, bh = lay.getHeight() + 2 * pad;
        String pos = t.optString("posicao", "base");
        float x = (w - bw) / 2f, y = "topo".equals(pos) ? h * 0.05f : "centro".equals(pos) ? (h - bh) / 2f : h * 0.95f - bh;
        Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
        fundo.setColor(Color.argb(150, 0, 0, 0));
        c.drawRoundRect(new RectF(x, y, x + bw, y + bh), pad, pad, fundo);
        c.save();
        c.translate(x + pad, y + pad);
        TextPaint contorno = new TextPaint(tp);
        contorno.setStyle(Paint.Style.STROKE); contorno.setStrokeWidth(fonte * 0.08f); contorno.setColor(Color.BLACK);
        layout(s, contorno, lw).draw(c);
        lay.draw(c);
        c.restore();
    }

    private static StaticLayout layout(String s, TextPaint tp, int largura) {
        if (Build.VERSION.SDK_INT >= 23) return StaticLayout.Builder.obtain(s, 0, s.length(), tp, largura).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        return new StaticLayout(s, tp, largura, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
    }

    // ---------- respostas para a página ----------

    /** Prévia pequena da foto editada. Resposta: window.fotoPrevia(id, dataURL, largura, altura, erro). */
    static void previa(MainActivity tela, String id, String caminho, String edicao) {
        fila.execute(() -> {
            try {
                Bitmap b = aplicar(tela, abrir(tela, caminho, 1000), edicao == null || edicao.isEmpty() ? null : new JSONObject(edicao));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 82, out);
                String url = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                tela.js("window.fotoPrevia && window.fotoPrevia(" + JSONObject.quote(id) + "," + JSONObject.quote(url) + "," + b.getWidth() + "," + b.getHeight() + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPrevia && window.fotoPrevia(" + JSONObject.quote(id) + ",'',0,0," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Cópia editada em tamanho cheio, na galeria. Resposta: window.fotoSalva(id, uri, erro). */
    static void salvar(MainActivity tela, String id, String caminho, String edicao, String nome) {
        fila.execute(() -> {
            try {
                Bitmap b = aplicar(tela, abrir(tela, caminho, 4096), new JSONObject(edicao));
                File tmp = new File(tela.getCacheDir(), "editada.jpg");
                try (OutputStream out = new java.io.FileOutputStream(tmp)) { b.compress(Bitmap.CompressFormat.JPEG, 94, out); }
                Uri u = guardarNaGaleria(tela, tmp, nome);
                tmp.delete();
                tela.js("window.fotoSalva && window.fotoSalva(" + JSONObject.quote(id) + "," + JSONObject.quote(u.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoSalva && window.fotoSalva(" + JSONObject.quote(id) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /**
     * Foto pronta para virar clipe: de pé, com a edição aplicada, até 1920 px, em fotos/clipe-*.jpg.
     * Resposta: window.fotoClipe(id, json {caminho, largura, altura}, erro).
     */
    static void paraClipe(MainActivity tela, String id, String caminho, String edicao) {
        fila.execute(() -> {
            try {
                JSONObject o = paraClipe(tela, caminho, edicao);
                tela.js("window.fotoClipe && window.fotoClipe(" + JSONObject.quote(id) + "," + JSONObject.quote(o.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoClipe && window.fotoClipe(" + JSONObject.quote(id) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** A foto de pé, editada, até 1920 px e com lados pares, gravada em fotos/clipe-*.jpg. {caminho, nome, largura, altura} */
    static JSONObject paraClipe(Context tela, String caminho, String edicao) throws Exception {
        Bitmap b = abrir(tela, caminho, 1920);
        if (edicao != null && !edicao.isEmpty()) b = aplicar(tela, b, new JSONObject(edicao));
        // números pares: o codificador de vídeo pede
        int w = b.getWidth() & ~1, h = b.getHeight() & ~1;
        if (w != b.getWidth() || h != b.getHeight()) b = Bitmap.createBitmap(b, 0, 0, Math.max(2, w), Math.max(2, h));
        File pasta = new File(tela.getExternalFilesDir(null), "fotos");
        if (!pasta.exists() && !pasta.mkdirs()) pasta = tela.getFilesDir();
        File f = new File(pasta, "clipe-" + System.currentTimeMillis() + "-" + (int) (Math.random() * 1000) + ".jpg");
        try (OutputStream out = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 92, out); }
        return new JSONObject().put("caminho", f.getAbsolutePath()).put("nome", f.getName()).put("largura", b.getWidth()).put("altura", b.getHeight());
    }

    /**
     * Várias fotos da galeria viram fotos de clipe (montagem rápida). lista: [{uri, edicao?}] (edicao: a das Minhas fotos, opcional), resposta window.fotosPreparadas(id, json, erro)
     * com [{uri, caminho, largura, altura} ou {uri, erro}], na mesma ordem; andamento em window.fotosPreparando(id, feitas, total).
     */
    static void prepararVarias(MainActivity tela, String id, String lista) {
        fila.execute(() -> {
            try {
                JSONArray ent = new JSONArray(lista), saida = new JSONArray();
                for (int i = 0; i < ent.length(); i++) {
                    String u = ent.getJSONObject(i).getString("uri");
                    JSONObject ed = ent.getJSONObject(i).optJSONObject("edicao");
                    JSONObject o;
                    try { o = paraClipe(tela, u, ed == null ? "" : ed.toString()); }
                    catch (Throwable e) { o = new JSONObject().put("erro", String.valueOf(e.getMessage())); }
                    saida.put(o.put("uri", u));
                    tela.js("window.fotosPreparando && window.fotosPreparando(" + JSONObject.quote(id) + "," + (i + 1) + "," + ent.length() + ")");
                }
                tela.js("window.fotosPreparadas && window.fotosPreparadas(" + JSONObject.quote(id) + "," + JSONObject.quote(saida.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotosPreparadas && window.fotosPreparadas(" + JSONObject.quote(id) + ",'[]'," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** A foto (já com a edição, se houver) para descrever. */
    static Bitmap paraDescrever(Context ctx, String caminho, String edicao) throws Exception {
        Bitmap b = abrir(ctx, caminho, 1024);
        return edicao == null || edicao.isEmpty() ? b : aplicar(ctx, b, new JSONObject(edicao));
    }

    /** Copia um JPEG para Imagens/Linear Video (aparece na galeria). */
    static Uri guardarNaGaleria(Context ctx, File f, String nome) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, nome);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Linear Video");
            v.put(MediaStore.Images.Media.IS_PENDING, 1);
            colecao = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Linear Video");
            if (!pasta.exists()) pasta.mkdirs();
            v.put(MediaStore.Images.Media.DATA, new File(pasta, nome).getAbsolutePath());
            colecao = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        }
        Uri u = ctx.getContentResolver().insert(colecao, v);
        if (u == null) throw new Exception("o Android não criou o arquivo");
        try (InputStream in = new FileInputStream(f); OutputStream out = ctx.getContentResolver().openOutputStream(u)) {
            if (out == null) throw new Exception("o Android não abriu o arquivo");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues fim = new ContentValues();
            fim.put(MediaStore.Images.Media.IS_PENDING, 0);
            ctx.getContentResolver().update(u, fim, null, null);
        }
        return u;
    }
}
