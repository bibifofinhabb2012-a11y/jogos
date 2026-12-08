package br.tarotacessivel.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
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
 * Fotos das cartas: abre (respeitando o giro gravado pela câmera), guarda a original até 4000 px (a foto inteira,
 * para editar sem perder nada) e a pronta (endireitada, girada, cortada e com a cor ajustada) até 1600 px no lado maior.
 */
class Fotos {
    static final int ORIGINAL = 4000, PRONTA = 1600;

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

    /**
     * Refaz a foto pronta a partir da original (a foto inteira), nesta ordem:
     * inteira: true (nada de corte) | auto: true (acha a carta e endireita) | cantos: [8 frações] (endireita por eles);
     * folga (% de cada lado em volta da carta, padrão 3,5); giro 0|90|180|270; corte {e, d, c, b} em %;
     * brilho e contraste (-50 a 50). A resposta traz os cantos achados no automático, para a página guardar.
     */
    static void ajustar(MainActivity tela, String baralho, String carta, String ajusteJson) {
        Baralhos.fila.execute(() -> {
            try {
                File d = tela.baralhos.pasta(baralho);
                if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
                File orig = new File(d, carta + "-orig.jpg");
                if (!orig.exists()) throw new Exception("esta carta não tem a foto original guardada");
                Bitmap b = BitmapFactory.decodeFile(orig.getAbsolutePath());
                if (b == null) throw new Exception("não consegui abrir a foto original");
                JSONObject a = new JSONObject(ajusteJson);
                JSONObject info = new JSONObject();
                float folga = (float) Math.max(0, Math.min(25, a.optDouble("folga", Sozinha.FOLGA * 100))) / 100f;
                if (!a.optBoolean("inteira")) {
                    float[] cantos = null;
                    if (a.optBoolean("auto")) {
                        cantos = acharCantos(b);
                        info.put("auto", cantos != null);
                        if (cantos != null) { JSONArray c = new JSONArray(); for (float x : cantos) c.put(Math.round(x * 10000) / 10000.0); info.put("cantos", c); }
                    } else {
                        JSONArray c = a.optJSONArray("cantos");
                        if (c != null && c.length() == 8) { cantos = new float[8]; for (int k = 0; k < 8; k++) cantos[k] = (float) c.optDouble(k); }
                    }
                    if (cantos != null) { Bitmap e = endireitar(b, cantos, folga, ORIGINAL); if (e != null) b = e; }
                }
                b = girar(b, a.optInt("giro", 0));
                JSONObject corte = a.optJSONObject("corte");
                if (corte != null) {
                    int w = b.getWidth(), h = b.getHeight();
                    int e = (int) (w * clamp(corte.optDouble("e", 0)) / 100), dd = (int) (w * clamp(corte.optDouble("d", 0)) / 100);
                    int c = (int) (h * clamp(corte.optDouble("c", 0)) / 100), bb = (int) (h * clamp(corte.optDouble("b", 0)) / 100);
                    if (w - e - dd >= 20 && h - c - bb >= 20 && (e + dd + c + bb) > 0) b = Bitmap.createBitmap(b, e, c, w - e - dd, h - c - bb);
                }
                Bitmap pronta = cor(reduzir(b, PRONTA), a.optInt("brilho", 0), a.optInt("contraste", 0));
                File f = new File(d, carta + ".jpg");
                try (OutputStream out = new FileOutputStream(f)) { pronta.compress(Bitmap.CompressFormat.JPEG, 92, out); }
                info.put("w", pronta.getWidth()).put("h", pronta.getHeight()).put("v", f.lastModified());
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Brilho e contraste de -50 a 50 (0 = como está). */
    static Bitmap cor(Bitmap b, int brilho, int contraste) {
        if (brilho == 0 && contraste == 0) return b;
        float c = 1f + Math.max(-50, Math.min(50, contraste)) / 100f;
        float t = Math.max(-50, Math.min(50, brilho)) * 2.55f + 128f * (1f - c);
        ColorMatrix m = new ColorMatrix(new float[]{c, 0, 0, 0, t, 0, c, 0, 0, t, 0, 0, c, 0, t, 0, 0, 0, 1, 0});
        Bitmap r = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(m));
        new Canvas(r).drawBitmap(b, 0, 0, p);
        return r;
    }

    /**
     * Endireita a carta pelos 4 cantos (frações da foto, na ordem cima-esquerda, cima-direita, baixo-direita,
     * baixo-esquerda), com folga em volta (fração do tamanho da carta, de cada lado). Sem perder definição:
     * a saída tem o tamanho da carta na foto (até max). null se os cantos não fazem sentido.
     */
    static Bitmap endireitar(Bitmap b, float[] cantos, float folga, int max) {
        int W = b.getWidth(), H = b.getHeight();
        float[] src = new float[8];
        for (int k = 0; k < 4; k++) { src[2 * k] = cantos[2 * k] * W; src[2 * k + 1] = cantos[2 * k + 1] * H; }
        float larg = (Sozinha.dist(src, 0, 1) + Sozinha.dist(src, 3, 2)) / 2, alt = (Sozinha.dist(src, 0, 3) + Sozinha.dist(src, 1, 2)) / 2;
        if (larg < 40 || alt < 40) return null;
        // a folga vai para fora da carta: os cantos de destino ficam para dentro da imagem final
        float fx = larg * folga, fy = alt * folga;
        float ow0 = larg + 2 * fx, oh0 = alt + 2 * fy;
        float esc = Math.min(1f, max / Math.max(ow0, oh0));
        int ow = Math.max(2, Math.round(ow0 * esc)), oh = Math.max(2, Math.round(oh0 * esc));
        float ex = fx * esc, ey = fy * esc;
        float[] dst = {ex, ey, ow - ex, ey, ow - ex, oh - ey, ex, oh - ey};
        Matrix m = new Matrix();
        if (!m.setPolyToPoly(src, 0, dst, 0, 4)) return null;
        Bitmap r = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(r);
        // o que ficaria fora da foto (carta encostada na borda) sai na cor da mesa, não preto
        c.drawColor(corDaBorda(b));
        c.drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return r;
    }

    private static int corDaBorda(Bitmap b) {
        Bitmap p = Bitmap.createScaledBitmap(b, 32, 32, true);
        List<Integer> rs = new ArrayList<>(), gs = new ArrayList<>(), bs = new ArrayList<>();
        for (int k = 0; k < 32; k++) for (int[] xy : new int[][]{{k, 0}, {k, 31}, {0, k}, {31, k}}) {
            int c = p.getPixel(xy[0], xy[1]); rs.add((c >> 16) & 255); gs.add((c >> 8) & 255); bs.add(c & 255);
        }
        java.util.Collections.sort(rs); java.util.Collections.sort(gs); java.util.Collections.sort(bs);
        return 0xff000000 | (rs.get(rs.size() / 2) << 16) | (gs.get(gs.size() / 2) << 8) | bs.get(bs.size() / 2);
    }

    /** Os 4 cantos da carta na foto (frações), pelo mesmo cálculo da câmera (Sozinha.achar), ou null. */
    static float[] acharCantos(Bitmap b) {
        int W = b.getWidth(), H = b.getHeight();
        float s = 200f / Math.max(W, H);
        int w = Math.max(8, Math.round(W * s)), h = Math.max(8, Math.round(H * s));
        Bitmap p = Bitmap.createScaledBitmap(b, w, h, true);
        int[] px = new int[w * h];
        p.getPixels(px, 0, w, 0, 0, w, h);
        int[] Y = new int[w * h], U = new int[w * h], V = new int[w * h];
        for (int k = 0; k < w * h; k++) {
            int c = px[k], r = (c >> 16) & 255, g = (c >> 8) & 255, bl = c & 255;
            Y[k] = (77 * r + 150 * g + 29 * bl) >> 8;
            U[k] = ((-43 * r - 85 * g + 128 * bl) >> 8) + 128;
            V[k] = ((128 * r - 107 * g - 21 * bl) >> 8) + 128;
        }
        Sozinha.Achado a = Sozinha.achar(Y, U, V, w, h);
        if (!a.achou || a.cantos == null) return null;
        float area = (a.x1 - a.x0 + 1) * (a.y1 - a.y0 + 1) / (float) (w * h);
        if (area < 0.04f || area > 0.97f) return null;
        float[] c = new float[8];
        for (int k = 0; k < 4; k++) { c[2 * k] = (a.cantos[2 * k] + 0.5f) / w; c[2 * k + 1] = (a.cantos[2 * k + 1] + 0.5f) / h; }
        return c;
    }

    /**
     * A foto tirada pela câmera do app vira a foto da carta: a original é a foto inteira (cache/solo/inteira.jpg, até
     * 4000 px), a pronta é cache/solo/foto.jpg (a foto como saiu ou, se a pessoa pediu, a carta endireitada com folga), girada como a leitura mandou.
     * A resposta traz os cantos, que a página guarda no ajuste da carta para poder editar depois.
     */
    static void guardarSolo(MainActivity tela, String baralho, String carta, int giro) {
        Baralhos.fila.execute(() -> {
            try {
                File d = tela.baralhos.pasta(baralho);
                if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
                if (!d.exists()) d.mkdirs();
                File solo = tela.sozinha.arquivo(), pasta = solo.getParentFile();
                Bitmap b = BitmapFactory.decodeFile(solo.getAbsolutePath());
                if (b == null) throw new Exception("a foto sumiu; tire de novo");
                File inteira = new File(pasta, "inteira.jpg");
                File orig = new File(d, carta + "-orig.jpg");
                if (inteira.exists()) copiar(inteira, orig);
                else try (OutputStream out = new FileOutputStream(orig)) { b.compress(Bitmap.CompressFormat.JPEG, 93, out); }
                Bitmap pronta = reduzir(girar(b, giro), PRONTA);
                File f = new File(d, carta + ".jpg");
                try (OutputStream out = new FileOutputStream(f)) { pronta.compress(Bitmap.CompressFormat.JPEG, 92, out); }
                JSONObject info = new JSONObject().put("w", pronta.getWidth()).put("h", pronta.getHeight()).put("v", f.lastModified()).put("solo", true);
                File ij = new File(pasta, "info.json");
                if (inteira.exists() && ij.exists()) {
                    JSONObject o;
                    try (InputStream in = new FileInputStream(ij)) { o = new JSONObject(new String(Baralhos.ler(in), java.nio.charset.StandardCharsets.UTF_8)); }
                    if (o.has("cantos")) info.put("cantos", o.getJSONArray("cantos"));
                    if (!o.optBoolean("endireitada")) info.put("inteira", true);
                    info.put("folga", Sozinha.FOLGA * 100);
                }
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.fotoPronta && window.fotoPronta(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Resposta: window.editadaGuardada(baralho, carta, {w, h, v}, erro). */
    static void guardarEditada(MainActivity tela, String baralho, String carta, String base64) {
        Baralhos.fila.execute(() -> {
            try {
                File d = tela.baralhos.pasta(baralho);
                if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
                if (!d.exists()) d.mkdirs();
                int i = base64.indexOf(',');
                byte[] dados = android.util.Base64.decode(i >= 0 && i < 40 ? base64.substring(i + 1) : base64, android.util.Base64.DEFAULT);
                BitmapFactory.Options op = new BitmapFactory.Options();
                op.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(dados, 0, dados.length, op);
                if (op.outWidth <= 0) throw new Exception("a imagem editada veio vazia");
                File f = new File(d, carta + ".jpg");
                try (OutputStream out = new FileOutputStream(f)) { out.write(dados); }
                JSONObject info = new JSONObject().put("w", op.outWidth).put("h", op.outHeight).put("v", f.lastModified());
                tela.js("window.editadaGuardada && window.editadaGuardada(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + "," + JSONObject.quote(info.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.editadaGuardada && window.editadaGuardada(" + JSONObject.quote(baralho) + "," + JSONObject.quote(carta) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    static void copiar(File de, File para) throws Exception {
        try (InputStream in = new FileInputStream(de); OutputStream out = new FileOutputStream(para)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    static double clamp(double v) { return Math.max(0, Math.min(45, v)); }

    /** Para quem já tem a imagem pronta (as cartas recortadas do PDF). */
    static JSONObject guardarBitmap(Context ctx, String baralho, String carta, Bitmap b) throws Exception { return guardar(ctx, baralho, carta, b); }

    private static JSONObject guardar(Context ctx, String baralho, String carta, Bitmap b) throws Exception {
        File d = ((MainActivity) ctx).baralhos.pasta(baralho);
        if (d == null || !carta.matches("[a-z0-9-]{1,60}")) throw new Exception("carta inválida");
        if (!d.exists()) d.mkdirs();
        try (OutputStream out = new FileOutputStream(new File(d, carta + "-orig.jpg"))) { b.compress(Bitmap.CompressFormat.JPEG, 93, out); }
        Bitmap pronta = reduzir(b, PRONTA);
        File f = new File(d, carta + ".jpg");
        try (OutputStream out = new FileOutputStream(f)) { pronta.compress(Bitmap.CompressFormat.JPEG, 92, out); }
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
