package br.tarotacessivel.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Baralho em PDF (versão 1.19): o arquivo é copiado para cache/pdf-baralho/entrada.pdf e lido com o PdfRenderer
 * do Android. Primeiro cada página é desenhada pequena (500 px) e as cartas são achadas: blocos que diferem da cor
 * do papel, do tamanho e do formato de uma carta, na ordem de leitura (linhas de cima para baixo, da esquerda para
 * a direita). A página responde por window.pdfBaralhoLido(json, erro).
 * Depois, importar() desenha de novo cada página escolhida em alta resolução, recorta as cartas e guarda como fotos
 * (o mesmo caminho das fotos da galeria: window.fotosProgresso e window.fotosImportadas).
 */
class PdfBaralho {
    private static final int ANALISE = 500, GRANDE = 3000;
    private final MainActivity tela;
    private List<float[][]> caixas = new ArrayList<>(); // por página: {x0, y0, x1, y1} em fração da página

    PdfBaralho(MainActivity tela) { this.tela = tela; }

    private File arquivo() { File d = new File(tela.getCacheDir(), "pdf-baralho"); d.mkdirs(); return new File(d, "entrada.pdf"); }

    private void responder(String json, String erro) {
        tela.js("window.pdfBaralhoLido && window.pdfBaralhoLido(" + JSONObject.quote(json) + "," + JSONObject.quote(erro) + ")");
    }

    /** O arquivo escolhido chegou: copia, conta as páginas e acha as cartas de cada uma. */
    void chegou(Uri u) {
        Baralhos.fila.execute(() -> {
            try {
                try (InputStream in = tela.getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(arquivo())) {
                    if (in == null) throw new Exception("não consegui abrir o arquivo");
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                JSONArray paginas = new JSONArray();
                List<float[][]> todas = new ArrayList<>();
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(arquivo(), ParcelFileDescriptor.MODE_READ_ONLY);
                     PdfRenderer pdf = new PdfRenderer(fd)) {
                    int total = pdf.getPageCount();
                    if (total == 0) throw new Exception("o PDF não tem páginas");
                    for (int i = 0; i < total; i++) {
                        Bitmap b = desenhar(pdf, i, ANALISE);
                        float[][] cx = acharCartas(b);
                        todas.add(cx);
                        JSONArray lista = new JSONArray();
                        for (float[] c : cx) lista.put(new JSONArray().put(c[0]).put(c[1]).put(c[2]).put(c[3]));
                        paginas.put(new JSONObject().put("w", b.getWidth()).put("h", b.getHeight()).put("caixas", lista)
                                .put("linhas", contarLinhas(cx)));
                        b.recycle();
                        if ((i + 1) % 5 == 0 || i + 1 == total)
                            tela.js("window.pdfBaralhoProgresso && window.pdfBaralhoProgresso(" + (i + 1) + "," + total + ")");
                    }
                } catch (SecurityException e) {
                    throw new Exception("o PDF tem senha; abra num leitor de PDF, salve sem senha e tente de novo");
                }
                caixas = todas;
                responder(new JSONObject().put("paginas", paginas).toString(), "");
            } catch (Exception e) {
                responder("", String.valueOf(e.getMessage()));
            }
        });
    }

    /**
     * pedido: {jeito: auto|pagina|grade, linhas, colunas, paginas: [índices], cartas: [ids]}.
     * As cartas dos recortes vão para os ids, em ordem; o que sobrar fica de fora.
     */
    void importar(String baralho, String pedidoJson) {
        Baralhos.fila.execute(() -> {
            JSONArray feitas = new JSONArray();
            String erro = "";
            try {
                JSONObject p = new JSONObject(pedidoJson);
                String jeito = p.optString("jeito", "auto");
                int linhas = Math.max(1, Math.min(10, p.optInt("linhas", 3))), colunas = Math.max(1, Math.min(10, p.optInt("colunas", 3)));
                JSONArray pags = p.getJSONArray("paginas"), cartas = p.getJSONArray("cartas");
                int k = 0, total = cartas.length(), achadas = 0;
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(arquivo(), ParcelFileDescriptor.MODE_READ_ONLY);
                     PdfRenderer pdf = new PdfRenderer(fd)) {
                    for (int q = 0; q < pags.length(); q++) {
                        int i = pags.getInt(q);
                        if (i < 0 || i >= pdf.getPageCount()) continue;
                        float[][] cx;
                        if ("pagina".equals(jeito)) cx = new float[][]{{0, 0, 1, 1}};
                        else if ("grade".equals(jeito)) cx = grade(i, linhas, colunas, pdf);
                        else cx = i < caixas.size() ? caixas.get(i) : new float[0][];
                        achadas += cx.length;
                        if (cx.length == 0 || k >= total) continue;
                        Bitmap b = desenhar(pdf, i, GRANDE);
                        int W = b.getWidth(), H = b.getHeight();
                        for (int c = 0; c < cx.length && k < total; c++) {
                            String carta = cartas.getString(k++);
                            try {
                                float[] r = cx[c];
                                // um pouco de folga em volta; depois aperta na carta de verdade
                                float fx = (r[2] - r[0]) * 0.03f, fy = (r[3] - r[1]) * 0.03f;
                                int x0 = clamp((int) ((r[0] - fx) * W), 0, W - 2), y0 = clamp((int) ((r[1] - fy) * H), 0, H - 2);
                                int x1 = clamp((int) Math.ceil((r[2] + fx) * W), x0 + 1, W), y1 = clamp((int) Math.ceil((r[3] + fy) * H), y0 + 1, H);
                                Bitmap recorte = Bitmap.createBitmap(b, x0, y0, x1 - x0, y1 - y0);
                                int[] justo = Fotos.acharCarta(recorte);
                                if (justo != null) recorte = Bitmap.createBitmap(recorte, justo[0], justo[1], justo[2] - justo[0], justo[3] - justo[1]);
                                Fotos.guardarBitmap(tela, baralho, carta, Fotos.reduzir(recorte, Fotos.ORIGINAL));
                                feitas.put(new JSONObject().put("carta", carta).put("arquivo", "página " + (i + 1)));
                            } catch (Exception e) {
                                feitas.put(new JSONObject().put("carta", carta).put("erro", String.valueOf(e.getMessage())));
                            }
                            tela.js("window.fotosProgresso && window.fotosProgresso(" + k + "," + total + ")");
                        }
                        b.recycle();
                    }
                }
                if (achadas > total) erro = "sobraram " + (achadas - total) + " cartas do PDF sem lugar no baralho";
            } catch (Exception e) {
                erro = String.valueOf(e.getMessage());
            }
            tela.js("window.fotosImportadas && window.fotosImportadas(" + JSONObject.quote(feitas.toString()) + "," + JSONObject.quote(erro) + ")");
        });
    }

    static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }

    /** Página desenhada com o lado maior em `lado` pixels, sobre papel branco. */
    private static Bitmap desenhar(PdfRenderer pdf, int i, int lado) {
        try (PdfRenderer.Page pg = pdf.openPage(i)) {
            float s = lado / (float) Math.max(pg.getWidth(), pg.getHeight());
            int w = Math.max(1, Math.round(pg.getWidth() * s)), h = Math.max(1, Math.round(pg.getHeight() * s));
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            new Canvas(b).drawColor(Color.WHITE);
            pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return b;
        }
    }

    /** Grade fixa: a parte com desenho da página dividida em linhas × colunas. */
    private float[][] grade(int i, int linhas, int colunas, PdfRenderer pdf) {
        Bitmap b = desenhar(pdf, i, ANALISE);
        int w = b.getWidth(), h = b.getHeight();
        boolean[] m = mascara(b);
        b.recycle();
        int[] porLinha = new int[h], porColuna = new int[w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m[y * w + x]) { porLinha[y]++; porColuna[x]++; }
        int y0 = 0, y1 = h - 1, x0 = 0, x1 = w - 1;
        while (y0 < h - 1 && porLinha[y0] < w * 0.02) y0++;
        while (y1 > y0 && porLinha[y1] < w * 0.02) y1--;
        while (x0 < w - 1 && porColuna[x0] < h * 0.02) x0++;
        while (x1 > x0 && porColuna[x1] < h * 0.02) x1--;
        if (x1 - x0 < w * 0.2 || y1 - y0 < h * 0.2) { x0 = 0; y0 = 0; x1 = w - 1; y1 = h - 1; }
        float cw = (x1 - x0 + 1) / (float) colunas, ch = (y1 - y0 + 1) / (float) linhas;
        float[][] r = new float[linhas * colunas][];
        for (int l = 0; l < linhas; l++) for (int c = 0; c < colunas; c++)
            r[l * colunas + c] = new float[]{(x0 + c * cw) / w, (y0 + l * ch) / h, (x0 + (c + 1) * cw) / w, (y0 + (l + 1) * ch) / h};
        return r;
    }

    /** Pixels diferentes da cor do papel (a mediana das bordas da página). */
    private static boolean[] mascara(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        List<Integer> rs = new ArrayList<>(), gs = new ArrayList<>(), bs = new ArrayList<>();
        for (int x = 0; x < w; x++) for (int y : new int[]{0, 1, h - 2, h - 1}) { int c = px[y * w + x]; rs.add((c >> 16) & 255); gs.add((c >> 8) & 255); bs.add(c & 255); }
        for (int y = 0; y < h; y++) for (int x : new int[]{0, 1, w - 2, w - 1}) { int c = px[y * w + x]; rs.add((c >> 16) & 255); gs.add((c >> 8) & 255); bs.add(c & 255); }
        java.util.Collections.sort(rs); java.util.Collections.sort(gs); java.util.Collections.sort(bs);
        int fr = rs.get(rs.size() / 2), fg = gs.get(gs.size() / 2), fb = bs.get(bs.size() / 2);
        boolean[] m = new boolean[w * h];
        for (int i = 0; i < px.length; i++) {
            int c = px[i], dr = ((c >> 16) & 255) - fr, dg = ((c >> 8) & 255) - fg, db = (c & 255) - fb;
            m[i] = dr * dr + dg * dg + db * db > 40 * 40;
        }
        return m;
    }

    /**
     * As cartas de uma página: blocos ligados de pixels diferentes do papel (com 1 px de engorda, para juntar o
     * desenho de dentro da carta), do tamanho de carta, sem os de dentro de outro, parecidos entre si no tamanho.
     */
    static float[][] acharCartas(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        boolean[] m0 = mascara(b), m = new boolean[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!m0[y * w + x]) continue;
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                int xx = x + dx, yy = y + dy;
                if (xx >= 0 && yy >= 0 && xx < w && yy < h) m[yy * w + xx] = true;
            }
        }
        // página que é a própria carta (desenho até a borda)
        int cheios = 0;
        for (boolean v : m0) if (v) cheios++;
        List<int[]> blocos = new ArrayList<>(); // x0, y0, x1, y1, pixels
        int[] fila = new int[w * h];
        boolean[] visto = new boolean[w * h];
        for (int i = 0; i < m.length; i++) {
            if (!m[i] || visto[i]) continue;
            int ini = 0, fim = 0, x0 = w, y0 = h, x1 = 0, y1 = 0, n = 0;
            fila[fim++] = i; visto[i] = true;
            while (ini < fim) {
                int p = fila[ini++], x = p % w, y = p / w;
                n++;
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y;
                if (x > 0 && m[p - 1] && !visto[p - 1]) { visto[p - 1] = true; fila[fim++] = p - 1; }
                if (x < w - 1 && m[p + 1] && !visto[p + 1]) { visto[p + 1] = true; fila[fim++] = p + 1; }
                if (y > 0 && m[p - w] && !visto[p - w]) { visto[p - w] = true; fila[fim++] = p - w; }
                if (y < h - 1 && m[p + w] && !visto[p + w]) { visto[p + w] = true; fila[fim++] = p + w; }
            }
            int bw = x1 - x0 + 1, bh = y1 - y0 + 1;
            float prop = bw / (float) bh;
            boolean tamanho = bw >= w * 0.08 && bh >= h * 0.08 && bw * (long) bh >= w * (long) h * 0.012;
            boolean formato = prop >= 0.35f && prop <= 2.8f;
            boolean cheio = n >= bw * (long) bh * 0.2; // parágrafo de texto fica ralo
            if (tamanho && formato && cheio) blocos.add(new int[]{x0, y0, x1, y1, n});
        }
        if (blocos.isEmpty()) {
            // nada com cara de carta; se a página é quase toda desenho, ela inteira é a carta
            if (cheios > w * h * 0.6) return new float[][]{{0, 0, 1, 1}};
            return new float[0][];
        }
        // tira os que estão dentro de outro
        List<int[]> fora = new ArrayList<>();
        for (int[] a : blocos) {
            boolean dentro = false;
            for (int[] c : blocos) if (c != a && a[0] >= c[0] && a[1] >= c[1] && a[2] <= c[2] && a[3] <= c[3]) { dentro = true; break; }
            if (!dentro) fora.add(a);
        }
        // tamanhos parecidos com a mediana (fora logotipo, título, etc.)
        long[] areas = new long[fora.size()];
        for (int k = 0; k < areas.length; k++) { int[] a = fora.get(k); areas[k] = (a[2] - a[0] + 1L) * (a[3] - a[1] + 1L); }
        long[] ord = areas.clone();
        Arrays.sort(ord);
        long med = ord[ord.length / 2];
        List<int[]> cartas = new ArrayList<>();
        for (int k = 0; k < areas.length; k++) if (areas[k] >= med * 0.45 && areas[k] <= med * 2.2) cartas.add(fora.get(k));
        // ordem de leitura: linhas (centros parecidos na altura), depois da esquerda para a direita
        double altMed = 0;
        for (int[] a : cartas) altMed += a[3] - a[1];
        altMed /= cartas.size();
        final double tol = altMed * 0.5;
        cartas.sort((a, c) -> Double.compare((a[1] + a[3]) / 2.0, (c[1] + c[3]) / 2.0));
        List<List<int[]>> linhas = new ArrayList<>();
        for (int[] a : cartas) {
            double cy = (a[1] + a[3]) / 2.0;
            List<int[]> ultima = linhas.isEmpty() ? null : linhas.get(linhas.size() - 1);
            if (ultima != null && Math.abs(cy - (ultima.get(0)[1] + ultima.get(0)[3]) / 2.0) < tol) ultima.add(a);
            else { List<int[]> nova = new ArrayList<>(); nova.add(a); linhas.add(nova); }
        }
        List<float[]> res = new ArrayList<>();
        for (List<int[]> l : linhas) {
            l.sort((a, c) -> Integer.compare(a[0], c[0]));
            for (int[] a : l) res.add(new float[]{a[0] / (float) w, a[1] / (float) h, (a[2] + 1) / (float) w, (a[3] + 1) / (float) h});
        }
        return res.toArray(new float[0][]);
    }

    /** Quantas linhas de cartas (para a fala "3 linhas de 3"). */
    private static int contarLinhas(float[][] cx) {
        if (cx.length == 0) return 0;
        int n = 1;
        for (int k = 1; k < cx.length; k++) if (cx[k][0] < cx[k - 1][0]) n++;
        return n;
    }
}
