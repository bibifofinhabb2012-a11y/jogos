package br.tarotacessivel.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Fotos das cartas: abre (respeitando o giro gravado pela câmera), guarda a original até 1600 px
 * e a pronta (girada e cortada) até 1100 px no lado maior.
 */
class Fotos {
    static final int ORIGINAL = 1600, PRONTA = 1100;

    static void daCamera(MainActivity tela, String baralho, String carta, File f) {
        Baralhos.fila.execute(() -> {
            try {
                Bitmap b;
                try (InputStream in = new FileInputStream(f)) { b = abrir(in, ORIGINAL); }
                int giro;
                try (InputStream in = new FileInputStream(f)) { giro = giroExif(in); }
                b = girar(b, giro);
                JSONObject info = guardar(tela, baralho, carta, b);
                f.delete();
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** As fotos vão para as cartas da lista, na ordem do nome do arquivo (a ordem em que a câmera tirou). */
    static void daGaleria(MainActivity tela, String baralho, String listaJson, List<Uri> uris) {
        Baralhos.fila.execute(() -> {
            JSONArray feitas = new JSONArray();
            String erro = "";
            try {
                JSONArray cartas = new JSONArray(listaJson);
                List<String[]> itens = new ArrayList<>();
                for (Uri u : uris) itens.add(new String[]{u.toString(), nome(tela, u)});
                itens.sort((a, b) -> naturalmente(a[1], b[1]));
                int total = Math.min(itens.size(), cartas.length());
                for (int k = 0; k < total; k++) {
                    String carta = cartas.getString(k);
                    try {
                        Uri u = Uri.parse(itens.get(k)[0]);
                        Bitmap b;
                        try (InputStream in = tela.getContentResolver().openInputStream(u)) { b = abrir(in, ORIGINAL); }
                        int giro;
                        try (InputStream in = tela.getContentResolver().openInputStream(u)) { giro = giroExif(in); }
                        b = girar(b, giro);
                        guardar(tela, baralho, carta, b);
                        feitas.put(new JSONObject().put("carta", carta).put("arquivo", itens.get(k)[1]));
                    } catch (Exception e) {
                        feitas.put(new JSONObject().put("carta", carta).put("erro", String.valueOf(e.getMessage())));
                    }
                    tela.js("window.fotosProgresso && window.fotosProgresso(" + (k + 1) + "," + total + ")");
                }
                if (uris.size() > cartas.length()) erro = "sobraram " + (uris.size() - cartas.length()) + " fotos sem carta";
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
            }
            tela.js("window.fotosImportadas && window.fotosImportadas(" + JSONObject.quote(feitas.toString()) + "," + JSONObject.quote(erro) + ")");
        });
    }

    /** ajuste: {giro: 0|90|180|270, corte: {e, d, c, b} em porcentagem, auto: true para achar a carta sozinho}. */
    static void ajustar(MainActivity tela, String baralho, String carta, String ajusteJson) {
        Baralhos.fila.execute(() -> {
            try {
                File d = tela.baralhos.pasta(baralho);
                if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
                File orig = new File(d, carta + "-orig.jpg");
                if (!orig.exists()) throw new Exception("esta carta não tem a foto original guardada");
                Bitmap b = BitmapFactory.decodeFile(orig.getAbsolutePath());
                JSONObject a = new JSONObject(ajusteJson);
                b = girar(b, a.optInt("giro", 0));
                JSONObject corte = a.optJSONObject("corte");
                JSONObject info = new JSONObject();
                if (a.optBoolean("auto")) {
                    int[] r = acharCarta(b);
                    if (r != null) {
                        b = Bitmap.createBitmap(b, r[0], r[1], r[2] - r[0], r[3] - r[1]);
                        info.put("auto", true);
                    } else info.put("auto", false);
                } else if (corte != null) {
                    int w = b.getWidth(), h = b.getHeight();
                    int e = (int) (w * clamp(corte.optDouble("e", 0)) / 100), dd = (int) (w * clamp(corte.optDouble("d", 0)) / 100);
                    int c = (int) (h * clamp(corte.optDouble("c", 0)) / 100), bb = (int) (h * clamp(corte.optDouble("b", 0)) / 100);
                    if (w - e - dd >= 20 && h - c - bb >= 20) b = Bitmap.createBitmap(b, e, c, w - e - dd, h - c - bb);
                }
                Bitmap pronta = reduzir(b, PRONTA);
                File f = new File(d, carta + ".jpg");
                try (OutputStream out = new FileOutputStream(f)) { pronta.compress(Bitmap.CompressFormat.JPEG, 88, out); }
                info.put("w", pronta.getWidth()).put("h", pronta.getHeight()).put("v", f.lastModified());
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** A foto tirada sem ajuda (cache/solo/foto.jpg) vira a foto da carta, girada como a leitura mandou. */
    static void guardarSolo(MainActivity tela, String baralho, String carta, int giro) {
        Baralhos.fila.execute(() -> {
            try {
                Bitmap b = BitmapFactory.decodeFile(tela.sozinha.arquivo().getAbsolutePath());
                if (b == null) throw new Exception("a foto sumiu; tire de novo");
                b = girar(b, giro);
                JSONObject info = guardar(tela, baralho, carta, b);
                info.put("solo", true);
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    static double clamp(double v) { return Math.max(0, Math.min(45, v)); }

    /** Para quem já tem a imagem pronta (as cartas recortadas do PDF). */
    static JSONObject guardarBitmap(Context ctx, String baralho, String carta, Bitmap b) throws Exception { return guardar(ctx, baralho, carta, b); }

    private static JSONObject guardar(Context ctx, String baralho, String carta, Bitmap b) throws Exception {
        File d = ((MainActivity) ctx).baralhos.pasta(baralho);
        if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
        if (!d.exists()) d.mkdirs();
        try (OutputStream out = new FileOutputStream(new File(d, carta + "-orig.jpg"))) { b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
        Bitmap pronta = reduzir(b, PRONTA);
        File f = new File(d, carta + ".jpg");
        try (OutputStream out = new FileOutputStream(f)) { pronta.compress(Bitmap.CompressFormat.JPEG, 88, out); }
        return new JSONObject().put("w", pronta.getWidth()).put("h", pronta.getHeight()).put("v", f.lastModified());
    }

    static Bitmap abrir(InputStream in, int max) throws Exception {
        byte[] dados = Baralhos.ler(in);
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(dados, 0, dados.length, op);
        if (op.outWidth <= 0) throw new Exception("não é uma imagem");
        int amostra = 1;
        while (Math.max(op.outWidth, op.outHeight) / (amostra * 2) >= max) amostra *= 2;
        op = new BitmapFactory.Options();
        op.inSampleSize = amostra;
        Bitmap b = BitmapFactory.decodeByteArray(dados, 0, dados.length, op);
        if (b == null) throw new Exception("não consegui abrir a imagem");
        return reduzir(b, max);
    }

    static Bitmap reduzir(Bitmap b, int max) {
        int m = Math.max(b.getWidth(), b.getHeight());
        if (m <= max) return b;
        float s = max / (float) m;
        return Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
    }

    static int giroExif(InputStream in) {
        try {
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            return o == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception e) { return 0; }
    }

    static Bitmap girar(Bitmap b, int graus) {
        graus = ((graus % 360) + 360) % 360;
        if (graus == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(graus);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    /**
     * Acha a carta sobre a mesa: a cor do fundo é a das bordas da foto; a carta é o maior bloco de linhas e colunas
     * com bastante coisa diferente dela. Devolve {esquerda, cima, direita, baixo} ou null.
     */
    static int[] acharCarta(Bitmap b) {
        int W = b.getWidth(), H = b.getHeight();
        float s = 240f / Math.max(W, H);
        int w = Math.max(8, Math.round(W * s)), h = Math.max(8, Math.round(H * s));
        Bitmap p = Bitmap.createScaledBitmap(b, w, h, true);
        int[] px = new int[w * h];
        p.getPixels(px, 0, w, 0, 0, w, h);
        // fundo: mediana de cada canal nas bordas
        List<Integer> rs = new ArrayList<>(), gs = new ArrayList<>(), bs = new ArrayList<>();
        for (int x = 0; x < w; x++) for (int y : new int[]{0, 1, h - 2, h - 1}) { int c = px[y * w + x]; rs.add((c >> 16) & 255); gs.add((c >> 8) & 255); bs.add(c & 255); }
        for (int y = 0; y < h; y++) for (int x : new int[]{0, 1, w - 2, w - 1}) { int c = px[y * w + x]; rs.add((c >> 16) & 255); gs.add((c >> 8) & 255); bs.add(c & 255); }
        java.util.Collections.sort(rs); java.util.Collections.sort(gs); java.util.Collections.sort(bs);
        int fr = rs.get(rs.size() / 2), fg = gs.get(gs.size() / 2), fb = bs.get(bs.size() / 2);
        int[] porLinha = new int[h], porColuna = new int[w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[y * w + x];
            int dr = ((c >> 16) & 255) - fr, dg = ((c >> 8) & 255) - fg, db = (c & 255) - fb;
            if (dr * dr + dg * dg + db * db > 55 * 55) { porLinha[y]++; porColuna[x]++; }
        }
        int[] lin = faixa(porLinha, w), col = faixa(porColuna, h);
        if (lin == null || col == null) return null;
        int e = (int) (col[0] / s), d = (int) ((col[1] + 1) / s), c = (int) (lin[0] / s), bx = (int) ((lin[1] + 1) / s);
        e = Math.max(0, e); c = Math.max(0, c); d = Math.min(W, d); bx = Math.min(H, bx);
        // nada achado, ou achou a foto inteira: não corta
        if (d - e < W * 0.15 || bx - c < H * 0.15) return null;
        if (d - e > W * 0.97 && bx - c > H * 0.97) return null;
        return new int[]{e, c, d, bx};
    }

    /** O trecho contínuo mais longo em que mais de 35% da linha (ou coluna) é diferente do fundo. */
    private static int[] faixa(int[] contagem, int tamanho) {
        int melhorIni = -1, melhorFim = -1, ini = -1;
        for (int k = 0; k <= contagem.length; k++) {
            boolean cheio = k < contagem.length && contagem[k] > tamanho * 0.35;
            if (cheio && ini < 0) ini = k;
            if (!cheio && ini >= 0) {
                if (k - 1 - ini > melhorFim - melhorIni) { melhorIni = ini; melhorFim = k - 1; }
                ini = -1;
            }
        }
        return melhorIni < 0 ? null : new int[]{melhorIni, melhorFim};
    }

    static String nome(Context ctx, Uri u) {
        try (Cursor c = ctx.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) { String n = c.getString(0); if (n != null) return n; }
        } catch (Exception e) { /* sem nome */ }
        String s = u.getLastPathSegment();
        return s == null ? "" : s;
    }

    /** Compara nomes com números pelo valor ("foto 2" antes de "foto 10"). */
    static int naturalmente(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int fi = i, fj = j;
                while (fi < a.length() && Character.isDigit(a.charAt(fi))) fi++;
                while (fj < b.length() && Character.isDigit(b.charAt(fj))) fj++;
                String na = a.substring(i, fi).replaceFirst("^0+(?=.)", ""), nb = b.substring(j, fj).replaceFirst("^0+(?=.)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
                i = fi; j = fj;
            } else {
                int c = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y));
                if (c != 0) return c;
                i++; j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }
}
